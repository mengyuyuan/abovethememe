package com.abovethememe.core.kindness;

import com.abovethememe.port.*;

import com.abovethememe.core.anomaly.AnomalyDepth;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.item.KindnessSwordItem;
import com.abovethememe.util.EntityUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.List;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class KindnessDamageGuard {
    public static final String KINDNESS_PROJECTILE_TAG = "abovethememe:kindness_projectile";
    private static final String TAG_LAST_MALICE_SLICE_TICK = "abovethememe:last_malice_slice_tick";

    public static boolean isKindnessAttacker(Entity sourceEntity, Entity directEntity) {
        if (directEntity instanceof Projectile proj && proj.getPersistentData().getBoolean(KINDNESS_PROJECTILE_TAG)) {
            return true;
        }
        LivingEntity attacker = EntityUtils.unwrapLiving(sourceEntity);
        if (attacker == null) {
            attacker = EntityUtils.unwrapLiving(directEntity);
        }
        if (attacker == null) {
            return false;
        }
        if (attacker.getMainHandItem().getItem() instanceof KindnessSwordItem) {
            return true;
        }
        if (com.abovethememe.core.conceptknife.NativeMobMechanicEngine.hasBioPassiveOrGrafted(
                attacker, com.abovethememe.core.conceptknife.NativeMobMechanicEngine.BIO_KINDNESS_MEME)) {
            return true;
        }
        return KindnessCapabilityProvider.get(attacker)
                .map(cap -> cap.isInfected() || cap.isSwordHost())
                .orElse(false);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || AnomalyDepth.deferTransformedAttack(event, AnomalyDepth.KINDNESS)) {
            return;
        }
        LivingEntity victim = EntityUtils.unwrapLiving(event.getTarget());
        if (victim == null) {
            return;
        }

        boolean holdingSword = player.getMainHandItem().getItem() instanceof KindnessSwordItem;
        boolean boundBySword = KindnessManager.isBoundBySword(player);
        boolean infected = KindnessCapabilityProvider.get(player).map(IKindnessCapability::isInfected).orElse(false);
        boolean memeBorrowed = com.abovethememe.core.conceptknife.NativeMobMechanicEngine.hasBioPassiveOrGrafted(
                player, com.abovethememe.core.conceptknife.NativeMobMechanicEngine.BIO_KINDNESS_MEME);

        if (holdingSword || boundBySword || infected || memeBorrowed) {
            if (!holdingSword && boundBySword) {
                KindnessManager.forceSwapSwordToMainHand(player);
            }
            event.setCanceled(true);
            applyKindnessTouch(victim, player);
            sliceMaliceInFront(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        if (handleKindnessDamageBlock(event.getEntity(), event.getSource().getEntity(), event.getSource().getDirectEntity(), event.getSource())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHurt(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        if (handleKindnessDamageBlock(event.getEntity(), event.getSource().getEntity(), event.getSource().getDirectEntity(), event.getSource())) {
            event.setAmount(0.0f);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDamageLowest(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        if (handleKindnessDamageBlock(event.getEntity(), event.getSource().getEntity(), event.getSource().getDirectEntity(), event.getSource())) {
            event.setNewDamage(0.0f);
            Port.cancelDamage(event, true);
        }
    }

    private static boolean handleKindnessDamageBlock(LivingEntity rawVictim, Entity sourceEntity, Entity directEntity, net.minecraft.world.damagesource.DamageSource source) {
        LivingEntity victim = EntityUtils.unwrapLiving(rawVictim);
        if (victim == null) {
            return false;
        }
        if (source.typeHolder().unwrapKey().map(k -> k.equals(com.abovethememe.registry.ModDamageTypes.OVER_KINDNESS)).orElse(false)) {
            return false;
        }
        if (!isKindnessAttacker(sourceEntity, directEntity)) {
            return false;
        }
        KindnessCapabilityProvider.get(victim).ifPresent(cap -> cap.setProtectHurtUntilTick(victim.level().getGameTime() + 2));
        LivingEntity attacker = EntityUtils.unwrapLiving(sourceEntity);
        applyKindnessTouch(victim, attacker);
        return true;
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) {
            return;
        }
        if (event.getEntity() instanceof Projectile proj) {
            LivingEntity owner = EntityUtils.unwrapLiving(proj.getOwner());
            if (owner != null && KindnessCapabilityProvider.get(owner).map(cap -> cap.isInfected() || cap.isSwordHost()).orElse(false)) {
                proj.getPersistentData().putBoolean(KINDNESS_PROJECTILE_TAG, true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (event.getProjectile().level().isClientSide) {
            return;
        }
        Projectile proj = event.getProjectile();
        if (proj.getPersistentData().getBoolean(KINDNESS_PROJECTILE_TAG)
                && event.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult hitResult) {
            LivingEntity victim = EntityUtils.unwrapLiving(hitResult.getEntity());
            if (victim != null) {
                LivingEntity owner = EntityUtils.unwrapLiving(proj.getOwner());
                KindnessCapabilityProvider.get(victim).ifPresent(cap -> cap.setProtectHurtUntilTick(victim.level().getGameTime() + 2));
                applyKindnessTouch(victim, owner);
                proj.discard();
                event.setCanceled(true);
        event.getProjectile().discard();
            }
        }
    }

    public static void applyKindnessTouch(LivingEntity rawTarget, LivingEntity attacker) {
        LivingEntity target = EntityUtils.unwrapLiving(rawTarget);
        if (target == null || target.level().isClientSide || !target.isAlive()) {
            return;
        }
        ServerLevel level = (ServerLevel) target.level();
        if (KindnessManager.isWorldContained(level)) {
            return;
        }
        KindnessCapabilityProvider.get(target).ifPresent(cap -> {
            cap.setProtectHurtUntilTick(level.getGameTime() + 2);
            boolean newlyInfected = !cap.isInfected();
            if (newlyInfected) {
                boolean directSwordHit = attacker != null && attacker.getMainHandItem().getItem() instanceof KindnessSwordItem;
                KindnessManager.infectEntity(target, attacker, directSwordHit);
            } else {
                int prevStage = cap.getStage();
                boolean wasLocked = cap.isFullyTransformed() || cap.getKindnessProgress() >= 100.0f;
                double spreadRate = Math.max(0.0, com.abovethememe.core.authorbrush.AuthorWorldLawManager.getInfectionSpreadRate());
                cap.setKindnessProgress(cap.getKindnessProgress() + (float) (8.0 * spreadRate));
                KindnessCapabilityProvider.syncToPersistentData(target, cap);
                KindnessManager.syncEntity(target);
                if (cap.getStage() != prevStage || (!wasLocked && cap.isFullyTransformed())) {
                    com.abovethememe.core.authorbrush.RealityLogLedger.recordAnomalyEvent(
                            level, target, "OOB-Kindness", cap.getStage(), cap.getKindnessProgress());
                }
            }
        });

        // Gently heal instead of hurting + petal/chime contrast feedback
        if (target.getHealth() < target.getMaxHealth()) {
            target.setHealth(Math.min(target.getMaxHealth(), target.getHealth() + 2.0f));
        }
        level.sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + target.getBbHeight() + 0.2, target.getZ(), 5, 0.35, 0.25, 0.35, 0.03);
        level.sendParticles(ParticleTypes.CHERRY_LEAVES, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 10, 0.5, 0.5, 0.5, 0.05);
        level.playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9f, 1.35f);
    }

    public static void sliceMaliceInFront(LivingEntity wielder) {
        if (!(wielder.level() instanceof ServerLevel level)) {
            return;
        }
        long now = level.getGameTime();
        long lastSlice = wielder.getPersistentData().getLong(TAG_LAST_MALICE_SLICE_TICK);
        if (now - lastSlice < 10L) {
            return;
        }
        wielder.getPersistentData().putLong(TAG_LAST_MALICE_SLICE_TICK, now);
        Vec3 eye = wielder.getEyePosition();
        Vec3 look = wielder.getLookAngle().normalize();
        double range = 3.5;
        double minCos = Math.cos(Math.toRadians(55.0)); // 110 degree cone

        AABB box = wielder.getBoundingBox().expandTowards(look.scale(range)).inflate(1.5);
        List<Entity> candidates = level.getEntities(wielder, box, e ->
                e instanceof Projectile || e instanceof PrimedTnt
                        || e instanceof Boat || e instanceof AbstractMinecart || e instanceof EndCrystal);

        boolean slicedAny = false;
        for (Entity e : candidates) {
            if (e.isRemoved()) {
                continue;
            }
            Vec3 toEntity = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(eye);
            double dist = toEntity.length();
            if (dist > range + 0.8 || dist < 0.001) {
                continue;
            }
            if (look.dot(toEntity.normalize()) < minCos) {
                continue;
            }
            if (e instanceof Projectile proj) {
                if (proj.getPersistentData().getBoolean(KINDNESS_PROJECTILE_TAG)) {
                    continue;
                }
                if (proj.getOwner() == wielder) {
                    continue;
                }
                level.sendParticles(ParticleTypes.CHERRY_LEAVES, proj.getX(), proj.getY(), proj.getZ(), 8, 0.2, 0.2, 0.2, 0.06);
                level.sendParticles(ParticleTypes.END_ROD, proj.getX(), proj.getY(), proj.getZ(), 4, 0.15, 0.15, 0.15, 0.03);
                proj.discard();
                slicedAny = true;
            } else if (e instanceof PrimedTnt tnt) {
                level.sendParticles(ParticleTypes.END_ROD, tnt.getX(), tnt.getY() + 0.5, tnt.getZ(), 10, 0.3, 0.3, 0.3, 0.04);
                tnt.discard();
                level.addFreshEntity(new ItemEntity(level, tnt.getX(), tnt.getY(), tnt.getZ(), new ItemStack(Items.TNT)));
                slicedAny = true;
            } else if (e instanceof Boat boat) {
                level.sendParticles(ParticleTypes.CHERRY_LEAVES, boat.getX(), boat.getY() + 0.3, boat.getZ(), 8, 0.3, 0.2, 0.3, 0.04);
                level.sendParticles(ParticleTypes.END_ROD, boat.getX(), boat.getY() + 0.3, boat.getZ(), 6, 0.2, 0.2, 0.2, 0.03);
                boat.spawnAtLocation(new ItemStack(boat.getDropItem()));
                boat.discard();
                slicedAny = true;
            } else if (e instanceof AbstractMinecart cart) {
                level.sendParticles(ParticleTypes.END_ROD, cart.getX(), cart.getY() + 0.4, cart.getZ(), 8, 0.25, 0.25, 0.25, 0.04);
                cart.hurt(level.damageSources().generic(), Float.MAX_VALUE);
                slicedAny = true;
            } else if (e instanceof EndCrystal crystal) {
                level.sendParticles(ParticleTypes.CHERRY_LEAVES, crystal.getX(), crystal.getY() + 0.6, crystal.getZ(), 12, 0.35, 0.35, 0.35, 0.05);
                level.sendParticles(ParticleTypes.END_ROD, crystal.getX(), crystal.getY() + 0.6, crystal.getZ(), 10, 0.25, 0.25, 0.25, 0.04);
                crystal.discard();
                slicedAny = true;
            }
        }

        // Instant sever cobwebs, vines, glow lichen, tripwires, bamboo, thorns & dripstone in front
        for (double step = 1.0; step <= 3.0; step += 0.75) {
            Vec3 p = eye.add(look.scale(step));
            BlockPos center = BlockPos.containing(p);
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
                BlockState state = level.getBlockState(pos);
                if (state.is(Blocks.COBWEB) || state.is(Blocks.VINE) || state.is(Blocks.GLOW_LICHEN) || state.is(Blocks.TRIPWIRE)
                        || state.is(Blocks.BAMBOO) || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.CACTUS)
                        || state.is(Blocks.WITHER_ROSE) || state.is(Blocks.POINTED_DRIPSTONE)) {
                    level.destroyBlock(pos, true, wielder);
                    slicedAny = true;
                }
            }
        }

        Vec3 arc = eye.add(look.scale(1.6));
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, arc.x, arc.y, arc.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.playSound(null, wielder.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8f, 1.4f);
        if (slicedAny) {
            level.playSound(null, wielder.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.75f, 1.75f);
        }
    }
}
