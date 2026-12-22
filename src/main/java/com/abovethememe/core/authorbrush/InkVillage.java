package com.abovethememe.core.authorbrush;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import java.util.List;

import static com.abovethememe.core.authorbrush.InkSentence.error;

/** A trade leaves a fact, not a redeemable copy of a stack. A change in gossip belongs
 * to the customer of that trade. A rescue belongs to the person who actually wrote it. */
public final class InkVillage {
    static final String CREDIT="记住这份善意", RESCUE="认我为救命恩人", STOCK="这笔买卖不占次数";
    public interface Uses { void above$adjustUses(int uses); }
    private InkVillage() {}
    private static String item(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem())+"*"+stack.getCount();
    }
    private static String recipe(MerchantOffer offer) {
        return item(offer.getBaseCostA())+"+"+item(offer.getCostB())+"="+item(offer.getResult());
    }
    private static void identity(Villager v,CompoundTag m) {
        m.putString("profession",String.valueOf(BuiltInRegistries.VILLAGER_PROFESSION.getKey(v.getVillagerData().getProfession())));
        m.putInt("rank",v.getVillagerData().getLevel());
        if (v.hasCustomName()) m.putString("called",v.getName().getString());
    }
    public static void bought(Villager shop,MerchantOffer offer) {
        if (!(shop.level() instanceof ServerLevel sl) || !(shop.getTradingPlayer() instanceof ServerPlayer buyer)
                || shop.getOffers().indexOf(offer)<0 || offer.getUses()<=0) return;
        var m=new CompoundTag();
        if (FutureBook.watching(buyer))
            new FutureBook.Event(FutureLine.When.TRADE,buyer).with(shop).with(offer.getResult()).fire();
        identity(shop,m);
        m.putBoolean("trade",true);
        m.putInt("index",shop.getOffers().indexOf(offer));
        m.putInt("uses",offer.getUses());
        m.putString("recipe",recipe(offer));
        BrushTraces.describe(m,buyer,shop,"trade#"+offer.getResult().getDescriptionId());
        var deal=RealityLogLedger.appendEntry(RealityLogEntry.Category.STORY,
                buyer.getName().getString()+"从"+shop.getName().getString()+"手里买下了"+offer.getResult().getHoverName().getString(),
                false,sl.dimension().location().toString(),shop.blockPosition(),List.of(shop.getUUID(),buyer.getUUID()),m);
        if (deal!=null) shop.getPersistentData().putInt("abovethememe:last_deal",deal.id());
    }
    // A different ending may bring in a real nearby guardian. It does not claim the
    // golem was present before, or infer the cause of a different villager's death.
    static LivingEntity guard(ServerLevel sl,RealityLogEntry e) {
        var origin=e.originPos();
        if (InkArchive.related(e).stream().noneMatch(row->!row.redacted() && !row.locked()
                && row.category()==RealityLogEntry.Category.EXPLOSION)) return null;
        return sl.getEntitiesOfClass(LivingEntity.class,new net.minecraft.world.phys.AABB(origin).inflate(32),
                        g->g.isAlive() && g.getType()==net.minecraft.world.entity.EntityType.IRON_GOLEM
                        && !g.isPassenger() && !g.isVehicle() && !VoidPrisonManager.isImprisoned(g.getUUID())
                        && g.blockPosition().distSqr(origin)<=32*32)
                .stream().min(java.util.Comparator.comparingDouble((LivingEntity g)->g.blockPosition().distSqr(origin))
                        .thenComparing(LivingEntity::getUUID)).orElse(null);
    }
    record Arrival(LivingEntity guardian,net.minecraft.world.phys.Vec3 point) {
        void arrive(ServerLevel sl,ServerPlayer actor) {
            var start=guardian.blockPosition();
            if (guardian instanceof net.minecraft.world.entity.Mob mob) mob.getNavigation().stop();
            guardian.moveTo(point.x,point.y,point.z,guardian.getYRot(),guardian.getXRot());
            guardian.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            guardian.fallDistance=0;
            AuthorInk.show(sl,actor,AuthorInk.Path.TURN,List.of(start,guardian.blockPosition()));
        }
    }
    static Arrival arrive(ServerLevel sl,RealityLogEntry e,List<RealityLogEntry> dead) {
        var guard=guard(sl,e);
        if (guard==null) throw error("这场爆炸附近已没有能赶到的铁傀儡");
        var reserved=new java.util.HashSet<net.minecraft.core.BlockPos>();
        for (var record:dead) {
            reserved.add(record.originPos());
            reserved.add(record.originPos().above());
        }
        var point=LifeHistory.stand(sl,guard,net.minecraft.world.phys.Vec3.atBottomCenterOf(e.originPos()),reserved);
        return new Arrival(guard,point);
    }
    static void remember(LivingEntity entity,CompoundTag m) {
        if (!(entity instanceof Villager v)) return;
        identity(v,m);
        int last=v.getPersistentData().getInt("abovethememe:last_deal");
        if (last>0) m.putInt("lastDeal",last);
    }
    static RealityLogEntry last(RealityLogEntry e) {
        int last=e.meta().getInt("lastDeal");
        if (last<=0 || e.entityUuids().isEmpty()) return null;
        var deal=InkArchive.find(last);
        return deal!=null && !deal.locked() && !deal.redacted() && deal.meta().getBoolean("trade")
                && deal.dimensionId().equals(e.dimensionId()) && !deal.entityUuids().isEmpty()
                && deal.entityUuids().get(0).equals(e.entityUuids().get(0))?deal:null;
    }
    static void back(RealityLogEntry e,LivingEntity result,ServerPlayer rescuer) {
        if (!(result instanceof Villager v)) return;
        var deal=last(e);
        if (deal!=null) {
            InkArchive.retarget(deal,0,v.getUUID());
            v.getPersistentData().putInt("abovethememe:last_deal",deal.id());
        }
        if (!e.entityUuids().isEmpty() && !v.getUUID().equals(e.entityUuids().get(0))) {
            var former=e.entityUuids().get(0);
            for (var memory:InkArchive.of(former,Integer.MAX_VALUE)) {
                if (InkGrudge.memory(memory) && memory.id()<e.id() && memory.entityUuids().get(0).equals(former)
                        && e.meta().getString("inkPrint").equals(memory.meta().getString("inkPrint")))
                    InkArchive.retarget(memory,0,v.getUUID());
            }
        }
        if (rescuer!=null) v.getGossips().add(rescuer.getUUID(),GossipType.MAJOR_POSITIVE,20);
    }
    private static Villager shop(ServerLevel level,RealityLogEntry e) {
        return e.entityUuids().size()==2 && level.getEntity(e.entityUuids().get(0)) instanceof Villager v && v.isAlive()?v:null;
    }
    private static MerchantOffer receipt(Villager v,RealityLogEntry e) {
        var m=e.meta();
        if (v==null || m.getBoolean("refunded") || v.getPersistentData().getInt("abovethememe:last_deal")!=e.id()) return null;
        int n=m.getInt("index");
        if (n<0 || n>=v.getOffers().size()) return null;
        var offer=v.getOffers().get(n);
        return offer.getUses()>0 && offer.getUses()==m.getInt("uses") && recipe(offer).equals(m.getString("recipe"))?offer:null;
    }
    static List<String> choices(ServerLevel level,RealityLogEntry e) {
        var v=shop(level,e);
        if (v==null) return List.of();
        var list=new java.util.ArrayList<String>();
        if (receipt(v,e)!=null) list.add(STOCK);
        if (!e.meta().getBoolean("credited")) list.add(CREDIT);
        return list;
    }
    static String write(ServerLevel level,RealityLogEntry e,String line) {
        var v=shop(level,e);
        if (v==null) throw error("要等这位村民回到世上，才能改写这笔买卖");
        if (STOCK.equals(line)) {
            var offer=receipt(v,e);
            if (offer==null) throw error("这笔买卖之后，货物或次数已经变了");
            ((Uses)(Object)offer).above$adjustUses(offer.getUses()-1);
            e.meta().putBoolean("refunded",true);
            return "他又能卖一次了。原来的货款和物品留在原处";
        }
        if (CREDIT.equals(line) && !e.meta().getBoolean("credited")) {
            v.getGossips().add(e.entityUuids().get(1),GossipType.MINOR_POSITIVE,10);
            e.meta().putBoolean("credited",true);
            return "他记住了那位客人的好意";
        }
        throw error("这笔交易没有留下可改的次数或印象");
    }
}
