package com.abovethememe.core.conceptknife;

import com.abovethememe.mixin.OwnerFollowAccess;
import com.abovethememe.mixin.TemptAccess;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** A native goal stays in its original selector. Only its matching slot can be
 * silenced or restored. No running goal, mob reference or class name goes on paper. */
public final class FollowRules implements RuleLayer {
    static final String PREFIX="follow:", LIST="above$follow";
    private static final String HOLES=LIST+"_missing";
    private static final String BAIT="bait", OWNER="owner";
    static final String ALL="all", SENSE="sense", STEP="step";
    private static final String TAKE="take/";
    private static final String[] PARTS={ALL,SENSE,STEP};
    private static final UUID NONE=new UUID(0,0);

    record Slot(String kind,int index) {
        String path() { return kind+"/"+index; }
        boolean owner() { return kind.equals(OWNER); }
        String name(String part) {
            return switch (part) {
                case SENSE -> owner() ? "认出主人" : "认出诱饵";
                case STEP -> (owner() ? "追随主人" : "追随诱饵")+" · 脚步";
                default -> owner() ? "跟随主人 · 整体" : "跟随诱饵 · 整体";
            };
        }
        String hint(String part) {
            String who=STEP.equals(part) ? "单独赋予时追随最近的玩家。"
                    : owner() ? "认准原主人。无主时认准取纸人。贴给本人时改认最近的其他玩家。" : "沿用原种类对玩家两手的诱饵判定。";
            return who+(SENSE.equals(part) ? "只注视或标出目标，方块输出红石。" :
                    "生物寻路，玩家靠近，扔出的物品追人，方块引导附近掉落物。")
                    +(ALL.equals(part) ? "方块还会输出红石。" : "")
                    +"食物吃完交给食用者。保留原驯服关系。";
        }
    }

    record Piece(String part,Slot slot,UUID id,UUID owner,ResourceLocation type) {
        String key() { return part+"/"+slot.path()+"/"+id+"/"+owner+"/"+type; }
        String title() { return slot.name(part)+" · "+type+(slot.index>0 ? " #"+(slot.index+1) : ""); }
        ItemStack paper() { return ConceptRules.paper(PREFIX+key(),title(),slot.hint(part)); }
        boolean senses() { return !STEP.equals(part); }
        boolean walks() { return !SENSE.equals(part); }
    }
    static Piece parse(String key) {
        String[] v=key.split("/",6);
        if (v.length!=6 || !(ALL.equals(v[0]) || STEP.equals(v[0]) || SENSE.equals(v[0]))
                || !(BAIT.equals(v[1]) || OWNER.equals(v[1]))) return null;
        try {
            var type=ResourceLocation.tryParse(v[5]);
            int index=Integer.parseInt(v[2]);
            return type==null || index<0 ? null : new Piece(v[0],new Slot(v[1],index),
                    UUID.fromString(v[3]),UUID.fromString(v[4]),type);
        } catch (IllegalArgumentException invalid) { return null; }
    }

    static String kind(Goal goal) {
        if (goal instanceof TemptAccess) return BAIT;
        return goal instanceof OwnerFollowAccess ? OWNER : null;
    }
    static WrappedGoal find(Mob mob,Slot slot) {
        int n=0;
        for (var entry:mob.goalSelector.getAvailableGoals())
            if (slot.kind.equals(kind(entry.getGoal())) && n++==slot.index) return entry;
        return null;
    }
    private static Mob host(Goal goal) {
        return goal instanceof TemptAccess g ? g.above$mob() : goal instanceof OwnerFollowAccess g ? g.above$pet() : null;
    }
    private static String path(Goal goal,Mob mob) {
        String kind=kind(goal);
        int n=0;
        for (var entry:mob.goalSelector.getAvailableGoals()) {
            if (entry.getGoal()==goal) return kind+"/"+n;
            if (kind.equals(kind(entry.getGoal()))) n++;
        }
        return "";
    }
    private static boolean missing(CompoundTag holes,String path,String part) {
        return holes.contains(path+"/"+ALL) || holes.contains(path+"/"+part)
                || ALL.equals(part) && (holes.contains(path+"/"+SENSE) || holes.contains(path+"/"+STEP));
    }
    public static boolean blind(Goal goal) {
        var mob=host(goal);
        if (mob==null || !mob.getPersistentData().contains(HOLES)) return false;
        return missing(mob.getPersistentData().getCompound(HOLES),path(goal,mob),SENSE);
    }
    public static boolean lookOnly(Goal goal) {
        var mob=host(goal);
        if (mob==null || !mob.getPersistentData().contains(HOLES)) return false;
        var gaps=mob.getPersistentData().getCompound(HOLES);
        String key=path(goal,mob);
        if (missing(gaps,key,SENSE)) return true;
        if (!missing(gaps,key,STEP)) return false;
        LivingEntity target=goal instanceof TemptAccess g ? g.above$player() : ((OwnerFollowAccess)goal).above$owner();
        if (target!=null) mob.getLookControl().setLookAt(target,30,30);
        return true;
    }

    static CompoundTag body(LivingEntity actor,boolean create) {
        var tag=actor.getPersistentData();
        if (!(actor instanceof Player)) return tag;
        if (create && !tag.contains(Player.PERSISTED_NBT_TAG))
            tag.put(Player.PERSISTED_NBT_TAG,new CompoundTag());
        return tag.contains(Player.PERSISTED_NBT_TAG) ? tag.getCompound(Player.PERSISTED_NBT_TAG) : null;
    }
    static ListTag attached(CompoundTag data) {
        return data!=null && data.contains(LIST,Tag.TAG_LIST) ? data.getList(LIST,Tag.TAG_STRING) : null;
    }
    private static List<String> mounted(Focus f) {
        if (f.block()) return BlockSurfaces.mounted(f,LIST);
        var data=f.item() ? ConceptRules.data(f.stack()) :
                f.target() instanceof LivingEntity actor ? body(actor,false) : null;
        var list=attached(data);
        var out=new ArrayList<String>();
        if (list!=null) for (var value:list) out.add(value.getAsString());
        return out;
    }
    static boolean change(CompoundTag data,String key,boolean add) {
        var list=data.getList(LIST,Tag.TAG_STRING);
        var value=StringTag.valueOf(key);
        if (add) {
            if (list.contains(value)) return false;
            list.add(value);
        } else if (!list.remove(value)) return false;
        if (list.isEmpty()) data.remove(LIST);
        else data.put(LIST,list);
        return true;
    }
    private static boolean edit(Focus f,String key,boolean add) {
        if (f.block()) return BlockSurfaces.follow(f,key,add);
        if (f.item()) {
            if (!add && !mounted(f).contains(key)) return false;
            var data=ConceptRules.write(f.stack());
            if (!change(data,key,add)) return false;
            if (!data.contains(LIST)) ConceptRules.clear(f.stack(),LIST);
            return true;
        }
        if (!(f.target() instanceof LivingEntity actor)) return false;
        var data=body(actor,add);
        if (data==null || !change(data,key,add)) return false;
        FollowMotion.refresh(actor);
        return true;
    }

    @Override public String prefix() { return PREFIX; }
    @Override public void list(Focus f,List<TraitEntry> rows) {
        for (String key:mounted(f)) {
            var p=parse(key);
            if (p!=null) rows.add(new TraitEntry(KIND_RULE,0,PREFIX+TAKE+key,"[已嫁接] "+p.title(),
                    p.slot.hint(p.part),false,p.type.toString()));
        }
        if (!(f.target() instanceof Mob mob)) return;
        var holes=mob.getPersistentData().getCompound(HOLES);
        String type=BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        int bait=0,pet=0;
        for (var wrapped:mob.goalSelector.getAvailableGoals()) {
            var kind=kind(wrapped.getGoal());
            if (kind==null) continue;
            var slot=new Slot(kind,OWNER.equals(kind) ? pet++ : bait++);
            for (String part:PARTS) rows.add(new TraitEntry(KIND_RULE,0,
                    PREFIX+"native/"+part+"/"+slot.path()+"/"+mob.getUUID(),
                    (part.equals(SENSE) ? "[感知] " : "[AI] ")+slot.name(part)+(slot.index>0 ? " #"+(slot.index+1) : ""),
                    slot.hint(part),missing(holes,slot.path(),part),type));
        }
    }
    @Override public ItemStack cut(Focus f,String key) {
        if (key.startsWith(TAKE)) {
            String value=key.substring(TAKE.length());
            var p=parse(value);
            return p!=null && edit(f,value,false) ? p.paper() : ItemStack.EMPTY;
        }
        if (!(f.target() instanceof Mob mob) || !key.startsWith("native/")) return ItemStack.EMPTY;
        var type=BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        var p=parse(key.substring(7)+"/"+NONE+"/"+type);
        if (p==null || !p.id.equals(mob.getUUID())) return ItemStack.EMPTY;
        var wrapped=find(mob,p.slot);
        var data=mob.getPersistentData();
        var holes=data.getCompound(HOLES);
        if (wrapped==null || missing(holes,p.slot.path(),p.part)) return ItemStack.EMPTY;
        UUID owner=NONE;
        if (wrapped.getGoal() instanceof OwnerFollowAccess g)
            owner=g.above$pet().getOwnerUUID()==null ? f.actor().getUUID() : g.above$pet().getOwnerUUID();
        var result=new Piece(p.part,p.slot,UUID.randomUUID(),owner,type);
        if (FollowMotion.profile(f.level(),result)==null) return ItemStack.EMPTY;
        var sheet=result.paper();
        if (sheet.isEmpty()) return sheet;
        holes.putUUID(p.slot.path()+"/"+p.part,result.id);
        data.put(HOLES,holes);
        if (wrapped.isRunning()) {
            // Losing just the feet must not reset the temptation cooldown or the current gaze.
            if (STEP.equals(p.part)) mob.getNavigation().stop();
            else wrapped.stop();
        }
        return sheet;
    }
    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        var p=parse(key);
        if (p==null) return false;
        if (f.target() instanceof Mob mob && mob.getType().equals(BuiltInRegistries.ENTITY_TYPE.getOptional(p.type).orElse(null))) {
            var data=mob.getPersistentData();
            var holes=data.getCompound(HOLES);
            String field=p.slot.path()+"/"+p.part;
            if (holes.hasUUID(field) && holes.getUUID(field).equals(p.id)) {
                holes.remove(field);
                if (holes.isEmpty()) data.remove(HOLES);
                return true;
            }
        }
        return FollowMotion.profile(f.level(),p)!=null && edit(f,key,true);
    }
}
