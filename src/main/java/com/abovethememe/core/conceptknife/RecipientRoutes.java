package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** A role belongs to one installation. Resolve it against the live event;
 * never bind a particular recipient or overwrite the original sample. */
final class RecipientRoutes {
    static final int ORIGINAL=0, SELF=1, OTHER=2, LOOK=3, NEAREST=4, OWNER=5;
    private static final String FIELD="above$recipient";
    private static final String EDIT=DirectionRules.EDIT+"recipient:";
    private static final String[] LABELS={"原对象","自己","对方","视线","最近","主人"};
    private RecipientRoutes() {}

    static int mode(CompoundTag grant) {
        int n=grant.getInt(FIELD);
        return n>=SELF && n<=OWNER ? n : ORIGINAL;
    }

    static void set(CompoundTag state,int n) {
        if (n>=SELF && n<=OWNER) state.putByte(FIELD,(byte)n);
        else state.remove(FIELD);
    }

    static String label(CompoundTag state) { return LABELS[mode(state)]; }

    private static String editor(String key,CompoundTag state) {
        return EDIT+mode(state)+":direct/host/"+key;
    }

    static void list(Focus f,List<TraitEntry> entries) {
        if (f.item() && f.stack().getCount()!=1) return;
        var grants=MiningGrants.read(f);
        if (grants==null) return;
        String context=f.block() ? "踩踏取贴纸面前的生物，脚下攻击取被击中的生物。"
                : f.item() && DeathMeal.canEat(f.stack()) ? "对方是喂食者。自己吃没有喂食者。"
                : f.item() ? "对方是被击中者、攻击者或喂食者。主动使用取准星目标。"
                : "近战或弹体取命中者，受击取攻击者，主动取准星或生物的攻击目标。";
        for (String key:grants.getAllKeys()) {
            var part=Part.parse(key);
            var state=grants.getCompound(key);
            if (!TriggerRoutes.eligible(part,key,state) || ItemPowerActivation.inUse(state)) continue;
            String from=state.getString(TAG_SOURCE_ITEM_ID);
            entries.add(new TraitEntry(KIND_RULE,0,editor(key,state),
                    "[给谁] "+ToolRatings.title(part,state)+" · "+label(state),
                    "作用对象 · "+TriggerRoutes.label(state)+" · "+from+"\n"+context,false,from));
        }
    }

    static boolean configure(Focus f,String request) {
        if (!request.startsWith(EDIT) || f.item() && f.stack().getCount()!=1) return false;
        var grants=MiningGrants.read(f);
        if (grants==null) return false;
        int choice=request.charAt(request.length()-1)-'0';
        if (choice<ORIGINAL || choice>OWNER) return false;
        for (String key:grants.getAllKeys()) {
            var state=grants.getCompound(key);
            if (!TriggerRoutes.eligible(Part.parse(key),key,state) || ItemPowerActivation.inUse(state)
                    || !request.equals(editor(key,state)+"/"+choice)) continue;
            var next=grants.copy();
            set(next.getCompound(key),choice);
            return MiningGrants.store(f,next);
        }
        return false;
    }

    static LivingEntity opponent(LivingEntity user) {
        if (user instanceof Mob mob) return mob.getTarget();
        return look(user);
    }

    static LivingEntity resolve(int mode,LivingEntity actor,LivingEntity partner,Vec3 site) {
        LivingEntity result=switch (mode) {
            case SELF -> actor;
            case OTHER -> actor==partner ? null : partner;
            case LOOK -> look(actor);
            case NEAREST -> nearest(actor,site==null ? actor.getEyePosition() : site);
            case OWNER -> actor instanceof OwnableEntity pet ? pet.getOwner()
                    : partner instanceof OwnableEntity other ? other.getOwner() : null;
            default -> null;
        };
        return result!=null && result.level()==actor.level() && result.isAlive()
                && !result.isRemoved() && !result.isSpectator() ? result : null;
    }

    private static LivingEntity look(LivingEntity actor) {
        return UseGrants.first((ServerLevel)actor.level(),actor,actor.getEyePosition(),actor.getLookAngle());
    }

    private static LivingEntity nearest(LivingEntity actor,Vec3 start) {
        var level=actor.level();
        var box=new AABB(start,start).inflate(32);
        LivingEntity best=null;
        double distance=32*32;
        for (var e:level.getEntitiesOfClass(LivingEntity.class,box,
                e->e!=actor && e.isAlive() && !e.isSpectator() && e.isPickable())) {
            var eye=e.getEyePosition();
            double d=start.distanceToSqr(eye);
            if (d>distance || d==distance && best!=null && best.getId()<e.getId()) continue;
            if (level.clip(new ClipContext(start,eye,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,actor))
                    .getType()!=HitResult.Type.MISS) continue;
            best=e;
            distance=d;
        }
        return best;
    }
}
