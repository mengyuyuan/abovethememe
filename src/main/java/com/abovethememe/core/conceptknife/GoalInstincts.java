package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.Locale;

/** Transfer the intent of common AI tasks when no native cast exists. Never execute a class named by a paper. */
final class GoalInstincts {
    static final String KIND = "goal_instinct";

    private GoalInstincts() {}

    static String capture(Mob mob, String className, String simple) {
        String name = simple.toLowerCase(Locale.ROOT);
        if (name.contains("diveforitem")) return spec("pickup", "潜游拾物", className, simple);
        if (name.endsWith("aijump") || name.endsWith("jumpgoal") || name.contains("keeponjumping")
                || name.endsWith("leapgoal") || name.endsWith("pouncegoal"))
            return spec("leap", "纵跃", className, simple);
        if (name.endsWith("divegoal") || name.endsWith("aidive"))
            return spec("dive", "俯冲", className, simple);
        // Avoid mapping energy storage, reload and bow charging callbacks to a physical rush.
        if (name.endsWith("aitackle") || name.endsWith("tacklegoal") || name.endsWith("chargeattack")
                || name.endsWith("aichargelooker") || name.endsWith("aichargefurthest")
                || name.endsWith("chargegoal") && !name.contains("recharge") && !name.contains("energy")
                && !name.contains("bow") && !name.contains("weapon") && !name.contains("spell"))
            return spec("rush", "冲锋", className, simple);
        if (name.contains("avoid") || name.contains("runaway") || name.contains("flee")
                || name.contains("runfrom") || name.contains("runwhenafraid"))
            return spec("evade", "避敌后撤", className, simple);
        if (name.contains("follow") && !name.contains("attack"))
            return spec("follow", "跟随冲刺", className, simple);
        if (name.contains("targetitem") || name.contains("finditem") || name.contains("pickupitem"))
            return spec("pickup", "靠近掉落物", className, simple);
        if (name.contains("findwater")) return spec("water", "寻水", className, simple);
        if (name.contains("leavewater")) return spec("land", "上岸", className, simple);
        if (name.contains("feedingtrough")) return spec("trough", "寻找食槽", className, simple);
        if (name.contains("pollinat")) return spec("flower", "寻花", className, simple);
        if (name.contains("findnest") || name.contains("enterhive"))
            return spec("hive", "归巢", className, simple);
        for (var selector : ModEntityDeepInspector.collectAllGoalSelectors(mob)) {
            for (var wrapped : selector.getAvailableGoals()) {
                var goal = wrapped.getGoal();
                if (!goal.getClass().getName().equals(className)) continue;
                if (goal instanceof AvoidEntityGoal<?>) return spec("evade", "避敌后撤", className, simple);
                if (goal instanceof MeleeAttackGoal || goal instanceof TargetGoal)
                    return spec("hunt", "追击", className, simple);
            }
        }
        if (name.contains("fight") || name.contains("hunt") || name.contains("melee")
                || name.contains("aggressive") || name.endsWith("targetgoal")
                || name.endsWith("attackgoal") || name.endsWith("targetattacker"))
            return spec("hunt", "追击", className, simple);
        return "";
    }

    private static String spec(String action, String label, String source, String simple) {
        return KIND + "|" + action + ";" + Integer.toHexString(source.hashCode()) + "|"
                + label + " · " + simple.substring(0, Math.min(96, simple.length()));
    }

    static boolean cast(ServerLevel level, LivingEntity caster, LivingEntity target, String param, Vec3 look) {
        String action = param.split(";", 2)[0];
        Vec3 delta;
        switch (action) {
            case "leap", "dive", "rush" -> {
                Vec3 aim = target != null && target != caster && target.level() == level && target.isAlive()
                        && caster.hasLineOfSight(target) ? target.position().subtract(caster.position()) : look;
                Vec3 flat = new Vec3(aim.x,0,aim.z).normalize();
                boolean dive = action.equals("dive"), leap = action.equals("leap");
                double speed = dive ? .82 : leap ? .72 : 1.45;
                double up = dive ? Math.min(-.45, aim.normalize().y * 1.4) : leap ? .78 : .18;
                if (dive && caster.onGround() && !caster.isInWater()) return false;
                if (flat.lengthSqr() == 0 && !leap && !dive) return false;
                caster.setDeltaMovement(flat.x * speed, up, flat.z * speed);
                caster.hurtMarked = true;
                return true;
            }
            case "hunt", "evade", "follow" -> {
                if (target == null || target == caster || target.level() != level || !target.isAlive()
                        || target.isSpectator() || !caster.hasLineOfSight(target)) return false;
                delta = target.position().subtract(caster.position());
                if ("hunt".equals(action)) {
                    if (!NativeGoalInheritance.valid(level, caster, target)) return false;
                    if (caster instanceof Mob mob) mob.setTarget(target);
                    if (delta.lengthSqr() < 6.25) return target.hurt(level.damageSources().mobAttack(caster), 4.0f);
                }
                if ("evade".equals(action)) delta = delta.scale(-1.0);
            }
            case "pickup" -> {
                var item = level.getEntitiesOfClass(ItemEntity.class, caster.getBoundingBox().inflate(12.0),
                        e -> e.isAlive() && !e.getItem().isEmpty() && caster.hasLineOfSight(e)).stream()
                        .min(Comparator.comparingDouble(e -> caster.distanceToSqr(e))).orElse(null);
                if (item == null) return false;
                delta = item.position().subtract(caster.position());
            }
            case "water", "land", "trough", "flower", "hive" -> {
                BlockPos pos = null;
                for (BlockPos p : BlockPos.withinManhattan(caster.blockPosition(), 8, 3, 8)) {
                    if (!level.hasChunkAt(p)) continue;
                    var state = level.getBlockState(p);
                    boolean match = switch (action) {
                        case "water" -> state.getFluidState().is(FluidTags.WATER);
                        case "land" -> state.isAir() && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP);
                        case "trough" -> BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("trough");
                        case "flower" -> state.is(BlockTags.FLOWERS);
                        case "hive" -> state.is(BlockTags.BEEHIVES);
                        default -> false;
                    };
                    if (match) {
                        pos = p;
                        break;
                    }
                }
                if (pos == null) return false;
                delta = Vec3.atCenterOf(pos).subtract(caster.position());
            }
            default -> { return false; }
        }
        if (delta.lengthSqr() < 0.01) return false;
        Vec3 motion = delta.normalize().scale(Math.min(1.1, delta.length() * 0.45));
        caster.setDeltaMovement(motion.x, Math.max(caster.onGround() ? 0.28 : -0.45, motion.y), motion.z);
        caster.hurtMarked = true;
        return true;
    }
}
