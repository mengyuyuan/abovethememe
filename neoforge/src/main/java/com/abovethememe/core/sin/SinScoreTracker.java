package com.abovethememe.core.sin;

import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.lang.reflect.Field;
import java.util.concurrent.ConcurrentHashMap;

public final class SinScoreTracker {
    private static final ConcurrentHashMap<Class<?>, Boolean> BOSS_EVENT_FIELD_CACHE = new ConcurrentHashMap<>();

    private SinScoreTracker() {
    }

    public static boolean isExemptEntity(Entity entity) {
        if (entity == null || !entity.isAlive() || entity.isRemoved()) {
            return true;
        }
        if (entity instanceof ArmorStand) {
            return true;
        }
        if (entity instanceof FakePlayer && (!ServerConfig.SPEC.isLoaded() || ServerConfig.EXEMPT_FAKE_PLAYERS.get())) {
            return true;
        }
        if (entity instanceof Player player && player.isSpectator()) {
            return true;
        }
        if (!entity.isPickable() && entity.isInvulnerable()) {
            if (!(entity instanceof Mob mob && mob.getTarget() != null)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isBossEntity(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        if (entity.getType().is(Tags.EntityTypes.BOSSES)) {
            return true;
        }
        if (!(entity instanceof Player) && hasServerBossEventField(entity.getClass())) {
            return true;
        }
        return !entity.canChangeDimensions(entity.level(), entity.level()) && !(entity instanceof Player);
    }

    private static boolean hasServerBossEventField(Class<?> root) {
        return BOSS_EVENT_FIELD_CACHE.computeIfAbsent(root, cls -> {
            for (Class<?> c = cls; c != null && c != Object.class && !c.getName().startsWith("net.minecraft."); c = c.getSuperclass()) {
                try {
                    for (Field f : c.getDeclaredFields()) {
                        if (ServerBossEvent.class.isAssignableFrom(f.getType())) {
                            return true;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            return false;
        });
    }

    public static double computeInnateSin(boolean isHostile, double maxHealth, double attackDamage, boolean isBoss, int extraModifierCount) {
        if (!isHostile) {
            return 0.0;
        }
        double score = 30.0;
        score += Math.min(maxHealth * 0.25, 200.0) + Math.log10(Math.max(1.0, maxHealth)) * 40.0;
        score += Math.min(150.0, Math.max(0.0, attackDamage) * 3.0);
        if (isBoss) {
            score += 250.0;
        }
        score += Math.min(120.0, Math.max(0, extraModifierCount) * 15.0);
        return score;
    }

    public static double calculateSinScore(double accumulatedSin, double innateSin, double redemption) {
        return Math.max(0.0, accumulatedSin + innateSin - redemption);
    }

    public static double getInnateSin(LivingEntity entity) {
        boolean hostile = entity instanceof Enemy || entity.getType().getCategory() == MobCategory.MONSTER;
        if (!hostile) {
            return 0.0;
        }
        double maxHealth = entity.getMaxHealth();
        double attackDamage = 0.0;
        if (entity.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)) {
            attackDamage = entity.getAttributeValue(Attributes.ATTACK_DAMAGE);
        }
        boolean isBoss = isBossEntity(entity);
        int extraModifiers = 0;
        for (AttributeInstance instance : entity.getAttributes().getSyncableAttributes()) {
            extraModifiers += instance.getModifiers().size();
        }
        return computeInnateSin(true, maxHealth, attackDamage, isBoss, extraModifiers);
    }

    public static double getSinScore(LivingEntity entity) {
        if (isExemptEntity(entity)) {
            return 0.0;
        }
        double innate = getInnateSin(entity);
        IKindnessCapability cap = KindnessCapabilityProvider.get(entity).orElse(null);
        if (cap == null) {
            return innate;
        }
        if (cap.isInfected() && !cap.isSwordHost()) {
            return 0.0;
        }
        return calculateSinScore(cap.getSinScoreBonus(), innate, cap.getRedemptionScore());
    }

    public static boolean meetsPlayerInfectionThreshold(LivingEntity entity) {
        if (!(entity instanceof Player)) {
            return true;
        }
        if (isExemptEntity(entity)) {
            return false;
        }
        double threshold = ServerConfig.SPEC.isLoaded() ? ServerConfig.PLAYER_INFECTION_SIN_THRESHOLD.get() : 100.0;
        return getSinScore(entity) >= threshold;
    }

    public static void addSin(LivingEntity entity, double amount) {
        if (isExemptEntity(entity) || amount <= 0.0) {
            return;
        }
        KindnessCapabilityProvider.get(entity).ifPresent(cap -> {
            cap.addSinScoreBonus(amount);
            KindnessCapabilityProvider.syncToPersistentData(entity, cap);
        });
        if (entity instanceof net.minecraft.server.level.ServerPlayer) {
            com.abovethememe.core.kindness.KindnessManager.syncEntity(entity);
        }
    }

    public static void addRedemption(LivingEntity entity, double amount) {
        if (entity == null || amount <= 0.0) {
            return;
        }
        KindnessCapabilityProvider.get(entity).ifPresent(cap -> {
            cap.addRedemptionScore(amount);
            KindnessCapabilityProvider.syncToPersistentData(entity, cap);
        });
        if (entity instanceof net.minecraft.server.level.ServerPlayer) {
            com.abovethememe.core.kindness.KindnessManager.syncEntity(entity);
        }
    }

    public static void markHostileAction(LivingEntity attacker, long gameTime) {
        KindnessCapabilityProvider.get(attacker).ifPresent(cap -> cap.setLastHostileActionTick(gameTime));
    }
}
