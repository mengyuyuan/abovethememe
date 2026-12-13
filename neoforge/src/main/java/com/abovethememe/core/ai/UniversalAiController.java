package com.abovethememe.core.ai;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.core.kindness.KindnessManager;
import com.abovethememe.core.kindness.KindnessStageHandler;
import com.abovethememe.entity.KindnessSwordEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.ArrayList;
import java.util.UUID;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class UniversalAiController {

    private static final String TAG_PENDING_GOALS = "abovethememe:pending_kindness_goals";

    public static void ensureGoalsInjected(Mob mob) {
        if (mob != null && !mob.level().isClientSide) {
            mob.getPersistentData().putBoolean(TAG_PENDING_GOALS, true);
        }
    }

    private static void injectGoalsSafe(Mob mob) {
        boolean hasSeek = false;
        boolean hasEvangelize = false;
        for (WrappedGoal wg : new ArrayList<>(mob.goalSelector.getAvailableGoals())) {
            if (wg.getGoal() instanceof KindnessSeekSwordGoal) {
                hasSeek = true;
            } else if (wg.getGoal() instanceof KindnessEvangelizeGoal) {
                hasEvangelize = true;
            }
        }
        if (!hasSeek) {
            mob.goalSelector.addGoal(-100, new KindnessSeekSwordGoal(mob));
        }
        if (!hasEvangelize) {
            mob.goalSelector.addGoal(-100, new KindnessEvangelizeGoal(mob));
        }
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof Mob mob) {
            KindnessCapabilityProvider.get(mob).ifPresent(cap -> {
                if (cap.isInfected() || cap.getAttractedToSwordUuid() != null) {
                    ensureGoalsInjected(mob);
                }
            });
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        LivingEntity entity = event.getEntity();
        IKindnessCapability cap = KindnessCapabilityProvider.get(entity).orElse(null);
        if (cap == null) {
            return;
        }
        if (cap.getAttractedToSwordUuid() != null) {
            event.setNewAboutToBeSetTarget(null);
            event.setCanceled(true);
            return;
        }
        if (cap.isInfected()) {
            LivingEntity newTarget = event.getNewAboutToBeSetTarget();
            if (newTarget != null && KindnessStageHandler.isFriendlyOrKind(newTarget)) {
                event.setNewAboutToBeSetTarget(null);
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity entity = Port.living(event);
        if (entity.level().isClientSide || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        if (entity instanceof Mob mob && mob.getPersistentData().getBoolean(TAG_PENDING_GOALS)) {
            mob.getPersistentData().remove(TAG_PENDING_GOALS);
            injectGoalsSafe(mob);
        }
        IKindnessCapability cap = KindnessCapabilityProvider.get(entity).orElse(null);
        if (cap == null) {
            return;
        }
        if (com.abovethememe.core.kindness.KindnessManager.isWorldContained(level)) {
            if (cap.getAttractedToSwordUuid() != null) {
                cap.setAttractedToSwordUuid(null);
                KindnessCapabilityProvider.syncToPersistentData(entity, cap);
                KindnessManager.syncEntity(entity);
            }
            if (!cap.isFullyTransformed()) {
                return;
            }
        }

        // Layer 3 gentle pull for attracted entities (works even on hardcoded tick() bosses)
        UUID swordId = cap.getAttractedToSwordUuid();
        if (swordId != null) {
            Entity swordEnt = level.getEntity(swordId);
            if (swordEnt instanceof KindnessSwordEntity sword && sword.isAlive()) {
                if (entity instanceof Mob mob) {
                    injectGoalsSafe(mob);
                    mob.setTarget(null);
                    clearHostileBrain(mob);
                }
                pullEntityToward(entity, sword.position(), 0.08);
            } else {
                cap.setAttractedToSwordUuid(null);
                KindnessCapabilityProvider.syncToPersistentData(entity, cap);
                KindnessManager.syncEntity(entity);
            }
        }

        if (!cap.isInfected()) {
            return;
        }

        if (entity instanceof Mob mob) {
            if ((mob.tickCount + mob.getId()) % 20 == 0) {
                injectGoalsSafe(mob);
            }
            if ((mob.tickCount + mob.getId()) % 10 == 0) {
                clearHostileBrain(mob);
                if (mob.getTarget() != null && KindnessStageHandler.isFriendlyOrKind(mob.getTarget())) {
                    mob.setTarget(null);
                }
            }
            // Hardcoded tick() boss gentle assist toward its evangelize target
            if (mob.getTarget() != null && !KindnessStageHandler.isFriendlyOrKind(mob.getTarget()) && mob.getNavigation().isDone()) {
                pullEntityToward(mob, mob.getTarget().position(), 0.045);
            }
        }
    }

    private static void clearHostileBrain(Mob mob) {
        try {
            Brain<?> brain = mob.getBrain();
            brain.getMemory(MemoryModuleType.ATTACK_TARGET).ifPresent(target -> {
                if (KindnessStageHandler.isFriendlyOrKind(target)) {
                    brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
                }
            });
            brain.eraseMemory(MemoryModuleType.ANGRY_AT);
            brain.eraseMemory(MemoryModuleType.NEAREST_VISIBLE_ATTACKABLE_PLAYER);
        } catch (Exception ignored) {
            // Some modded mobs return empty or custom brains
        }
    }

    public static void pullEntityToward(LivingEntity entity, Vec3 targetPos, double strength) {
        Vec3 diff = targetPos.subtract(entity.position());
        double horizDist = Math.hypot(diff.x, diff.z);
        if (horizDist > 0.25) {
            float yaw = (float) (Math.atan2(diff.z, diff.x) * (180.0 / Math.PI)) - 90.0f;
            entity.setYRot(yaw);
            entity.yBodyRot = yaw;
            entity.yHeadRot = yaw;
            Vec3 dir = new Vec3(diff.x, 0.0, diff.z).normalize().scale(strength);
            entity.addDeltaMovement(dir);
            entity.hurtMarked = true;
        }
    }
}
