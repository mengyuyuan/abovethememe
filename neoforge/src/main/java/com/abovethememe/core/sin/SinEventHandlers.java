package com.abovethememe.core.sin;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.util.EntityUtils;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class SinEventHandlers {

    @SubscribeEvent public static void witness(net.neoforged.neoforge.event.tick.EntityTickEvent.Post event) {
        Entity e=event.getEntity();
        if (e instanceof LivingEntity living) KindnessHistory.tick(living);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        LivingEntity killer = EntityUtils.unwrapLiving(event.getSource().getEntity());
        if (killer == null || killer == victim || SinScoreTracker.isExemptEntity(killer)) {
            return;
        }
        boolean victimInfected = KindnessCapabilityProvider.get(victim).map(IKindnessCapability::isInfected).orElse(false);
        double sinDelta;
        if (victimInfected) {
            sinDelta = 120.0;
        } else if (victim instanceof Player) {
            sinDelta = 100.0;
        } else if (victim instanceof AbstractVillager) {
            sinDelta = 40.0;
        } else if (victim instanceof Animal || victim instanceof WaterAnimal || victim instanceof TamableAnimal) {
            sinDelta = 15.0;
        } else if (victim instanceof Enemy) {
            sinDelta = 5.0;
        } else {
            sinDelta = 10.0;
        }
        SinScoreTracker.addSin(killer, sinDelta);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingDamage(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || event.getNewDamage() <= 0.0f) {
            return;
        }
        KindnessHistory.damage(victim,event.getSource());
        LivingEntity attacker = EntityUtils.unwrapLiving(event.getSource().getEntity());
        if (attacker == null || attacker == victim || SinScoreTracker.isExemptEntity(attacker)) {
            return;
        }
        double sinDelta = Math.min(30.0, event.getNewDamage() * 0.2);
        SinScoreTracker.addSin(attacker, sinDelta);

        boolean victimFriendlyOrKind = victim instanceof Player
                || victim instanceof AbstractVillager
                || victim instanceof Animal
                || victim instanceof TamableAnimal
                || KindnessCapabilityProvider.get(victim).map(IKindnessCapability::isInfected).orElse(false);
        if (victimFriendlyOrKind) {
            SinScoreTracker.markHostileAction(attacker, victim.level().getGameTime());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onEffectAdded(MobEffectEvent.Added event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        if (event.getEffectInstance().getEffect().value().getCategory() != MobEffectCategory.HARMFUL) {
            return;
        }
        LivingEntity source = EntityUtils.unwrapLiving(event.getEffectSource());
        if (source != null && source != victim && !SinScoreTracker.isExemptEntity(source)) {
            SinScoreTracker.addSin(source, 10.0);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (event.getLevel().isClientSide) {
            return;
        }
        Entity sourceEntity = EntityUtils.unwrapPart(event.getExplosion().getIndirectSourceEntity());
        if (sourceEntity instanceof LivingEntity living && !SinScoreTracker.isExemptEntity(living)) {
            int blocks = event.getAffectedBlocks().size();
            if (blocks > 0) {
                SinScoreTracker.addSin(living, Math.min(50.0, blocks));
            }
        }
    }
}
