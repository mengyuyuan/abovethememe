package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** Change the trigger of one mounted operation. The projectile carries only
 * the selected frame, never a reusable ticket, inventory or donor item. */
final class LandingGrants {
    private static final String MODE="above$onImpact";
    private static final String DATA="abovethememe:landing";
    private static final String EDIT=DirectionRules.EDIT+"landing:";
    private LandingGrants() {}

    static boolean enabled(CompoundTag state) { return state.getBoolean(MODE); }
    static void detach(CompoundTag state) { state.remove(MODE); }

    private static boolean eligible(Part part,String key,CompoundTag state) {
        return part!=null && part.sampled() && !PulseRuns.tail(key)
                && !(part.continuous() && PulseRuns.finite(state)) && !HitEffects.read(state).isEmpty();
    }

    private static String editor(String key,CompoundTag state) {
        return EDIT+(enabled(state) ? 1 : 0)+":direct/host/"+key;
    }

    static void list(Focus f,List<TraitEntry> entries) {
        if (f.block() || f.item() && f.stack().getCount()!=1) return;
        var grants=MiningGrants.read(f);
        if (grants==null) return;
        for (String key:grants.getAllKeys()) {
            var part=Part.parse(key);
            var state=grants.getCompound(key);
            if (!eligible(part,key,state) || ItemPowerActivation.inUse(state)) continue;
            String from=state.getString(TAG_SOURCE_ITEM_ID);
            String current=enabled(state) ? "弹体命中" : "直接触发";
            entries.add(new TraitEntry(KIND_RULE,0,editor(key,state),
                    "[接法] "+ToolRatings.title(part,state)+" · "+current,
                    "切换触发时机 · "+from+"\n"
                    +(f.item() ? "用这件物品发射弹体。" : "由这个生物或玩家发射弹体。")
                    +"每枚弹体只在首次命中时发动一次，目标类效果需要命中生物。"
                    +(part.continuous() ? "长按记录取第一波仍在的效果。" : ""),false,from));
        }
    }

    static boolean configure(Focus f,String request) {
        if (!request.startsWith(EDIT) || f.block() || f.item() && f.stack().getCount()!=1) return false;
        var grants=MiningGrants.read(f);
        if (grants==null) return false;
        for (String key:grants.getAllKeys()) {
            var state=grants.getCompound(key);
            if (!eligible(Part.parse(key),key,state) || ItemPowerActivation.inUse(state)) continue;
            String prefix=editor(key,state)+"/";
            if (!request.equals(prefix+"0") && !request.equals(prefix+"1")) continue;
            var next=grants.copy();
            if (request.endsWith("/1")) next.getCompound(key).putBoolean(MODE,true);
            else detach(next.getCompound(key));
            return MiningGrants.store(f,next);
        }
        return false;
    }

    static boolean active(CompoundTag grants) {
        if (grants!=null) for (String key:grants.getAllKeys()) if (enabled(grants.getCompound(key))) return true;
        return false;
    }

    static boolean tracked(Entity e) {
        return e instanceof Projectile && e.getPersistentData().contains(DATA,Tag.TAG_COMPOUND);
    }

    static void launched(Projectile shot) {
        if (ItemPowerActivation.inCallback() || KnifeCombatMemory.isReplay(shot)) return;
        if (shot.getOwner() instanceof LivingEntity owner) stamp(shot,MiningGrants.body(owner));
    }

    static void stamp(Entity shot,CompoundTag grants) {
        if (!(shot instanceof Projectile) || grants==null) return;
        var payload=shot.getPersistentData().getCompound(DATA);
        for (String key:grants.getAllKeys()) {
            var state=grants.getCompound(key);
            if (!enabled(state) || payload.contains(key)) continue;
            var part=Part.parse(key);
            if (!eligible(part,key,state)) continue;
            var rows=HeldWaves.once(HitEffects.read(state));
            if (rows==null || !HitEffects.valid(part.channel(),rows)) continue;
            var frame=rows.copy();
            // The collision is the new visual anchor, including sounds
            // originally emitted at the caster's own location.
            if (part.channel().media()) for (int i=0;i<frame.size();i++) frame.getCompound(i).remove("self");
            payload.put(key,frame);
        }
        if (!payload.isEmpty()) shot.getPersistentData().put(DATA,payload);
    }

    // Consume on the first accepted contact, even on a piercing arrow.
    // Apply after native collision so the graft cannot replace the original
    // hit or become a new observation on the launcher.
    static Runnable take(Projectile shot,HitResult hit) {
        if (!tracked(shot) || hit.getType()==HitResult.Type.MISS) return null;
        var data=shot.getPersistentData();
        var payload=data.getCompound(DATA);
        data.remove(DATA);
        if (!(shot.getOwner() instanceof LivingEntity owner) || !(shot.level() instanceof ServerLevel level)) return null;
        var target=hit instanceof EntityHitResult contact && contact.getEntity() instanceof LivingEntity living ? living : null;
        int protection=target==null ? 0 : target.invulnerableTime;
        return ()->{
            if (owner.level()!=level || !owner.isAlive() || owner.isRemoved()) return;
            for (String key:payload.getAllKeys()) {
                var part=Part.parse(key);
                if (part==null || !part.sampled()) continue;
                var kind=part.channel();
                var rows=payload.getList(key,Tag.TAG_COMPOUND);
                if (!HitEffects.valid(kind,rows)) continue;
                boolean aimed=needsTarget(kind,rows);
                if (aimed && (target==null || target.level()!=level || !target.isAlive())) continue;
                var recipient=target==null || target.level()!=level ? owner : target;
                int after=recipient.invulnerableTime;
                // The arrow may just have started its target's hurt interval.
                // Preserve pre-existing immunity and the native hit's timer.
                boolean additional=aimed && kind==Part.USE_DAMAGE && !ImpactFlip.reversed(rows)
                        && after>protection && protection<=10;
                if (additional) recipient.invulnerableTime=protection;
                try {
                    HitEffects.apply(kind,owner,recipient,new CompoundTag(),rows,hit.getLocation(),null,null,hit);
                } finally {
                    if (additional) recipient.invulnerableTime=Math.max(after,recipient.invulnerableTime);
                }
            }
        };
    }

    private static boolean needsTarget(Part kind,ListTag rows) {
        return switch (kind) {
            case USE_BLINK -> BlinkTransfer.targets(rows);
            case MOTION -> HitMotion.targets(rows);
            case IGNITE,KNOCKBACK -> true;
            case STATUS,HEAL,USE_DAMAGE,USE_FIRE,USE_PUSH -> !rows.getCompound(0).getBoolean("self");
            default -> false;
        };
    }
}
