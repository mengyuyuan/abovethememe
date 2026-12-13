package com.abovethememe.core.anomaly;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.core.anomaly.Loan.Power;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.madubiao.BadgeTransfer;
import com.abovethememe.core.madubiao.MadubiaoManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

/** Moves the borrowed stamp only. The actual badge and its world state never leave containment. */
public final class CopperTrail {
    private CopperTrail() {}
    static final String ROUTE="abovethememe:copper_loan_route";
    private static final DustParticleOptions COPPER=new DustParticleOptions(new Vector3f(.81f,.32f,.075f),.7f);

    static boolean accepts(LivingEntity next) {
        return MadubiaoManager.isEligibleTarget(next) && !next.isSpectator();
    }

    static void start(LivingEntity host,ServerPlayer user) {
        var route=new CompoundTag();
        route.putUUID("actor",user.getUUID());
        route.putLong("seek",host.level().getGameTime()+40);
        host.getPersistentData().put(ROUTE,route);
    }

    private static boolean allowed(ServerLevel sl,LivingEntity host,LivingEntity next,UUID actor) {
        if (host==next || !accepts(next) || host.distanceToSqr(next)>36 || !AnomalyRules.beforeHorseTransfer(sl,host,next))
            return false;
        if (next instanceof OwnableEntity pet && pet.getOwnerUUID()!=null && !actor.equals(pet.getOwnerUUID())) return false;
        var player=sl.getServer().getPlayerList().getPlayer(actor);
        return (!(next instanceof Player) || player!=null && next.isShiftKeyDown())
                && ConceptKnifeDispatcher.canConceptKnifeCut(player,next);
    }

    private static boolean flat(LivingEntity host) {
        return Flat2dCapabilityProvider.get(host).map(c->c.is2d()).orElse(false);
    }

    private static boolean floor(ServerLevel sl,BlockPos at) {
        if (!sl.hasChunkAt(at) || !sl.getWorldBorder().isWithinBounds(at)) return false;
        var state=sl.getBlockState(at);
        var above=sl.getBlockState(at.above());
        return state.isFaceSturdy(sl,at,Direction.UP) && !state.is(Blocks.MAGMA_BLOCK)
                && !state.is(Blocks.CACTUS) && above.getFluidState().isEmpty()
                && above.getCollisionShape(sl,at.above()).isEmpty() && !above.is(Blocks.FIRE)
                && !above.is(Blocks.SOUL_FIRE);
    }

    /** Bounded search on contiguous walkable upper faces. Never probe an unloaded chunk. */
    public static List<BlockPos> path(ServerLevel sl,LivingEntity a,LivingEntity b) {
        if (!a.onGround() || !b.onGround() || a.getDeltaMovement().y>.1 || b.getDeltaMovement().y>.1)
            return List.of();
        var start=SealLab.under(a);
        var end=SealLab.under(b);
        if (!floor(sl,start) || !floor(sl,end) || start.distManhattan(end)>10) return List.of();
        var previous=new HashMap<BlockPos,BlockPos>();
        var queue=new ArrayDeque<BlockPos>();
        previous.put(start,start);
        queue.add(start);
        while (!queue.isEmpty() && previous.size()<=112) {
            var pos=queue.remove();
            if (pos.equals(end)) {
                var steps=new ArrayList<BlockPos>();
                for (var p=end;!p.equals(start);p=previous.get(p)) steps.add(p);
                steps.add(start);
                Collections.reverse(steps);
                return steps;
            }
            for (var side:Direction.Plane.HORIZONTAL) {
                var q=pos.relative(side);
                if (previous.containsKey(q) || q.distManhattan(end)+q.distManhattan(start)>12 || !floor(sl,q)) continue;
                queue.add(q);
                previous.put(q,pos);
            }
        }
        return List.of();
    }

    private static void hoof(ServerLevel sl,List<BlockPos> path,long left) {
        int index=Math.min(path.size()-1,(int)(path.size()*Math.max(0,24-left)/24));
        var at=path.get(index);
        var center=Vec3.atBottomCenterOf(at.above()).add(0,.035,0);
        var facing=path.get(Math.min(index+1,path.size()-1)).subtract(path.get(Math.max(0,index-1)));
        double yaw=Math.atan2(facing.getZ(),facing.getX());
        for (int i=-4;i<=4;i++) {
            double t=yaw+i*.56;
            sl.sendParticles(COPPER,center.x+.19*Math.cos(t),center.y,center.z+.19*Math.sin(t),1,.007,.003,.007,0);
        }
        sl.playSound(null,at,SoundEvents.HORSE_STEP,SoundSource.NEUTRAL,.5f,.78f+.05f*index);
    }

    private static void reset(CompoundTag route,long now) {
        route.remove("target");
        route.remove("session");
        route.remove("surface");
        route.putLong("seek",now+60);
    }

    public static void tick(ServerLevel sl,LivingEntity host) {
        var data=host.getPersistentData();
        if (!Loan.body(sl,host,Power.RIDE)) { data.remove(ROUTE); return; }
        var route=data.getCompound(ROUTE);
        if (!route.hasUUID("actor") || !host.isAlive() || host.isSpectator()) return;
        long now=sl.getGameTime();
        if (route.getLong("seek")>now) return;
        UUID actor=route.getUUID("actor");
        var link=Loan.body(sl,host,Power.FLAT)?SealLab.track(sl,host):null;
        if (!route.hasUUID("target")) {
            var next=sl.getEntitiesOfClass(LivingEntity.class,host.getBoundingBox().inflate(6),
                    e->allowed(sl,host,e,actor) && (link!=null && SealLab.track(sl,e)!=null
                            || BadgeTransfer.bond(host,e).ordinal()<=BadgeTransfer.Bond.CONTACT.ordinal()))
                    .stream().min(Comparator.<LivingEntity>comparingInt(e->BadgeTransfer.bond(host,e).ordinal())
                            .thenComparingDouble(e->e.distanceToSqr(host))).orElse(null);
            if (next==null) { route.putLong("seek",now+12); return; }
            route.putUUID("target",next.getUUID());
            route.putInt("bond",BadgeTransfer.bond(host,next).ordinal());
            route.putLong("due",now+24);
            if (link!=null && SealLab.track(sl,next)!=null) route.putUUID("session",link.getUUID("session"));
            sl.playSound(null,host.blockPosition(),SoundEvents.CHAIN_HIT,SoundSource.NEUTRAL,.6f,.74f);
        }
        boolean trial=route.hasUUID("session");
        if (!(sl.getEntity(route.getUUID("target")) instanceof LivingEntity next) || !allowed(sl,host,next,actor)
                || BadgeTransfer.bond(host,next).ordinal()>route.getInt("bond")
                || trial && (link==null || !route.getUUID("session").equals(link.getUUID("session"))
                || SealLab.track(sl,next)==null)) {
            reset(route,now);
            return;
        }
        long left=route.getLong("due")-now;
        if (trial && (flat(next) || route.getBoolean("surface"))) {
            var path=path(sl,host,next);
            if (!flat(next) || path.isEmpty()) { reset(route,now); return; }
            if (!route.getBoolean("surface")) {
                route.putBoolean("surface",true);
                route.putLong("due",now+24);
                left=24;
                SealLab.pulse(sl,link);
            }
            hoof(sl,path,left);
        }
        if (left>0) return;
        boolean slide=trial && route.getBoolean("surface");
        if (!slide && BadgeTransfer.bond(host,next).ordinal()>BadgeTransfer.Bond.CONTACT.ordinal()) {
            reset(route,now);
            return;
        }
        Loan.moveCopper(sl,host,next,slide);
        data.remove(ROUTE);
        reset(route,now+40);
        next.getPersistentData().put(ROUTE,route);
        sl.playSound(null,next.blockPosition(),SoundEvents.CHAIN_HIT,SoundSource.NEUTRAL,.7f,1.36f);
    }
}
