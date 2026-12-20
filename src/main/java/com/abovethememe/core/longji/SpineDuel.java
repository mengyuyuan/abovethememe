package com.abovethememe.core.longji;

import com.abovethememe.util.EntityUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.UUID;

/** A challenge begins with a sightline, never a proximity scan. Server-thread state is
 * deliberately transient. The zero armor modifier only synchronizes the bracers. */
public final class SpineDuel {
    private static final UUID BRACERS=UUID.fromString("76549c71-5124-4802-9209-b01c575c1009");
    private static final Map<LivingEntity,SpineDuel> DUELS=new IdentityHashMap<>();
    private final LinkedHashSet<ServerPlayer> challengers=new LinkedHashSet<>();
    private final boolean aggressive;
    private int nextPath, nextPunch;
    private boolean left;

    private SpineDuel(LivingEntity target) {
        SpineEvents.modifier(target.getAttribute(Attributes.ARMOR),BRACERS,0,true);
        aggressive=target instanceof Mob m && m.isAggressive();
        if(target.isUsingItem() && SpineCombat.ranged(target.getUseItem())) target.stopUsingItem();
        if(target instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setAggressive(false);
            if(mob.isSleeping()) mob.stopSleeping();
            if(mob instanceof Creeper creeper) creeper.setSwellDir(-1);
            if(mob instanceof WitherBoss boss) boss.setAlternativeTarget(0,0);
        }
    }

    public static boolean marked(LivingEntity target) {
        return SpineEvents.present(target.getAttribute(Attributes.ARMOR),BRACERS);
    }

    public static boolean engaged(LivingEntity target) {
        return !target.level().isClientSide && DUELS.containsKey(target);
    }

    static void sight(ServerPlayer hero) {
        if(!hero.isAlive() || hero.isSpectator() || hero.isRemoved()) return;
        Vec3 eye=hero.getEyePosition(), end=eye.add(hero.getLookAngle().scale(64));
        var hit=ProjectileUtil.getEntityHitResult(hero,eye,end,new AABB(eye,end).inflate(1),
                e->e.isPickable() && !e.isSpectator() && e.isAlive(),eye.distanceToSqr(end));
        if(hit==null) return;
        LivingEntity target=EntityUtils.unwrapLiving(hit.getEntity());
        if(target==hero || !(target instanceof Mob || target instanceof Player)
                || !target.isAlive() || target.isSpectator()) return;
        SpineDuel duel=DUELS.get(target);
        if(duel!=null && duel.challengers.contains(hero)) return;
        var wall=hero.level().clip(new ClipContext(eye,hit.getLocation(),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,hero));
        if(wall.getType()!=HitResult.Type.MISS) return;
        DUELS.computeIfAbsent(target,SpineDuel::new).challengers.add(hero);
    }

    private void restore(LivingEntity target) {
        SpineEvents.modifier(target.getAttribute(Attributes.ARMOR),BRACERS,0,false);
        if(target instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setAggressive(aggressive);
            if(mob instanceof WitherBoss boss) {
                for(int i=0;i<3;i++) boss.setAlternativeTarget(i,0);
            }
            if(mob instanceof EnderDragon dragon && dragon.getPhaseManager().getCurrentPhase()
                    .getPhase()==EnderDragonPhase.CHARGING_PLAYER)
                dragon.getPhaseManager().setPhase(EnderDragonPhase.HOLDING_PATTERN);
        }
    }

    static void release(ServerPlayer hero) {
        var it=DUELS.entrySet().iterator();
        while(it.hasNext()) {
            var entry=it.next();
            SpineDuel duel=entry.getValue();
            if(duel.challengers.remove(hero) && duel.challengers.isEmpty()) {
                LivingEntity target=entry.getKey();
                it.remove();
                duel.restore(target);
            }
        }
    }

    static void depart(Entity entity) {
        if(DUELS.isEmpty() || !(entity instanceof LivingEntity living)) return;
        SpineDuel duel=DUELS.remove(living);
        if(duel!=null) duel.restore(living);
        if(entity instanceof ServerPlayer hero) release(hero);
    }

    private static ServerPlayer opponent(Mob mob) {
        SpineDuel duel=DUELS.get(mob);
        if(duel==null) return null;
        for(ServerPlayer p:duel.challengers)
            if(p.level()==mob.level() && p.isAlive() && !p.isRemoved() && !p.isSpectator()
                    && SpineBody.giant(p)) return p;
        depart(mob);
        return null;
    }

    // Dragons steer their multipart body in aiStep and do not run the regular mob goal loop.
    public static void dive(EnderDragon dragon) {
        ServerPlayer hero=opponent(dragon);
        if(hero==null || !dragon.isAlive() || dragon.getPhaseManager().getCurrentPhase()
                .getPhase()==EnderDragonPhase.DYING) return;
        var phases=dragon.getPhaseManager();
        phases.setPhase(EnderDragonPhase.CHARGING_PLAYER);
        phases.getPhase(EnderDragonPhase.CHARGING_PLAYER).setTarget(hero.getBoundingBox().getCenter());
    }

    /** Pause goals without deleting any of them. Keep the original movement controllers
     * for ground pathfinding and put airborne attackers on an actual collision course. */
    public static boolean fight(Mob mob) {
        ServerPlayer hero=opponent(mob);
        if(hero==null || mob instanceof EnderDragon) return false;
        SpineDuel duel=DUELS.get(mob);
        if(mob instanceof WitherBoss boss) {
            if(boss.getInvulnerableTicks()>0) return true;
            boss.setAlternativeTarget(1,hero.getId());
            boss.setAlternativeTarget(2,hero.getId());
        }
        Vec3 aim=hero.getBoundingBox().getCenter();
        Vec3 delta=aim.subtract(mob.getBoundingBox().getCenter());
        mob.getSensing().tick();
        boolean ram=mob instanceof WitherBoss;
        double reach=ram?1.38:.78;
        boolean close=mob.getBoundingBox().inflate(reach,.58,reach).intersects(hero.getBoundingBox())
                && (!ram || Math.abs(delta.y)<1.35) && mob.getSensing().hasLineOfSight(hero);
        boolean flying=ram || mob instanceof FlyingMob || mob.isNoGravity()
                || mob.getMoveControl() instanceof FlyingMoveControl
                || mob.getNavigation() instanceof FlyingPathNavigation;
        if(flying || mob.isInWater()) {
            // Give the Wither's long arms room to retract and show the wind-up before
            // the next rush. Maintain eye contact while backing away from the player.
            int remaining=duel.nextPunch-mob.tickCount;
            double speed=close ? 0 : ram ? .88 : flying ? .55 : .32;
            if(ram && remaining>7 && delta.horizontalDistanceSqr()<20)
                speed=remaining>12 ? -.27 : 0;
            Vec3 velocity=delta.normalize().scale(speed);
            mob.setDeltaMovement(mob.getDeltaMovement().lerp(velocity,ram && speed<=0?.72:close?.45:.32));
            if(delta.horizontalDistanceSqr()>.01)
                mob.setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
        } else {
            var path=mob.getNavigation();
            if(close) path.stop();
            else if(mob.tickCount>=duel.nextPath) {
                duel.nextPath=mob.tickCount+8;
                path.moveTo(hero,1.3);
            }
            path.tick();
            if(!close && path.isDone() && mob.getSensing().hasLineOfSight(hero))
                mob.getMoveControl().setWantedPosition(hero.getX(),hero.getY(),hero.getZ(),1.3);
            mob.getMoveControl().tick();
            mob.getJumpControl().tick();
        }
        mob.getLookControl().setLookAt(aim.x,aim.y,aim.z,45,40);
        mob.getLookControl().tick();
        if(close && mob.tickCount>=duel.nextPunch) {
            duel.nextPunch=mob.tickCount+18;
            mob.swing(duel.left ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            duel.left=!duel.left;
            var strength=mob.getAttribute(Attributes.ATTACK_DAMAGE);
            float damage=mob instanceof WitherBoss ? 14 : strength==null ? 3 : (float)Math.max(2,strength.getValue());
            hero.hurt(mob.damageSources().mobAttack(mob),damage);
            if(ram) mob.setDeltaMovement(delta.normalize().scale(-.33));
        }
        return true;
    }
}
