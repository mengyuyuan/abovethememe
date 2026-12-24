package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.function.IntConsumer;

import static com.abovethememe.item.JsonTraitPaperItem.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** The start condition, physical source, generated source and debit are independently transferable. */
public final class ArrowRules implements RuleLayer {
    static final String PREFIX="arrow_rule:";
    static final String INNATE="bio:generate_arrows";
    // A primitive value in the portable item state, so whole-power cuts carry the same losses.
    private static final String DELTA="MemeArrowRules";
    private static final int CHECK=1, QUIVER=2, COST=4, CREATE=8;
    private static final int BOW=CHECK|QUIVER|COST, SKELETON=CREATE;
    private static final int ALL=BOW|SKELETON;

    private enum Part {
        REQUIRE(CHECK,"check","检查是否有箭","只管能否开始蓄力。移除后仍需弹体来源和实际费用。"),
        INVENTORY(QUIVER,"quiver","从背包取弹体","沿用实际箭种和数据。骷髅改从手中取。与生成同时存在时优先用实物。"),
        GENERATE(CREATE,"create","生成普通箭","没有实物来源时生成普通箭。若仍要扣箭，须另备一支支付。"),
        SPEND(COST,"cost","实际扣箭","成功发射才结算。切走后仍需弹体，保留弓的耐久消耗。");

        final int bit;
        final String key,title,hint;
        Part(int bit,String key,String title,String hint) {
            this.bit=bit;
            this.key=key;
            this.title=title;
            this.hint=hint;
        }
    }

    private record Host(int rules,String id,IntConsumer save) {
        boolean has(Part part) { return (rules & part.bit)!=0; }
        String ticket(Part part) { return part.key+"/"+rules+"/"+id; }
    }

    private static int read(CompoundTag tag,int base) {
        return base ^ (tag==null ? 0 : tag.getInt(DELTA)&ALL);
    }
    private static void write(CompoundTag tag,int base,int value) {
        if (base==value) tag.remove(DELTA);
        else tag.putInt(DELTA,base^value);
    }

    /** A whole power on a sheet or a graft uses the same source_item_nbt as its native replay. */
    private static Host stored(ItemStack stack,CompoundTag root,CompoundTag paper,int slot) {
        if (!KIND_ITEM_SPECIAL.equals(paper.getString(TAG_PAPER_KIND))
                || !BowCallbacks.supported(ItemPowerActivation.source(paper))) return null;
        var state=paper.getCompound(TAG_SOURCE_ITEM_NBT);
        return new Host(read(state,BOW),"power"+slot+"-"+paper.hashCode(),v->{
            write(state,BOW,v);
            if (state.isEmpty()) paper.remove(TAG_SOURCE_ITEM_NBT);
            else paper.put(TAG_SOURCE_ITEM_NBT,state);
            ConceptRules.replace(stack,root.copy());
        });
    }

    private static Host host(Focus f) {
        if (f.item()) {
            var stack=f.stack();
            if (stack.getCount()!=1) return null;
            var tag=ConceptRules.data(stack);
            if (BowCallbacks.supported(stack.getItem()) && (tag==null || !tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_SPECIAL))) {
                return new Host(read(tag,BOW),"bow-"+stack.getDescriptionId().hashCode(),v->{
                    if (v==BOW) ConceptRules.clear(stack,DELTA);
                    else {
                        var next=ConceptRules.write(stack).copy();
                        write(next,BOW,v);
                        ConceptRules.replace(stack,next);
                    }
                });
            }
            if (tag==null) return null;
            if (stack.getItem() instanceof JsonTraitPaperItem) {
                var paperHost=stored(stack,tag,tag,-1);
                if (paperHost!=null) return paperHost;
            }
            var list=ConceptItemGrafting.getGraftedTraitsTag(stack);
            for (int i=0;i<list.size();i++) {
                var found=stored(stack,tag,list.getCompound(i).getCompound("paperTag"),i);
                if (found!=null) return found;
            }
        } else if (f.target() instanceof AbstractSkeleton skeleton && ConceptKnifeDispatcher.canConceptKnifeCut(f.actor(),skeleton)) {
            var tag=skeleton.getPersistentData();
            return new Host(read(tag,SKELETON),skeleton.getUUID().toString(),v->write(tag,SKELETON,v));
        }
        return null;
    }

    @Override public String prefix() { return PREFIX; }

    @Override public void list(Focus f,List<TraitEntry> entries) {
        var host=host(f);
        if (host==null) return;
        boolean skeleton=f.target() instanceof AbstractSkeleton;
        boolean loaded=skeleton ? !held((AbstractSkeleton)f.target()).isEmpty()
                : !f.actor().getProjectile(f.stack().getItem() instanceof BowItem ? f.stack() : new ItemStack(Items.BOW)).isEmpty();
        String status=status(host.rules,loaded);
        for (var part:Part.values()) {
            if (host.has(part)) row(entries,host.ticket(part),"[投射] "+part.title,
                    part.hint+"\n"+status);
        }
        if (!status.isEmpty() && (host.rules!=(skeleton ? SKELETON : BOW) || !loaded && !skeleton))
            entries.add(new TraitEntry(KIND_RULE,0,PREFIX+"status","[投射] "+status,
                    "起手检查、弹体来源和实际扣箭分别结算。缺失的部分可以直接贴回。",true));
    }

    private static String status(int rules,boolean loaded) {
        if ((rules & (QUIVER|CREATE))==0 || (!loaded && (rules&CREATE)==0)) return "缺少弹体";
        if (!loaded && (rules&CHECK)!=0) return "缺少起手检查所需的箭";
        if (!loaded && (rules&COST)!=0) return "缺少扣费所需的箭";
        return ((rules&QUIVER)!=0 && loaded ? "实物弹体" : "生成弹体")
                +((rules&COST)!=0 ? " · 按原规则扣箭" : " · 不扣箭");
    }

    @Override public ItemStack cut(Focus f,String key) {
        var host=host(f);
        if (host!=null) for (var part:Part.values()) {
            if (!host.has(part) || !host.ticket(part).equals(key)) continue;
            var sheet=paper(part.key,"投射 · "+part.title,part.hint);
            host.save.accept(host.rules & ~part.bit);
            return sheet;
        }
        return ItemStack.EMPTY;
    }

    static ItemStack innatePaper() {
        var part=Part.GENERATE;
        return ConceptRules.paper(PREFIX+part.key,"投射 · "+part.title,part.hint);
    }

    static ItemStack fallback(Player player,ItemStack bow,ItemStack real) {
        if (!real.isEmpty() || !(bow.getItem() instanceof BowItem) || disconnected(bow)) return real;
        var cap=SeveredCapabilityProvider.get(player).orElse(null);
        return cap!=null && cap.getBorrowedBioPassives().contains(INNATE) ? new ItemStack(Items.ARROW) : real;
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        if (Part.GENERATE.key.equals(key) && f.target() instanceof Player player) {
            var cap=SeveredCapabilityProvider.get(player).orElse(null);
            if (cap==null || cap.getBorrowedBioPassives().contains(INNATE)) return false;
            EntityReturn.lend(cap,"bio:"+INNATE,ConceptRules.data(paper));
            cap.addBorrowedBioPassive(INNATE);
            SeveredCapabilityProvider.syncToPersistentData(player,cap);
            ConceptKnifeDispatcher.syncSever(player);
            return true;
        }
        var host=host(f);
        if (host!=null) for (var part:Part.values()) {
            if (!part.key.equals(key) || host.has(part)) continue;
            host.save.accept(host.rules|part.bit);
            return true;
        }
        return false;
    }

    private static int rules(ItemStack bow) {
        return bow.getItem() instanceof BowItem ? read(ConceptRules.data(bow),BOW) : BOW;
    }
    static boolean modified(ItemStack bow) { return rules(bow)!=BOW; }
    public static boolean needsCheck(ItemStack bow) { return (rules(bow)&CHECK)!=0; }
    public static boolean free(ItemStack bow) { return (rules(bow)&COST)==0; }
    public static boolean generateOnly(ItemStack bow) { return (rules(bow)&(QUIVER|CREATE))==CREATE; }
    public static boolean disconnected(ItemStack bow) { return (rules(bow)&(QUIVER|CREATE))==0; }

    /** The dummy used for the start check never crosses the boundary to the release callback. */
    public static ItemStack start(ItemStack bow,ItemStack actual) {
        return actual.isEmpty() && !needsCheck(bow) ? new ItemStack(Items.ARROW) : actual;
    }

    public static ItemStack release(Player player,ItemStack bow,ItemStack actual) {
        int rules=rules(bow);
        if (rules==BOW || !actual.isEmpty()) return actual;
        if ((rules & CREATE)!=0 && (rules & COST)==0) return new ItemStack(Items.ARROW);
        if (!player.level().isClientSide) ConceptSight.tell(player,Component.literal(status(rules,false)),true);
        return actual;
    }

    private static ItemStack held(AbstractSkeleton skeleton) {
        var off=skeleton.getOffhandItem();
        if (off.getItem() instanceof ArrowItem) return off;
        var main=skeleton.getMainHandItem();
        return main.getItem() instanceof ArrowItem ? main : ItemStack.EMPTY;
    }

    public static boolean skeletonReady(AbstractSkeleton skeleton) {
        int rules=read(skeleton.getPersistentData(),SKELETON);
        if (rules==SKELETON) return true;
        if ((rules&(QUIVER|CREATE))==0) return false;
        if (!held(skeleton).isEmpty()) return true;
        return (rules&CREATE)!=0 && (rules&(CHECK|COST))==0;
    }
    public static ItemStack skeletonSource(AbstractSkeleton skeleton,ItemStack original) {
        int rules=read(skeleton.getPersistentData(),SKELETON);
        if ((rules&QUIVER)!=0 && !held(skeleton).isEmpty()) return held(skeleton);
        return original;
    }
    public static void skeletonPaid(AbstractSkeleton skeleton) {
        if ((read(skeleton.getPersistentData(),SKELETON)&COST)!=0) held(skeleton).shrink(1);
    }
}
