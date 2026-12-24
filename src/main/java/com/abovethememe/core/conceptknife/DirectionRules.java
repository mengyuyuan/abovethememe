package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

import static com.abovethememe.item.JsonTraitPaperItem.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** A cut takes the axis alone. The host keeps the strength, range, trigger and attribution. */
public final class DirectionRules implements RuleLayer {
    static final String PREFIX="direction:", EDIT=ActionSettings.EDIT+"axis:";
    private static final String AXIS="abovethememe:direction", DROP="abovethememe:drop_axis";
    static final int REVERSE=1, MISSING=2;
    private static final String HEAL="minecraft:instant_health", HARM="minecraft:instant_damage";
    private static final String FLIPPED="abovethememe:flipped_effect";

    @Override public String prefix() { return PREFIX; }

    private static int read(CompoundTag tag,String key) {
        int value=tag==null ? 0 : tag.getInt(key);
        return value==MISSING || value==REVERSE ? value : 0;
    }
    public static int state(CompoundTag tag) { return read(tag,AXIS); }
    private static int factor(int state) { return state==MISSING ? 0 : state==REVERSE ? -1 : 1; }
    static int sign(CompoundTag tag) { return factor(state(tag)); }
    private static void write(CompoundTag tag,String key,int value) {
        if (value==0) tag.remove(key);
        else tag.putInt(key,value);
    }
    static int dropSign(LivingEntity living) { return factor(read(living.getPersistentData(),DROP)); }
    static void installDrop(LivingEntity living,ItemStack sheet) {
        write(living.getPersistentData(),DROP,state(ConceptRules.data(sheet)));
    }
    static void recoverDrop(LivingEntity living,ItemStack sheet) {
        var data=living.getPersistentData();
        write(ConceptRules.write(sheet),AXIS,read(data,DROP));
        data.remove(DROP);
    }
    static void transferGravity(LivingEntity living,ItemStack sheet) {
        write(ConceptRules.write(sheet),AXIS,GravityAxis.state(living));
        GravityAxis.set(living,0);
    }

    private static String axisName(String kind,int value) {
        return switch (kind) {
            case "vertical" -> value==0 ? "垂直向下" : "垂直向上";
            case "radial" -> value==0 ? "指向中心" : "远离中心";
            default -> (kind.equals("heal") ^ (value==REVERSE)) ? "瞬间治疗" : "瞬间伤害";
        };
    }

    private record Part(String kind,String id,String title,String hint,int value,boolean detachable,IntConsumer set) {
        String editor() { return EDIT+kind+":"+value+":"+id; }
        String split() { return "split/"+kind+"/"+id+"/"+value; }
        String name() { return axisName(kind,value); }
        String kindLabel() { return kind.equals("vertical") ? "重力" : "磁场或经验球关系"; }
    }

    @Override public void list(Focus f,List<TraitEntry> rows) {
        ImpactFlip.list(f,rows);
        TriggerRoutes.list(f,rows);
        RecipientRoutes.list(f,rows);
        EffectRoutes.list(f,rows);
        if (f.block()) {
            var field=ActionSites.get(f.level()).magnets.at(f.pos());
            if (field!=null) row(rows,"field/"+field.id(),"[已嫁接] 掉落物磁场","整体取回高堆叠纸，保留当前方向。");
        }
        for (var part:parts(f)) {
            if (part.value==MISSING) {
                rows.add(new TraitEntry(KIND_RULE,0,PREFIX+"missing/"+part.id,part.title+" · 缺少方向",
                        "贴回「"+part.kindLabel()+"」方向纸即可恢复。"+part.hint,true));
                continue;
            }
            rows.add(new TraitEntry(KIND_RULE,0,part.editor(),"[接法] "+part.title+" · "+part.name(),part.hint,false));
            if (part.detachable) row(rows,part.split(),"[只切方向] "+part.title+" · "+part.name(),
                    "暂时停止施力。解构方向纸可翻面，再贴回或换接。\n"+part.hint);
        }
    }

    static boolean configure(Focus f,String request) {
        if (EffectRoutes.configure(f,request) || TriggerRoutes.configure(f,request) || RecipientRoutes.configure(f,request)) return true;
        if (ImpactFlip.configure(f,request)) return true;
        for (var part:parts(f)) {
            if (part.value==MISSING) continue;
            for (int v=0;v<=1;v++) {
                if (!request.equals(part.editor()+"/"+v)) continue;
                if (part.value!=v) part.set.accept(v);
                return true;
            }
        }
        return false;
    }

    @Override public ItemStack cut(Focus f,String key) {
        if (f.block()) {
            var fields=ActionSites.get(f.level()).magnets;
            var field=fields.at(f.pos());
            if (field!=null && key.equals("field/"+field.id())) return fields.take(f.level(),f.pos());
        }
        for (var part:parts(f)) {
            if (!part.detachable || part.value==MISSING || !key.equals(part.split())) continue;
            var loose=directionPaper(part);
            part.set.accept(MISSING);
            return loose;
        }
        return ItemStack.EMPTY;
    }

    private ItemStack directionPaper(Part part) {
        var loose=paper(part.kind,"方向 · "+part.name(),"接入缺少方向的"+part.kindLabel()+"。");
        write(ConceptRules.write(loose),AXIS,part.value);
        return loose;
    }

    static ItemStack vertical(int direction) {
        var paper=ConceptRules.paper(PREFIX+"vertical","方向 · "+axisName("vertical",direction),"右键接入重力方向。");
        write(ConceptRules.write(paper),AXIS,direction);
        return paper;
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        int value=state(ConceptRules.data(paper));
        if (value==MISSING) return false;
        Part swap=null;
        for (var part:parts(f)) {
            if (!part.detachable || !part.kind.equals(key)) continue;
            if (part.value==MISSING) {
                part.set.accept(value);
                return true;
            }
            if ("vertical".equals(key) && part.value==value && f.target() instanceof net.minecraft.server.level.ServerPlayer player)
                return PlayerMeasures.learnDirection(player,paper,value);
            if (f.target() instanceof net.minecraft.server.level.ServerPlayer && part.value!=value && swap==null)
                swap=part;
        }
        if (swap==null) return false;
        var previous=directionPaper(swap);
        swap.set.accept(value);
        ConceptKnifeDispatcher.giveOrDrop(f.level(),f.actor(),f.actor(),previous);
        return true;
    }

    private static List<Part> parts(Focus f) {
        List<Part> out=new ArrayList<>();
        if (!f.item() || f.stack().getCount()==1) mountedEffects(f,out);
        if (!f.item() && (f.block() || f.target() instanceof LivingEntity)) {
            var book=RelationBook.get(f.level());
            var edge=OrbRelations.attached(f,book);
            if (edge!=null) xp(out,book,edge);
        }
        if (f.item()) {
            if (f.stack().getCount()==1) inspectStack(f,out);
        } else if (f.block()) {
            var field=ActionSites.get(f.level()).magnets.at(f.pos());
            if (field!=null) out.add(new Part("radial",field.id().toString(),"掉落物磁场","半径 6 格，每 5 刻施力一次。",
                    state(field.original()),true,v->{
                        write(field.original(),AXIS,v);
                        BlockMechanicManager.BlockSeverSavedData.get(f.level()).setDirty();
                    }));
        } else if (f.target() instanceof LivingEntity living && ConceptKnifeDispatcher.canConceptKnifeCut(f.actor(),living)) {
            var cap=SeveredCapabilityProvider.get(living).orElse(null);
            if (cap==null) return out;
            String id=living.getUUID().toString();
            if (!cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS) && !cap.hasBorrowedTrait(ISeveredCapability.TRAIT_PHYSICS)
                    && GravityAxis.attribute(living)!=null && (!living.isNoGravity() || GravityAxis.state(living)!=0)) {
                out.add(new Part("vertical",id,"重力","保留原重力强度和其他属性修饰。",GravityAxis.state(living),
                        true,v->GravityAxis.set(living,v)));
            }
            if (cap.getBorrowedBioPassives().contains(PlayerUniversalTraitHandler.BIO_ITEM_STACK_MAGNET)) {
                var data=living.getPersistentData();
                out.add(new Part("radial",id,"掉落物磁场","保留吸物范围、力度和移动加成。",read(data,DROP),
                        true,v->write(data,DROP,v)));
            }
        }
        return out;
    }

    private static void xp(List<Part> out,RelationBook book,RelationBook.Edge edge) {
        out.add(new Part("radial",edge.id().toString(),"经验球关系","控制 12 格内经验球的去向，不改变经验值。",
                state(edge.data()),true,v->{
                    write(edge.data(),AXIS,v);
                    book.setDirty();
                }));
    }

    private static void inspectStack(Focus f,List<Part> out) {
        var stack=f.stack();
        var root=ConceptRules.data(stack);
        if (root==null) return;
        String key=ConceptRules.key(stack);
        boolean loose=key.equals(PREFIX+"radial") || key.equals(PREFIX+"vertical");
        if (loose || MagneticBlocks.supports(stack) || key.equals("physics_gravity")) {
            String kind=key.endsWith("vertical") || key.equals("physics_gravity") ? "vertical" : "radial";
            out.add(new Part(kind,key+"-"+root.hashCode(),loose ? "方向纸" : "整张特性纸",
                    kind.equals("vertical") ? "控制生物和玩家的重力方向。" : "控制掉落物或经验球的移动方向。",
                    state(root),!loose,v->{
                        write(root,AXIS,v);
                        if (loose) root.putString(TAG_DISPLAY_LABEL,"方向 · "+axisName(kind,v));
                        ConceptRules.replace(stack,root.copy());
                    }));
        }
        var book=RelationBook.get(f.level());
        var edge=key.equals("relation:xp") ? book.stamped(root) : RelationCuts.magnet(book,stack);
        if (edge!=null && edge.signed(f.actor().getUUID(),RelationBook.MAGNET)
                && (!key.equals("relation:xp") || !edge.live())) {
            xp(out,book,edge);
        }
        if (stack.getItem() instanceof JsonTraitPaperItem) effect(out,stack,root,root,null,-1);
        var grafts=root.getList(ConceptItemGrafting.TAG_GRAFTED_TRAITS,Tag.TAG_COMPOUND);
        for (int i=0;i<grafts.size();i++) {
            var entry=grafts.getCompound(i);
            effect(out,stack,root,entry.getCompound("paperTag"),entry,i);
        }
    }

    private static boolean paired(String id) { return HEAL.equals(id) || HARM.equals(id); }

    static void copyEffectDirection(CompoundTag from,CompoundTag to) {
        if (from.getBoolean(FLIPPED) && paired(from.getString(TAG_EFFECT_ID))) to.putBoolean(FLIPPED,true);
    }

    static boolean selfTarget(CompoundTag descriptor,boolean beneficial) {
        return effectSelf(descriptor.getCompound("paperTag"),beneficial);
    }

    static boolean effectSelf(CompoundTag tag,boolean beneficial) {
        return beneficial ^ (paired(tag.getString(TAG_EFFECT_ID)) && tag.getBoolean(FLIPPED));
    }

    private static void mountedEffects(Focus f,List<Part> out) {
        var grants=MiningGrants.read(f);
        if (grants==null) return;
        for (String key:grants.getAllKeys()) {
            var state=grants.getCompound(key);
            var row=EffectRoutes.dose(state);
            if (row==null || ItemPowerActivation.inUse(state)) continue;
            String id=row.getString(TAG_EFFECT_ID);
            if (!paired(id)) continue;
            boolean flipped=row.getBoolean(FLIPPED);
            boolean originalHeal=HEAL.equals(id) ^ flipped;
            out.add(new Part(originalHeal ? "heal" : "harm","dose/"+key,"嫁接效果",
                    "只反转治疗和伤害，触发时机和对象保持不变。",flipped ? REVERSE : 0,false,v->{
                        var copy=grants.copy();
                        var current=copy.getCompound(key);
                        String next=flip(EffectRoutes.dose(current),originalHeal,v);
                        current.putString(TAG_SOURCE_ITEM_ID,next);
                        MiningGrants.store(f,copy);
                    }));
        }
    }

    private static String flip(CompoundTag tag,boolean originalHeal,int value) {
        String next=(originalHeal ^ (value==REVERSE)) ? HEAL : HARM;
        if (value==REVERSE) tag.putBoolean(FLIPPED,true);
        else tag.remove(FLIPPED);
        tag.putString(TAG_EFFECT_ID,next);
        return next;
    }

    private static void effect(List<Part> out,ItemStack stack,CompoundTag root,CompoundTag tag,CompoundTag entry,int index) {
        String id=tag.getString(TAG_EFFECT_ID);
        if (!KIND_EFFECT.equals(tag.getString(TAG_PAPER_KIND)) || !paired(id) || CarrierEffects.read(tag,id)==null) return;
        boolean flipped=tag.getBoolean(FLIPPED);
        boolean originalHeal=HEAL.equals(id) ^ flipped;
        String title=index<0 ? "效果纸" : "嫁接效果 "+(index+1);
        String hint="保留等级、触发几率和目标。亡灵仍遵循原效果规则。";
        out.add(new Part(originalHeal ? "heal" : "harm",index+"-"+root.hashCode(),title,hint,
                flipped ? REVERSE : 0,false,v->{
                    String next=flip(tag,originalHeal,v);
                    if (entry!=null) {
                        entry.putString("effectId",next);
                        entry.putString("label",CarrierEffects.effectLabel(tag));
                    }
                    ConceptRules.replace(stack,root.copy());
                }));
    }
}
