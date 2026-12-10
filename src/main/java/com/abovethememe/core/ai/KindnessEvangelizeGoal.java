package com.abovethememe.core.ai;

import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.kindness.KindnessDamageGuard;
import com.abovethememe.core.kindness.KindnessStageHandler;
import com.abovethememe.core.sin.SinScoreTracker;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

public class KindnessEvangelizeGoal extends Goal {
    private final Mob mob;
    @Nullable
    private LivingEntity targetEvil;
    private int touchCooldown;
    private int scanCooldown;

    public KindnessEvangelizeGoal(Mob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (mob.level() instanceof ServerLevel sl && com.abovethememe.core.kindness.KindnessManager.isWorldContained(sl)) {
            return false;
        }
        return KindnessCapabilityProvider.get(mob).map(IKindnessCapability::isInfected).orElse(false);
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void tick() {
        if (!(mob.level() instanceof ServerLevel level)
                || com.abovethememe.core.kindness.KindnessManager.isWorldContained(level)) {
            return;
        }
        if (touchCooldown > 0) {
            touchCooldown--;
        }

        // Stagger target scanning strictly to every 15 ticks even when targetEvil is null
        if (scanCooldown > 0) {
            scanCooldown--;
        }
        if (targetEvil != null && !isValidEvilTarget(level, targetEvil)) {
            targetEvil = null;
        }
        if (scanCooldown <= 0) {
            targetEvil = findNearestEvilTarget(level);
            scanCooldown = 15;
        }

        if (targetEvil != null) {
            mob.getLookControl().setLookAt(targetEvil, 35.0f, 35.0f);
            mob.setTarget(targetEvil);
            double distSq = mob.distanceToSqr(targetEvil);
            double speedMod = KindnessCapabilityProvider.get(mob).map(c -> c.getStage() >= 2 ? 1.35 : 1.15).orElse(1.15);
            mob.getNavigation().moveTo(targetEvil, speedMod);

            double reach = Math.max(2.2, (mob.getBbWidth() + targetEvil.getBbWidth()) * 0.75 + 1.0);
            if (distSq <= reach * reach && touchCooldown <= 0) {
                mob.swing(InteractionHand.MAIN_HAND);
                KindnessDamageGuard.applyKindnessTouch(targetEvil, mob);
                touchCooldown = 15;
                targetEvil = null;
            }
            return;
        }

        // Otherwise, if Stage 2+, gently orbit or shield nearest player
        Player nearest = level.getNearestPlayer(mob, 24.0);
        if (nearest != null && !nearest.isSpectator()) {
            mob.setTarget(null);
            double distSq = mob.distanceToSqr(nearest);
            if (distSq > 25.0) {
                mob.getNavigation().moveTo(nearest, 1.05);
            } else if (distSq < 9.0) {
                mob.getNavigation().stop();
                mob.getLookControl().setLookAt(nearest, 20.0f, 20.0f);
            }
        }
    }

    @Nullable
    private LivingEntity findNearestEvilTarget(ServerLevel level) {
        double range = ServerConfig.EVANGELIZE_MAX_RANGE.get();
        int areaSoftCap = ServerConfig.MAX_ACTIVE_EVANGELISTS_PER_AREA.get();
        if (areaSoftCap <= 0) {
            return null;
        }
        List<Mob> nearbyKindMobs = level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(range),
                m -> m.isAlive() && KindnessCapabilityProvider.get(m).map(IKindnessCapability::isInfected).orElse(false));
        if (nearbyKindMobs.size() > areaSoftCap && nearbyKindMobs.indexOf(mob) >= areaSoftCap) {
            return null;
        }

        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(range),
                e -> e != mob && isValidEvilTarget(level, e));
        return candidates.stream()
                .min(Comparator.comparingDouble(mob::distanceToSqr))
                .orElse(null);
    }

    public static boolean isValidEvilTarget(ServerLevel level, LivingEntity candidate) {
        if (candidate == null || !candidate.isAlive() || candidate.isRemoved() || SinScoreTracker.isExemptEntity(candidate)) {
            return false;
        }
        IKindnessCapability candCap = KindnessCapabilityProvider.get(candidate).orElse(null);
        if (candCap != null && (candCap.isInfected() || candCap.isSwordHost())) {
            return false;
        }
        if (candidate instanceof Player) {
            return SinScoreTracker.meetsPlayerInfectionThreshold(candidate);
        }
        // Condition 1: Targeting player or friendly/infected entity
        if (candidate instanceof Mob candMob && candMob.getTarget() != null && KindnessStageHandler.isFriendlyOrKind(candMob.getTarget())) {
            return true;
        }
        // Condition 2: Attacked player/friendly within last 10 seconds (200 ticks)
        if (candCap != null && candCap.getLastHostileActionTick() > 0
                && (level.getGameTime() - candCap.getLastHostileActionTick()) <= 200) {
            return true;
        }
        // Condition 3: Hostile monster within 16 blocks of a player or friendly entity
        boolean isHostile = candidate instanceof Enemy || candidate.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER;
        if (isHostile) {
            Player nearPlayer = level.getNearestPlayer(candidate, 16.0);
            if (nearPlayer != null && !nearPlayer.isSpectator()) {
                return true;
            }
            List<LivingEntity> nearbyFriendly = level.getEntitiesOfClass(LivingEntity.class, candidate.getBoundingBox().inflate(16.0),
                    e -> e != candidate && KindnessStageHandler.isFriendlyOrKind(e));
            return !nearbyFriendly.isEmpty();
        }
        return false;
    }
}
