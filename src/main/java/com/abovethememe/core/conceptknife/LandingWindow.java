package com.abovethememe.core.conceptknife;

import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import java.util.WeakHashMap;

/** Only inspected falls need a menu identity. Never let a stale click arm the next fall. */
final class LandingWindow {
    private static final WeakHashMap<LivingEntity,String> seen=new WeakHashMap<>();
    private LandingWindow() {}

    static boolean descending(LivingEntity target) {
        return target.isAlive() && !target.onGround() && !target.isPassenger() && !target.isFallFlying()
                && !target.isInWaterOrBubble() && !target.isInLava() && !target.onClimbable()
                && target.fallDistance>0 && target.getDeltaMovement().y<0;
    }

    static boolean protectedFromCut(LivingEntity target) {
        return VoidPrisonManager.isImprisoned(target.getUUID());
    }

    static void observe(LivingEntity target) {
        if (!seen.isEmpty() && seen.containsKey(target) && !descending(target)) seen.remove(target);
    }

    static String key(LivingEntity target) {
        return seen.computeIfAbsent(target,t -> "fall/"+UUID.randomUUID());
    }

    static boolean available(ServerPlayer actor,LivingEntity target) {
        return (actor==target || target instanceof Mob && actor.hasLineOfSight(target))
                && PairRelations.near(actor,target) && !protectedFromCut(target) && descending(target);
    }

    static boolean take(ServerPlayer actor,LivingEntity target,String key) {
        return available(actor,target) && seen.remove(target,key);
    }

    static boolean quick(ServerPlayer actor,LivingEntity target) {
        if (!(target instanceof Mob) || !BladeRules.permitsShortcut(actor) || !available(actor,target)) return false;
        var f=ConceptRules.entity(actor,target);
        return ConceptRules.cut(f,new SeverTraitRequestPacket(f.mode(),target.getId(),BlockPos.ZERO,
                SeverTraitRequestPacket.ACTION_RULE,0,"process:"+key(target),0));
    }

    // Only the final approach is held. Do not turn a long fall into a teleport.
    static Vec3 ledge(LivingEntity target) {
        double probe=Math.max(1.0,-target.getDeltaMovement().y+.35);
        var level=target.level();
        double dy=net.minecraft.world.phys.shapes.Shapes.collide(net.minecraft.core.Direction.Axis.Y,
                target.getBoundingBox(),level.getBlockCollisions(target,target.getBoundingBox().expandTowards(0,-probe,0)),-probe);
        if (dy<=-probe || dy>0) return null;
        Vec3 here=target.position().add(0,dy+.12,0);
        return level.noCollision(target,target.getBoundingBox().move(0,dy+.12,0)) ? here : null;
    }
}
