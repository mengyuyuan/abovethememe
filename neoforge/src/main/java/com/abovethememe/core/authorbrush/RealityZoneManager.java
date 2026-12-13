package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.world.AuthorRealityWorldData;
import com.abovethememe.world.AuthorRealityWorldData.RealityZoneData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Enforces persisted 24-block radius Reality Zones (low/high gravity, no fire, no mob spawn, no explosion, peaceful, haste/slow).
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class RealityZoneManager {

    private static final UUID ZONE_GRAVITY_UUID = UUID.fromString("e91c4042-77b5-4c8d-9311-005005005002");

    private RealityZoneManager() {
    }

    public static RealityZoneData createZone(ServerLevel level, @Nullable ServerPlayer owner, String ruleType, String label) {
        MinecraftServer server = level.getServer();
        if (owner != null && !RealityLogRewriter.hasPermission(server, owner)) {
            return new RealityZoneData("denied", level.dimension().location().toString(),
                    owner.getX(), owner.getY(), owner.getZ(), 0.0, ruleType, label, owner.getUUID());
        }
        AuthorRealityWorldData data = AuthorRealityWorldData.get(server);
        String dimStr = level.dimension().location().toString();
        int maxPerDim = ServerConfig.AUTHOR_BRUSH_MAX_ZONES_PER_DIM.get();

        List<RealityZoneData> inDim = data.getZones().stream()
                .filter(z -> z.dimensionId().equals(dimStr)).toList();
        if (inDim.size() >= maxPerDim) {
            data.removeZone(inDim.get(0).id());
        }
        Vec3 c = owner != null ? owner.position() : Vec3.ZERO;
        String id = "zone_" + Long.toHexString(System.nanoTime() & 0xFFFFFL);
        RealityZoneData zone = new RealityZoneData(id, dimStr, c.x, c.y, c.z, 24.0, ruleType, label,
                owner != null ? owner.getUUID() : null);
        data.addZone(zone);
        ExternalRealityLogWatcher.markDirty();
        return zone;
    }

    @Nullable
    public static RealityZoneData findZoneAt(ServerLevel level, double x, double y, double z, @Nullable String requiredRule) {
        AuthorRealityWorldData data = AuthorRealityWorldData.get(level.getServer());
        String dimStr = level.dimension().location().toString();
        for (RealityZoneData zone : data.getZones()) {
            if (!zone.dimensionId().equals(dimStr)) continue;
            if (requiredRule != null && !requiredRule.equals(zone.ruleType())) continue;
            double dx = x - zone.x(), dy = y - zone.y(), dz = z - zone.z();
            if (dx * dx + dy * dy + dz * dz <= zone.radius() * zone.radius()) {
                return zone;
            }
        }
        return null;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMobFinalizeSpawn(net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent event) {
        if (event.getLevel().isClientSide() || !(event.getLevel() instanceof ServerLevel sl)) return;
        if (event.getEntity() instanceof Enemy) {
            RealityZoneData zone = findZoneAt(sl, event.getX(), event.getY(), event.getZ(), "NO_MOB_SPAWN");
            if (zone != null) {
                event.setSpawnCancelled(true);
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (event.getLevel().isClientSide || !(event.getLevel() instanceof ServerLevel sl)) return;
        Vec3 pos = event.getExplosion().center();
        if (findZoneAt(sl, pos.x, pos.y, pos.z, "NO_EXPLOSION") != null) {
            event.getAffectedBlocks().clear();
            event.getAffectedEntities().clear();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurt(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !(victim.level() instanceof ServerLevel sl)) return;
        if (event.getSource().is(net.minecraft.tags.DamageTypeTags.IS_FIRE)
                && findZoneAt(sl, victim.getX(), victim.getY(), victim.getZ(), "NO_FIRE") != null) {
            victim.clearFire();
            event.setCanceled(true);
            return;
        }
        Entity atk = event.getSource().getEntity();
        if (atk instanceof LivingEntity && findZoneAt(sl, victim.getX(), victim.getY(), victim.getZ(), "PEACEFUL") != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide || !(event.getEntity().level() instanceof ServerLevel sl)) return;
        LivingEntity mob = event.getEntity();
        if (event.getNewAboutToBeSetTarget() != null && findZoneAt(sl, mob.getX(), mob.getY(), mob.getZ(), "PEACEFUL") != null) {
            event.setNewAboutToBeSetTarget(null);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLivingTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity living = Port.living(event);
        if (living.level().isClientSide || !(living.level() instanceof ServerLevel sl)
                || (living.tickCount + living.getId()) % 10 != 0) {
            return;
        }
        AuthorRealityWorldData data = AuthorRealityWorldData.get(sl.getServer());
        String dimStr = sl.dimension().location().toString();
        double desiredGravDelta = 0.0;
        for (RealityZoneData z : data.getZones()) {
            if (!z.dimensionId().equals(dimStr)) continue;
            if (living.distanceToSqr(z.x(), z.y(), z.z()) > z.radius() * z.radius()) continue;
            switch (z.ruleType()) {
                case "LOW_GRAVITY" -> desiredGravDelta = -0.78;
                case "HIGH_GRAVITY" -> desiredGravDelta = 1.5;
                case "NO_FIRE" -> living.clearFire();
                case "PEACEFUL" -> {
                    if (living instanceof Mob m && m.getTarget() != null) m.setTarget(null);
                }
                case "HASTE" -> living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 1, true, false, false));
                case "SLOW" -> living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, true, false, false));
            }
        }
        AttributeInstance gravAttr = living.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.GRAVITY);
        if (gravAttr != null) {
            AttributeModifier existing = Port.getModifier(gravAttr, ZONE_GRAVITY_UUID);
            if (Math.abs(desiredGravDelta) < 0.01) {
                if (existing != null) Port.removeModifier(gravAttr, ZONE_GRAVITY_UUID);
            } else if (existing == null || Math.abs(existing.amount() - desiredGravDelta) > 0.01) {
                if (existing != null) Port.removeModifier(gravAttr, ZONE_GRAVITY_UUID);
                gravAttr.addTransientModifier(Port.modifier(
                        ZONE_GRAVITY_UUID, "Reality Zone Gravity", desiredGravDelta, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
    }

    @SubscribeEvent
    public static void onLevelTick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (event.getLevel().isClientSide || !(event.getLevel() instanceof ServerLevel sl)
                || sl.getGameTime() % 20L != 0L) {
            return;
        }
        AuthorRealityWorldData data = AuthorRealityWorldData.get(sl.getServer());
        String dimStr = sl.dimension().location().toString();
        for (RealityZoneData z : data.getZones()) {
            if (!z.dimensionId().equals(dimStr)) continue;
            if ("NO_FIRE".equals(z.ruleType())) {
                BlockPos center = BlockPos.containing(z.x(), z.y(), z.z());
                for (int dx = -6; dx <= 6; dx += 2) {
                    for (int dz = -6; dz <= 6; dz += 2) {
                        for (int dy = -2; dy <= 3; dy++) {
                            BlockPos p = center.offset(dx, dy, dz);
                            if (sl.isLoaded(p) && sl.getBlockState(p).getBlock() instanceof BaseFireBlock) {
                                sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                            }
                        }
                    }
                }
            }
            // Perimeter ink-seal particle indicators
            boolean playerNear = false;
            for (ServerPlayer sp : sl.players()) {
                if (sp.distanceToSqr(z.x(), z.y(), z.z()) <= 48.0 * 48.0) {
                    playerNear = true;
                    break;
                }
            }
            if (playerNear) {
                for (int i = 0; i < 8; i++) {
                    double ang = (sl.getGameTime() * 0.03) + (i * Math.PI / 4.0);
                    double px = z.x() + Math.cos(ang) * z.radius();
                    double pz = z.z() + Math.sin(ang) * z.radius();
                    sl.sendParticles(ParticleTypes.SQUID_INK, px, z.y() + 1.0, pz, 1, 0.05, 0.4, 0.05, 0.01);
                }
            }
        }
    }
}
