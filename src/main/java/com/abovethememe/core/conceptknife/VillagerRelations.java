package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RelationBook.Edge;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.PairRelations.*;

/** Move one temporary special-price term or one native job-site claim. The merchant owns all offers. */
public final class VillagerRelations {
    private VillagerRelations() {}

    private static int hero(Player player) {
        var effect=player.getEffect(MobEffects.HERO_OF_THE_VILLAGE);
        return effect==null ? -1 : effect.getAmplifier();
    }

    private static int duration(Player player) {
        var effect=player.getEffect(MobEffects.HERO_OF_THE_VILLAGE);
        return effect==null ? 0 : Math.max(0,effect.getDuration());
    }

    private static boolean involves(Edge edge,UUID who) {
        return edge.owner().equals(who) || edge.live() && edge.data().hasUUID("To") && edge.data().getUUID("To").equals(who);
    }

    private static Edge discount(RelationBook book,Villager v,UUID who) {
        for (Edge edge : book.forKind(PRICE).values())
            if (involves(edge,who) && edge.data().getUUID("From").equals(v.getUUID())) return edge;
        return null;
    }

    private static boolean canLend(ServerPlayer actor,RelationBook book,Villager v) {
        return book.current(actor.getUUID(),PRICE)==null && duration(actor)>0 && v.getTradingPlayer()==null
                && !v.isBaby() && v.getVillagerData().getProfession()!=VillagerProfession.NONE
                && v.getVillagerData().getProfession()!=VillagerProfession.NITWIT && discount(book,v,actor.getUUID())==null;
    }

    static void list(RelationCuts layer,Focus f,RelationBook book,Villager v,List<TraitEntry> rows) {
        var actor=f.actor();
        if (canLend(actor,book,v)) {
            layer.row(rows,PRICE+":"+v.getUUID(),"[关系] "+v.getDisplayName().getString()+" → "+actor.getName().getString()+" · 村庄英雄折扣",
                    "剩余 "+((duration(actor)+19)/20)+" 秒。"+hint(PRICE));
        }
        if (book.current(actor.getUUID(),JOB)!=null || hasSource(book,JOB,v.getUUID())) return;
        var old=workstation(actor,v);
        if (old!=null) layer.row(rows,JOB+":"+v.getUUID()+":"+old.asLong(),
                "[关系] "+v.getDisplayName().getString()+" → "+old.toShortString()+" · 工作站",hint(JOB));
    }

    static boolean prepare(ServerPlayer actor,RelationBook book,Villager v,String kind,String key,CompoundTag d) {
        if (kind.equals(PRICE)) {
            if (!key.equals(PRICE+":"+v.getUUID()) || !canLend(actor,book,v)) return false;
            d.putInt("Hero",hero(actor));
            d.putLong("Until",actor.serverLevel().getGameTime()+duration(actor));
            return true;
        }
        var old=workstation(actor,v);
        if (old==null || !key.equals(JOB+":"+v.getUUID()+":"+old.asLong()) || hasSource(book,JOB,v.getUUID())) return false;
        d.putLong("Old",old.asLong());
        d.putString("Label",d.getString("Label")+" → "+old.toShortString());
        return true;
    }

    static boolean lend(ServerPlayer actor,RelationBook book,Edge e,Villager v,ServerPlayer to) {
        if (actor==to || !near(actor,to) || !to.isShiftKeyDown() || v.getTradingPlayer()!=null
                || v.distanceToSqr(to)>100 || discount(book,v,to.getUUID())!=null
                || !valid(actor.serverLevel(),e,actor,v)) return false;
        connect(book,e,to);
        return true;
    }

    static boolean valid(ServerLevel level,Edge e,ServerPlayer owner,Villager v) {
        if (expired(e,level) || !v.isAlive() || !e.in(level) || hero(owner)!=e.data().getInt("Hero")
                || !owner.isAlive() || owner.level()!=level) return false;
        if (!e.live()) return true;
        return e.data().hasUUID("To") && level.getEntity(e.data().getUUID("To")) instanceof ServerPlayer to
                && to.isAlive() && !to.isSpectator();
    }

    private static int amount(int base,int amp) {
        return amp<0 ? 0 : Math.max(1,(int)Math.floor((.3+.0625*amp)*base));
    }

    // Vanilla has already applied reputation, demand and this customer's hero
    // adjustment. Change only the hero contribution, never clone the offers.
    public static void prices(Villager v,Player customer) {
        if (!(v.level() instanceof ServerLevel level)) return;
        var e=discount(RelationBook.get(level),v,customer.getUUID());
        if (e==null || !(level.getEntity(e.owner()) instanceof ServerPlayer owner) || !valid(level,e,owner,v)) return;
        int original=hero(customer);
        int transferred=e.data().getInt("Hero");
        int adjusted=e.owner().equals(customer.getUUID()) ? -1 : Math.max(original,transferred);
        for (var offer : v.getOffers()) {
            int base=offer.getBaseCostA().getCount();
            offer.addToSpecialPriceDiff(amount(base,original)-amount(base,adjusted));
        }
    }

    static void close(Villager v,Edge e) {
        Player trading=v.getTradingPlayer();
        if (trading==null || !involves(e,trading.getUUID())) return;
        if (trading.containerMenu instanceof MerchantMenu) trading.closeContainer();
        if (v.getTradingPlayer()==trading) v.setTradingPlayer(null);
    }

    static boolean stillEmployed(Villager v,Edge edge) {
        return edge.data().contains("Old") && v.getBrain().getMemory(MemoryModuleType.JOB_SITE)
                .filter(job -> job.dimension().equals(v.level().dimension()) && job.pos().asLong()==edge.data().getLong("Old")).isPresent();
    }

    private static boolean site(ServerPlayer actor,Villager v,BlockPos p,boolean vacant) {
        var level=actor.serverLevel();
        if (!level.hasChunkAt(p) || !level.getWorldBorder().isWithinBounds(p)
                || p.distToCenterSqr(actor.position())>100 || !level.mayInteract(actor,p)) return false;
        var pois=level.getPoiManager();
        var type=pois.getType(p);
        return type.isPresent() && type.equals(PoiTypes.forState(level.getBlockState(p)))
                && type.get().value().maxTickets()==1 && v.getVillagerData().getProfession().heldJobSite().test(type.get())
                && pois.getFreeTickets(p)==(vacant ? 1 : 0);
    }

    private static BlockPos workstation(ServerPlayer actor,Villager v) {
        if (v.isBaby() || v.isNoAi() || v.isPassenger() || v.getTradingPlayer()!=null
                || v.getBrain().hasMemoryValue(MemoryModuleType.POTENTIAL_JOB_SITE)) return null;
        var job=v.getBrain().getMemory(MemoryModuleType.JOB_SITE).orElse(null);
        return job!=null && job.dimension().equals(actor.level().dimension()) && site(actor,v,job.pos(),false) ? job.pos() : null;
    }

    static boolean move(ServerPlayer actor,Villager v,Edge e,BlockPos next) {
        var old=workstation(actor,v);
        if (old==null || !stillEmployed(v,e) || old.equals(next) || !site(actor,v,next,true)) return false;
        // Use the same multi-target overload as vanilla AcquirePoi. The single
        // block overload can move a solid POI's target to the roof above it.
        var route=v.getNavigation().createPath(java.util.Set.of(next),1);
        if (route==null || !route.canReach() || !route.getTarget().equals(next)) return false;
        var level=actor.serverLevel();
        var pois=level.getPoiManager();
        // Both checks and the swap run synchronously on the level thread. Roll
        // back the reservation if the original claim is no longer releasable.
        if (pois.take(v.getVillagerData().getProfession().heldJobSite(),(type,pos)->pos.equals(next),next,0).isEmpty())
            return false;
        if (!pois.release(old)) {
            pois.release(next);
            return false;
        }
        var brain=v.getBrain();
        brain.setMemory(MemoryModuleType.JOB_SITE,GlobalPos.of(level.dimension(),next.immutable()));
        brain.eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
        brain.eraseMemory(MemoryModuleType.PATH);
        var end=route.getEndNode();
        if (end!=null) brain.setMemory(MemoryModuleType.WALK_TARGET,new WalkTarget(end.asBlockPos(),.5f,0));
        v.getNavigation().moveTo(route,.5);
        ((Trip)v).above$visit(next.immutable());
        return true;
    }

    public interface Trip { void above$visit(BlockPos site); }

    // The normal work schedule may select a stroll before reaching the
    // new POI. Finish this one short trip, yielding to panic and trading.
    public static boolean walking(Villager v,BlockPos site) {
        var brain=v.getBrain();
        if (v.isPassenger() || v.isSleeping() || v.isTrading() || !v.level().hasChunkAt(site)
                || v.distanceToSqr(Vec3.atBottomCenterOf(site))<=2.25
                || brain.isActive(Activity.PANIC) || brain.isActive(Activity.HIDE)
                || brain.isActive(Activity.RAID) || brain.hasMemoryValue(MemoryModuleType.NEAREST_HOSTILE)
                || brain.getMemory(MemoryModuleType.JOB_SITE).filter(job -> job.pos().equals(site)
                    && job.dimension().equals(v.level().dimension())).isEmpty()) return false;
        var nav=v.getNavigation();
        if (!nav.isDone() && nav.getTargetPos()!=null && nav.getTargetPos().distManhattan(site)<=1) return true;
        var path=nav.createPath(java.util.Set.of(site),1);
        if (path==null || !path.canReach() || path.getEndNode()==null) return false;
        brain.setMemory(MemoryModuleType.WALK_TARGET,new WalkTarget(path.getEndNode().asBlockPos(),.5f,0));
        nav.moveTo(path,.5);
        return true;
    }
}
