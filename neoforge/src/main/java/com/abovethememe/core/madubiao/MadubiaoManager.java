package com.abovethememe.core.madubiao;

import com.abovethememe.port.*;

import com.abovethememe.core.anomaly.AnomalyDepth;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.madubiao.IMadubiaoCapability;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.sin.SinScoreTracker;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.item.MadubiaoBadgeItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.PlayEerieHorseSoundPacket;
import com.abovethememe.network.SyncMadubiaoPacket;
import com.abovethememe.registry.ModItems;
import com.abovethememe.util.EntityUtils;
import com.abovethememe.util.LivingEntityJumpAccessor;
import com.abovethememe.world.MadubiaoWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * MEME-003: OOB-Madubiao (马騳骉) autonomous horse-transformation anomaly manager.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class MadubiaoManager {

    private static final UUID HORSE_SPEED_UUID = UUID.nameUUIDFromBytes("abovethememe:madubiao_speed".getBytes(StandardCharsets.UTF_8));
    private static final UUID HORSE_STEP_UUID = UUID.nameUUIDFromBytes("abovethememe:madubiao_step".getBytes(StandardCharsets.UTF_8));
    private static final DustParticleOptions CRIMSON_FLESH_DUST = new DustParticleOptions(new Vector3f(0.68f, 0.14f, 0.12f), 0.9f);
    private static final DustParticleOptions BRONZE_SIGIL_DUST = new DustParticleOptions(new Vector3f(0.75f, 0.50f, 0.22f), 1.0f);
    private static final String TAG_LAST_GRAZE_TICK = "abovethememe:madubiao_last_graze";
    private static boolean suppressWanderOnContain = false;

    private MadubiaoManager() {
    }

    public static void withSuppressWander(Runnable action) {
        suppressWanderOnContain = true;
        try {
            action.run();
        } finally {
            suppressWanderOnContain = false;
        }
    }

    public static void handleBadgeItemDestroyed(ServerLevel level, BlockPos pos) {
        if (level == null || suppressWanderOnContain || isTrulyContained(level)) {
            return;
        }
        MadubiaoWorldData worldData = MadubiaoWorldData.get(level.getServer());
        if (worldData.getState() == MadubiaoWorldData.AnomalyState.HELD_AS_ITEM) {
            ServerLevel ow = level.getServer() != null ? level.getServer().overworld() : null;
            long nextTick = (ow != null ? ow.getGameTime() : level.getGameTime()) + ServerConfig.MADUBIAO_SPROUT_INTERVAL_TICKS.get();
            worldData.setWandering(nextTick);
        }
    }

    public static boolean isTrulyContained(@Nullable ServerLevel level) {
        return level != null && MadubiaoWorldData.get(level.getServer()).getState() == MadubiaoWorldData.AnomalyState.CONTAINED;
    }

    public static boolean isSpreadOrContagionBlocked() {
        return com.abovethememe.core.conceptknife.WorldConceptSavedData.isContagionSevered(
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_MEME_CONTAGION)
                || com.abovethememe.core.authorbrush.AuthorWorldLawManager.isModInfectionSpreadBlocked();
    }

    public static boolean isWorldContained(@Nullable ServerLevel level) {
        return level != null && (isTrulyContained(level) || isSpreadOrContagionBlocked());
    }

    public static boolean isEquineEntity(@Nullable Entity entity) {
        return entity instanceof AbstractHorse || entity instanceof Llama;
    }

    public static boolean isEligibleTarget(@Nullable LivingEntity entity) {
        if (entity == null || !entity.isAlive() || entity.isRemoved() || isEquineEntity(entity)) {
            return false;
        }
        if ((Entity) entity instanceof PartEntity<?> || SinScoreTracker.isExemptEntity(entity)) {
            return false;
        }
        if (entity instanceof Player p) {
            if (p.isSpectator()) {
                return false;
            }
            if (ServerConfig.EXEMPT_FAKE_PLAYERS.get() && p instanceof FakePlayer) {
                return false;
            }
        }
        IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(entity).orElse(null);
        return cap != null && !cap.hasBadge() && !cap.isFullyTransformed();
    }

    private static SyncMadubiaoPacket snapshot(LivingEntity host,IMadubiaoCapability cap) {
        var data=cap.serializeNBT();
        String veil=com.abovethememe.core.anomaly.Loan.VEIL;
        data.putBoolean(veil,host.getPersistentData().getBoolean(veil));
        return new SyncMadubiaoPacket(host.getId(),data);
    }

    public static void syncEntity(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        MadubiaoCapabilityProvider.get(entity).ifPresent(cap ->
                ModNetwork.sendToTracking(entity, snapshot(entity,cap))
        );
    }

    public static void playEerieHorseSoundForObservers(ServerLevel level, LivingEntity host,
                                                       int variant, float basePitch, float volume) {
        if (level == null || host == null) {
            return;
        }
        double x = host.getX();
        double y = host.getY() + host.getBbHeight() * 0.72;
        double z = host.getZ();
        PlayEerieHorseSoundPacket pkt = new PlayEerieHorseSoundPacket(x, y, z, variant, basePitch, volume);
        for (ServerPlayer sp : level.players()) {
            if (sp != host && sp.distanceToSqr(host) <= 32.0 * 32.0) {
                ModNetwork.sendToPlayer(sp, pkt);
            }
        }
    }

    public static int pickVariantForEntity(LivingEntity entity) {
        int h = entity.getUUID().hashCode() & 0x7FFFFFFF;
        int coat = h % 7;          // vanilla horse coats 0..6
        int markings = (h >> 4) % 5; // vanilla markings 0..4
        return (coat & 0xFF) | ((markings & 0xFF) << 8);
    }

    public static boolean attachBadgeToEntity(LivingEntity target, boolean silentToSelf) {
        if (!(target.level() instanceof ServerLevel level) || !target.isAlive()
                || isEquineEntity(target) || SinScoreTracker.isExemptEntity(target)) {
            return false;
        }
        IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(target).orElse(null);
        if (cap == null || cap.hasBadge() || cap.isFullyTransformed()) {
            return false;
        }
        BadgeTransfer.clear(target);
        cap.setHasBadge(true);
        if (cap.getProgress() < 1.0f) {
            cap.setProgress(1.0f);
        }
        if (cap.getHorseVariant() == 0) {
            cap.setHorseVariant(pickVariantForEntity(target));
        }
        cap.setPullClicks(0);
        cap.setLastPullTick(0L);
        cap.setMigrationDelayTicks(0);
        MadubiaoCapabilityProvider.syncToPersistentData(target, cap);
        syncEntity(target);
        com.abovethememe.core.authorbrush.RealityLogLedger.recordAnomalyEvent(
                level, target, "OOB-Madubiao", cap.getStage(), cap.getProgress());

        MadubiaoWorldData worldData = MadubiaoWorldData.get(level.getServer());
        if (worldData.getState() != MadubiaoWorldData.AnomalyState.CONTAINED) {
            worldData.setAttachedToHost(target.getUUID(), level.dimension().location().toString(),
                    target instanceof Player, target.blockPosition());
        }

        if (!silentToSelf && target instanceof ServerPlayer sp) {
            // Even when directly embedded, cognitive blindspot blurs the wearer's perception
            sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".madubiao.wearer_numb")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        }
        playEerieHorseSoundForObservers(level, target, 0, 0.72f, 0.55f);
        return true;
    }

    public static boolean attachBadgeFromItem(ServerLevel level, LivingEntity target, boolean silentToSelf) {
        if (level == null || !attachBadgeToEntity(target, silentToSelf)) {
            return false;
        }
        MadubiaoWorldData worldData = MadubiaoWorldData.get(level.getServer());
        worldData.setAttachedToHost(target.getUUID(), level.dimension().location().toString(),
                target instanceof Player, target.blockPosition());
        return true;
    }

    public static boolean attemptExtractClick(ServerLevel level, ServerPlayer extractor, LivingEntity target) {
        if (extractor == target) {
            return false;
        }
        IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(target).orElse(null);
        if (cap == null || !cap.hasBadge()) {
            return false;
        }

        long now = level.getGameTime();
        int prev = (now - cap.getLastPullTick() > 35L) ? 0 : cap.getPullClicks();
        int next = prev + 1;
        int required = ServerConfig.MADUBIAO_EXTRACT_CLICKS.get();
        cap.setPullClicks(next);
        cap.setLastPullTick(now);

        double cx = target.getX();
        double cy = target.getY() + target.getBbHeight() * 0.6;
        double cz = target.getZ();
        level.sendParticles(CRIMSON_FLESH_DUST, cx, cy, cz, 8, 0.28, 0.25, 0.28, 0.04);
        level.sendParticles(BRONZE_SIGIL_DUST, cx, cy, cz, 4, 0.22, 0.22, 0.22, 0.03);
        level.playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH_SMALL, SoundSource.PLAYERS, 0.8f, 0.75f + next * 0.08f);

        Vec3 tug = extractor.position().subtract(target.position());
        if (tug.lengthSqr() > 0.01) {
            Vec3 d = tug.normalize().scale(0.14);
            target.push(d.x, 0.08, d.z);
            target.hurtMarked = true;
        }

        if (next < required) {
            MadubiaoCapabilityProvider.syncToPersistentData(target, cap);
            syncEntity(target);
            extractor.displayClientMessage(Component.translatable(
                    "message." + AboveTheMemeMod.MOD_ID + ".madubiao.extract_progress", next, required)
                    .withStyle(ChatFormatting.GOLD), true);
            if (next % 2 == 0) {
                playEerieHorseSoundForObservers(level, target, 1, 0.78f + next * 0.04f, 0.75f);
            }
            return true;
        }

        BadgeTransfer.clear(target);
        cap.setHasBadge(false);
        cap.setPullClicks(0);
        cap.setLastPullTick(0L);
        cap.setMigrationDelayTicks(0);
        if (!cap.isFullyTransformed()) {
            cap.setProgress(0.0f);
            removeEquineAttributes(target);
        }
        MadubiaoCapabilityProvider.syncToPersistentData(target, cap);
        syncEntity(target);
        com.abovethememe.core.authorbrush.RealityLogLedger.recordAnomalyEvent(
                level, target, "OOB-Madubiao", cap.getStage(), cap.getProgress());

        ItemStack badge = MadubiaoBadgeItem.createFresh();
        if (!extractor.getInventory().add(badge)) {
            extractor.drop(badge, false);
        }
        MadubiaoWorldData worldData = MadubiaoWorldData.get(level.getServer());
        if (worldData.getState() != MadubiaoWorldData.AnomalyState.CONTAINED) {
            worldData.setHeldAsItem();
        }

        level.sendParticles(CRIMSON_FLESH_DUST, cx, cy, cz, 22, 0.35, 0.4, 0.35, 0.08);
        level.sendParticles(BRONZE_SIGIL_DUST, cx, cy, cz, 14, 0.3, 0.3, 0.3, 0.06);
        level.playSound(null, target.blockPosition(), SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.PLAYERS, 1.0f, 0.85f);
        playEerieHorseSoundForObservers(level, target, 3, 0.74f, 0.9f);
        int embedSec = Math.max(1, (ServerConfig.MADUBIAO_BARE_HAND_EMBED_TICKS.get() + 19) / 20);
        extractor.displayClientMessage(Component.translatable(
                "message." + AboveTheMemeMod.MOD_ID + ".madubiao.extracted_urgent", embedSec,
                        (ServerConfig.MADUBIAO_BARE_HAND_EMBED_TICKS.get()*3 + 19)/20)
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
        return true;
    }

    public static void forceFinishTransformation(ServerLevel level, LivingEntity entity, IMadubiaoCapability cap) {
        cap.setFullyTransformed(true);
        cap.setProgress(100.0f);
        if (cap.getHorseVariant() == 0) {
            cap.setHorseVariant(pickVariantForEntity(entity));
        }
        if (cap.hasBadge()) {
            BadgeTransfer.clear(entity);
            cap.setMigrationDelayTicks(BadgeTransfer.TICKS);
        }
        if (entity instanceof Mob mob) {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }
        applyEquineAttributes(entity, 3);
        entity.refreshDimensions();
        MadubiaoCapabilityProvider.syncToPersistentData(entity, cap);
        syncEntity(entity);
        com.abovethememe.core.authorbrush.RealityLogLedger.recordAnomalyEvent(level, entity, "OOB-Madubiao", 3, 100.0f);

        level.sendParticles(BRONZE_SIGIL_DUST, entity.getX(), entity.getY() + 1.0, entity.getZ(), 28, 0.6, 0.7, 0.6, 0.08);
        level.sendParticles(ParticleTypes.SMOKE, entity.getX(), entity.getY() + 0.8, entity.getZ(), 18, 0.45, 0.5, 0.45, 0.04);
        playEerieHorseSoundForObservers(level, entity, 3, 0.86f, 0.95f);
        if (entity instanceof ServerPlayer sp) {
            ModNetwork.sendToPlayer(sp, new PlayEerieHorseSoundPacket(sp.getX(), sp.getY(), sp.getZ(), 3, 0.86f, 0.85f));
            sp.displayClientMessage(Component.translatable(
                    "message." + AboveTheMemeMod.MOD_ID + ".madubiao.fully_horse_self")
                    .withStyle(ChatFormatting.GOLD), true);
        }
    }

    public static void migrateBadgeFrom(ServerLevel level, LivingEntity oldHost, IMadubiaoCapability oldCap) {
        oldCap.setHasBadge(false);
        oldCap.setPullClicks(0);
        oldCap.setLastPullTick(0L);
        oldCap.setMigrationDelayTicks(0);
        MadubiaoCapabilityProvider.syncToPersistentData(oldHost, oldCap);
        syncEntity(oldHost);

        if (isWorldContained(level)) {
            return;
        }

        LivingEntity nextTarget = BadgeTransfer.commit(level,oldHost);
        if (nextTarget != null && attachBadgeToEntity(nextTarget, true)) {
            com.abovethememe.core.anomaly.Loan.migrate(level,oldHost,nextTarget);
            spawnMigrationTrail(level, oldHost.position().add(0, oldHost.getBbHeight() * 0.6, 0),
                    nextTarget.position().add(0, nextTarget.getBbHeight() * 0.6, 0));
        } else {
            long delay = ServerConfig.MADUBIAO_SPROUT_INTERVAL_TICKS.get();
            ServerLevel ow = level.getServer() != null ? level.getServer().overworld() : null;
            MadubiaoWorldData.get(level.getServer()).setWandering((ow != null ? ow.getGameTime() : level.getGameTime()) + delay);
        }
    }

    /** A revised host must not retain the old migration countdown or a phantom saddle. */
    public static void reviseTransformation(ServerLevel level, LivingEntity entity, IMadubiaoCapability cap, int pct) {
        if (pct >= 100) {
            forceFinishTransformation(level, entity, cap);
            return;
        }
        BadgeTransfer.clear(entity);
        cap.setMigrationDelayTicks(0);
        // Only players can mount through the badge. Keep unrelated mob passengers intact.
        if (cap.getStage() == 3 || cap.isSaddled() || (!cap.hasBadge() && cap.getStage() >= 2)) {
            for (Entity passenger : entity.getPassengers()) {
                if (passenger instanceof Player) passenger.stopRiding();
            }
        }
        if (cap.isSaddled()) {
            cap.setSaddled(false);
            entity.spawnAtLocation(Items.SADDLE);
        }
        if (pct == 0) {
            cureAndReverse(level, entity);
            return;
        }
        cap.setProgress(pct);
        applyEquineAttributes(entity, cap.getStage());
        MadubiaoCapabilityProvider.syncToPersistentData(entity, cap);
        syncEntity(entity);
    }

    public static boolean cureAndReverse(ServerLevel level, LivingEntity entity) {
        IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(entity).orElse(null);
        if (cap == null || cap.isFullyTransformed() || (!cap.hasBadge() && cap.getProgress() <= 0.0f)) {
            return false;
        }
        BadgeTransfer.clear(entity);
        boolean hadBadge = cap.hasBadge();
        cap.setHasBadge(false);
        cap.setProgress(0.0f);
        cap.setPullClicks(0);
        cap.setLastPullTick(0L);
        cap.setMigrationDelayTicks(0);
        removeEquineAttributes(entity);
        MadubiaoCapabilityProvider.syncToPersistentData(entity, cap);
        syncEntity(entity);
        if (hadBadge) {
            MadubiaoWorldData worldData = MadubiaoWorldData.get(level.getServer());
            if (entity.getUUID().equals(worldData.getHostUuid()) && worldData.getState() == MadubiaoWorldData.AnomalyState.ATTACHED_TO_HOST) {
                ServerLevel ow = level.getServer() != null ? level.getServer().overworld() : null;
                worldData.setWandering((ow != null ? ow.getGameTime() : level.getGameTime()) + ServerConfig.MADUBIAO_SPROUT_INTERVAL_TICKS.get());
            }
        }
        return true;
    }

    private static void spawnMigrationTrail(ServerLevel level, Vec3 from, Vec3 to) {
        int steps = 16;
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            Vec3 p = from.lerp(to, t);
            level.sendParticles(BRONZE_SIGIL_DUST, p.x, p.y, p.z, 2, 0.08, 0.08, 0.08, 0.01);
        }
    }

    private static void applyEquineAttributes(LivingEntity entity, int stage) {
        double speedBonus = switch (stage) {
            case 1 -> 0.08;
            case 2 -> 0.22;
            case 3 -> 0.38;
            default -> 0.0;
        };
        AttributeInstance spd = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spd != null) {
            AttributeModifier cur = Port.getModifier(spd, HORSE_SPEED_UUID);
            if (cur == null || Math.abs(cur.amount() - speedBonus) > 1e-5) {
                if (cur != null) {
                    Port.removeModifier(spd, HORSE_SPEED_UUID);
                }
                if (speedBonus > 0.0) {
                    spd.addTransientModifier(Port.modifier(
                            HORSE_SPEED_UUID, "Madubiao Equine Swiftness", speedBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                }
            }
        }
        Attribute stepAttr = net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT.value();
        if (stepAttr != null) {
            AttributeInstance stepInst = entity.getAttribute(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(stepAttr));
            if (stepInst != null) {
                double stepBonus = stage >= 2 ? 0.6 : 0.0;
                AttributeModifier cur = Port.getModifier(stepInst, HORSE_STEP_UUID);
                if (cur == null || Math.abs(cur.amount() - stepBonus) > 1e-5) {
                    if (cur != null) {
                        Port.removeModifier(stepInst, HORSE_STEP_UUID);
                    }
                    if (stepBonus > 0.0) {
                        stepInst.addTransientModifier(Port.modifier(
                                HORSE_STEP_UUID, "Madubiao Equine Step", stepBonus, AttributeModifier.Operation.ADD_VALUE));
                    }
                }
            }
        }
    }

    private static void removeEquineAttributes(LivingEntity entity) {
        AttributeInstance spd = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spd != null) {
            Port.removeModifier(spd, HORSE_SPEED_UUID);
        }
        Attribute stepAttr = net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT.value();
        if (stepAttr != null) {
            AttributeInstance stepInst = entity.getAttribute(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(stepAttr));
            if (stepInst != null) {
                Port.removeModifier(stepInst, HORSE_STEP_UUID);
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (!ServerConfig.MADUBIAO_ENABLED.get()) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server == null || server.overworld() == null) {
            return;
        }
        int ticks = server.getTickCount();
        if (ticks % 20 != 0) {
            return;
        }
        MadubiaoWorldData worldData = MadubiaoWorldData.get(server);
        MadubiaoWorldData.AnomalyState state = worldData.getState();

        if (state == MadubiaoWorldData.AnomalyState.CONTAINED || state == MadubiaoWorldData.AnomalyState.HELD_AS_ITEM) {
            return;
        }

        if (state == MadubiaoWorldData.AnomalyState.ATTACHED_TO_HOST) {
            UUID hostId = worldData.getHostUuid();
            if (hostId == null) {
                worldData.setWandering(server.overworld().getGameTime() + ServerConfig.MADUBIAO_SPROUT_INTERVAL_TICKS.get());
                return;
            }
            LivingEntity host = findLivingAcrossLevels(server, hostId);
            if (host == null) {
                if (worldData.isHostPlayer()) {
                    return;
                }
                if (isTrackingChunkLoaded(server, worldData)) {
                    worldData.setWandering(server.overworld().getGameTime() + ServerConfig.MADUBIAO_SPROUT_INTERVAL_TICKS.get());
                }
                return;
            }
            if (!host.isAlive() || host.isRemoved()) {
                if (worldData.isHostPlayer() && host instanceof ServerPlayer) {
                    return;
                }
                worldData.setWandering(server.overworld().getGameTime() + ServerConfig.MADUBIAO_SPROUT_INTERVAL_TICKS.get());
                return;
            }
            worldData.updateTrackingPosition(host.blockPosition(), host.level().dimension().location().toString());
            return;
        }

        if (state == MadubiaoWorldData.AnomalyState.WANDERING) {
            if (isWorldContained(server.overworld())) {
                return;
            }
            long gameTime = server.overworld().getGameTime();
            if (gameTime < worldData.getNextSproutTick()) {
                return;
            }
            List<ServerPlayer> players = server.getPlayerList().getPlayers();
            if (players.isEmpty()) {
                return;
            }
            ServerPlayer anchor = players.get(server.overworld().random.nextInt(players.size()));
            ServerLevel lvl = anchor.serverLevel();
            List<LivingEntity> nearbyMobs = lvl.getEntitiesOfClass(LivingEntity.class, anchor.getBoundingBox().inflate(36.0),
                    e -> !(e instanceof Player) && isEligibleTarget(e)
                            && com.abovethememe.core.anomaly.AnomalyRules.beforeHorseTransfer(lvl,null,e));
            if (!nearbyMobs.isEmpty()) {
                LivingEntity chosen = nearbyMobs.get(lvl.random.nextInt(nearbyMobs.size()));
                attachBadgeToEntity(chosen, true);
            } else {
                worldData.setWandering(gameTime + ServerConfig.MADUBIAO_SPROUT_INTERVAL_TICKS.get());
            }
        }
    }

    private static boolean isTrackingChunkLoaded(MinecraftServer server, MadubiaoWorldData worldData) {
        if (!worldData.hasLastKnownPos()) {
            return true;
        }
        ResourceLocation dimRl = ResourceLocation.tryParse(worldData.getDimensionId());
        if (dimRl == null) {
            return true;
        }
        ServerLevel sl = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimRl));
        if (sl == null) {
            return true;
        }
        return sl.isLoaded(BlockPos.of(worldData.getLastKnownPos()));
    }

    @Nullable
    private static LivingEntity findLivingAcrossLevels(MinecraftServer server, UUID uuid) {
        for (ServerLevel sl : server.getAllLevels()) {
            Entity e = sl.getEntity(uuid);
            if (e instanceof LivingEntity living) {
                return living;
            }
        }
        return null;
    }

    @SubscribeEvent
    public static void onLivingTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity entity = Port.living(event);
        IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(entity).orElse(null);
        if (cap == null || cap.getStage() == 0) {
            return;
        }

        if (entity.level().isClientSide) {
            return;
        }
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }

        if (!cap.isFullyTransformed() && com.abovethememe.photo.Finger.pause(entity,5)) {
            removeEquineAttributes(entity);
            return;
        }
        int stage = cap.getStage();
        int idOff = Math.abs(entity.getId());

        if (!entity.isAlive()) return;
        // Progression toward complete horse transformation
        if (cap.hasBadge() && !cap.isFullyTransformed() && !isWorldContained(level)) {
            if (entity instanceof Player p && p.isSpectator()) {
                // Pause progression in spectator
            } else {
                float baseStep = entity instanceof Player
                        ? (100.0f / Math.max(40, ServerConfig.MADUBIAO_PLAYER_TRANSFORM_TICKS.get()))
                        : (100.0f / Math.max(40, ServerConfig.MADUBIAO_MOB_TRANSFORM_TICKS.get()));
                float willpowerFactor = computeWillpowerRateMultiplier(entity);
                double spreadRate = Math.max(0.0, com.abovethememe.core.authorbrush.AuthorWorldLawManager.getInfectionSpreadRate());
                float nextProg = cap.getProgress() + (float) (baseStep * willpowerFactor * spreadRate);
                int prevStage = cap.getStage();
                if (nextProg >= 100.0f) {
                    forceFinishTransformation(level, entity, cap);
                } else {
                    cap.setProgress(nextProg);
                    int newStage = cap.getStage();
                    if (newStage != prevStage || (entity.tickCount + idOff) % 5 == 0) {
                        MadubiaoCapabilityProvider.syncToPersistentData(entity, cap);
                        syncEntity(entity);
                    }
                    if (newStage != prevStage) {
                        com.abovethememe.core.authorbrush.RealityLogLedger.recordAnomalyEvent(
                                level, entity, "OOB-Madubiao", newStage, cap.getProgress());
                    }
                    if (newStage != prevStage && newStage == 2) {
                        playEerieHorseSoundForObservers(level, entity, 1, 0.76f, 0.8f);
                    }
                }
            }
        }

        stage = cap.getStage();
        if ((entity.tickCount + idOff) % 20 == 0 && stage >= 1) {
            applyEquineAttributes(entity, stage);
        }

        EquineMemory.tick(level, entity, stage);

        // Uncanny horse vocalizations heard ONLY by others during Stages 1-2 (and all in Stage 3)
        if (stage >= 1 && stage <= 2) {
            int period = stage == 1 ? 140 : 85;
            if ((entity.tickCount + idOff) % period == 0) {
                float pitch = stage == 1 ? (0.68f + level.random.nextFloat() * 0.14f) : (0.72f + level.random.nextFloat() * 0.34f);
                int soundVariant = stage == 1 ? 0 : (level.random.nextBoolean() ? 1 : 2);
                playEerieHorseSoundForObservers(level, entity, soundVariant, pitch, stage == 1 ? 0.55f : 0.78f);
            }
            if (stage == 2 && entity instanceof Mob mob && (mob.tickCount + idOff) % 60 == 0 && level.random.nextFloat() < 0.3f) {
                mob.setTarget(null);
            }
        }

        if (cap.isFullyTransformed()) {
            if (!(entity instanceof Player) && Math.abs(entity.getBbWidth() - 1.3964844f) > 0.1f) {
                entity.refreshDimensions();
            }
            if (entity instanceof Mob mob && (mob.getTarget() != null || !mob.getNavigation().isDone())) {
                if (!entity.isVehicle()) {
                    mob.setTarget(null);
                }
            }

            // Mounted horse control (Stage 3)
            if (entity.getFirstPassenger() instanceof Player rider && (cap.isSaddled() || entity instanceof Player)) {
                driveMountedHorse(level, entity, rider);
            }

            // Subtle galloping dust
            if (entity.onGround() && entity.getDeltaMovement().horizontalDistanceSqr() > 0.015 && (entity.tickCount & 3) == 0) {
                level.sendParticles(BRONZE_SIGIL_DUST, entity.getX(), entity.getY() + 0.1, entity.getZ(), 2, 0.25, 0.05, 0.25, 0.01);
            }

            // Auto-migrate badge to nearby creature after completing transformation!
            if (cap.hasBadge() && !isWorldContained(level)) {
                int delay = cap.getMigrationDelayTicks();
                if (delay > 1) {
                    if (delay % 4 == 0) BadgeTransfer.preview(level,entity,delay);
                    cap.setMigrationDelayTicks(delay - 1);
                } else {
                    migrateBadgeFrom(level, entity, cap);
                }
            }
        }
    }

    private static float computeWillpowerRateMultiplier(LivingEntity entity) {
        float mul = 1.0f;
        if (entity.isVehicle()) {
            mul *= 1.35f;
        }
        if (entity instanceof Player p) {
            if (p.getFoodData().getFoodLevel() <= 6 || p.getHealth() < p.getMaxHealth() * 0.4f) {
                mul *= 1.5f;
            }
        } else {
            if (SinScoreTracker.isBossEntity(entity)) {
                mul *= 0.65f;
            }
        }
        return mul;
    }

    private static void driveMountedHorse(ServerLevel level, LivingEntity mount, Player rider) {
        if (mount instanceof Mob mob) {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }
        mount.setYRot(rider.getYRot());
        mount.yRotO = mount.getYRot();
        mount.setXRot(rider.getXRot() * 0.5f);
        mount.yBodyRot = mount.getYRot();
        mount.yHeadRot = mount.getYRot();

        float strafe = rider.xxa * 0.5f;
        float forward = rider.zza;
        if (forward <= 0.0f) {
            forward *= 0.25f;
        }
        double yawRad = Math.toRadians(mount.getYRot());
        double sin = Math.sin(yawRad);
        double cos = Math.cos(yawRad);
        double baseSpeed = mount.getAttribute(Attributes.MOVEMENT_SPEED) != null
                ? mount.getAttributeValue(Attributes.MOVEMENT_SPEED)
                : 0.25;
        double rawSpeed = baseSpeed * 1.15;
        double speed = Double.isFinite(rawSpeed) ? Math.max(0.28, rawSpeed) : 0.28;
        double vx = (strafe * cos - forward * sin) * speed;
        double vz = (forward * cos + strafe * sin) * speed;
        Vec3 cur = mount.getDeltaMovement();
        double vy = cur.y;
        boolean jumpPressed = rider instanceof LivingEntityJumpAccessor acc && acc.abovethememe$isJumping();
        if (jumpPressed && mount.onGround()) {
            vy = 0.64;
            level.playSound(null, mount.blockPosition(), SoundEvents.HORSE_JUMP, SoundSource.NEUTRAL, 0.7f, 1.0f);
        }
        boolean steering = Math.abs(forward) > 0.01f || Math.abs(strafe) > 0.01f || jumpPressed;
        double inherited = EquineMemory.ride(level,mount,rider,forward,jumpPressed,vy);
        if (steering || inherited!=vy) {
            vy=inherited;
            mount.setDeltaMovement(vx, vy, vz);
            mount.hasImpulse = true;
            mount.hurtMarked = true;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntitySize(EntityEvent.Size event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level() == null) {
            return;
        }
        IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(entity).orElse(null);
        if (cap != null && cap.isFullyTransformed()) {
            event.setNewSize(EntityDimensions.scalable(1.3964844f, 1.6f));
            event.setNewSize(event.getNewSize().withEyeHeight(1.52f));
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Player actorPlayer = event.getEntity();
        LivingEntity target = EntityUtils.unwrapLiving(event.getTarget());
        if (actorPlayer == null || target == null || target == actorPlayer || !target.isAlive()) {
            return;
        }
        IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(target).orElse(null);
        if (cap == null || (!cap.hasBadge() && !cap.isFullyTransformed())) {
            return;
        }

        ItemStack held = actorPlayer.getMainHandItem();
        if (held.getItem() instanceof ConceptKnifeItem || held.getItem() instanceof ContainmentBoxItem
                || held.getItem() instanceof MadubiaoBadgeItem) {
            return;
        }
        if (event.getLevel().isClientSide) {
            boolean saddleReady = held.is(Items.SADDLE) && cap.isFullyTransformed() && !cap.isSaddled();
            boolean bareHandReady = held.isEmpty() && (cap.hasBadge() || cap.isFullyTransformed());
            if (saddleReady || bareHandReady) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
            return;
        }
        if (!(actorPlayer instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        // Saddle a Stage 3 transformed entity
        if (held.is(Items.SADDLE) && cap.isFullyTransformed() && !cap.isSaddled()) {
            cap.setSaddled(true);
            if (!player.getAbilities().instabuild) {
                held.shrink(1);
            }
            MadubiaoCapabilityProvider.syncToPersistentData(target, cap);
            syncEntity(target);
            level.playSound(null, target.blockPosition(), SoundEvents.HORSE_SADDLE, SoundSource.PLAYERS, 0.9f, 1.0f);
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }

        // Only bare-handed sneak rapid right-clicks yank OOB-Madubiao out of its flesh BEFORE mounting!
        if (cap.hasBadge() && held.isEmpty() && player.isShiftKeyDown()) {
            if (attemptExtractClick(level, player, target)) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return;
            }
        }

        // Mount with empty hand when Stage 3 (saddled/player/unbadged) or Stage 2+ sneak+mount after badge migrated
        if (held.isEmpty() && ((cap.isFullyTransformed() && (cap.isSaddled() || target instanceof Player || !cap.hasBadge()))
                || (cap.getStage() >= 2 && !cap.hasBadge() && player.isShiftKeyDown()))) {
            player.startRiding(target);
            level.playSound(null, target.blockPosition(), SoundEvents.HORSE_STEP, SoundSource.NEUTRAL, 0.6f, 0.9f);
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }

        // Bare-handed non-sneak rapid clicks can also yank before full transformation
        if (cap.hasBadge() && held.isEmpty()) {
            if (attemptExtractClick(level, player, target)) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(event.getEntity()).orElse(null);
        if (cap != null && cap.isFullyTransformed()) {
            event.setNewAboutToBeSetTarget(null);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        LivingEntity attacker = EntityUtils.unwrapLiving(event.getSource().getEntity());
        if (attacker != null) {
            IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(attacker).orElse(null);
            if (cap != null && cap.isFullyTransformed()) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHurt(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        LivingEntity attacker = EntityUtils.unwrapLiving(event.getSource().getEntity());
        if (attacker != null) {
            IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(attacker).orElse(null);
            if (cap != null && cap.isFullyTransformed()) {
                event.setAmount(0.0f);
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || AnomalyDepth.deferTransformedAttack(event, AnomalyDepth.MADUBIAO)) {
            return;
        }
        IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(player).orElse(null);
        if (cap != null && cap.isFullyTransformed()) {
            event.setCanceled(true);
            if (player.level() instanceof ServerLevel sl) {
                playEerieHorseSoundForObservers(sl, player, 0, 0.85f, 0.8f);
            }
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(player).orElse(null);
        if (cap == null || !cap.isFullyTransformed() || !(player.level() instanceof ServerLevel sl)) {
            return;
        }
        long now = sl.getGameTime();
        if (now - player.getPersistentData().getLong(TAG_LAST_GRAZE_TICK) < 12L) {
            return;
        }
        BlockPos pos = event.getPos();
        if (!player.mayBuild() || !sl.mayInteract(player, pos)) {
            return;
        }
        BlockState state = sl.getBlockState(pos);
        boolean grazeable = state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.SHORT_GRASS)
                || state.is(Blocks.TALL_GRASS) || state.is(Blocks.FERN) || state.is(Blocks.HAY_BLOCK);
        if (grazeable) {
            player.getPersistentData().putLong(TAG_LAST_GRAZE_TICK, now);
            if (state.is(Blocks.GRASS_BLOCK)) {
                sl.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
            } else {
                sl.destroyBlock(pos, false, player);
            }
            player.getFoodData().eat(3, 0.4f);
            player.heal(2.0f);
            sl.playSound(null, pos, SoundEvents.HORSE_EAT, SoundSource.PLAYERS, 0.8f, 1.0f);
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onFoodEaten(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(player).orElse(null);
        if (cap == null || cap.getStage() < 1) {
            return;
        }
        ItemStack stack = event.getItem();
        Item item = stack.getItem();
        if (item == Items.CARROT || item == Items.GOLDEN_CARROT || item == Items.APPLE || item == Items.GOLDEN_APPLE
                || item == Items.BREAD || item == Items.SUGAR) {
            player.getFoodData().eat(3, 0.35f);
            if (!cap.isFullyTransformed()) {
                float next = cap.getProgress() + 2.5f;
                if (next >= 100.0f && player.level() instanceof ServerLevel sl) {
                    forceFinishTransformation(sl, player, cap);
                } else {
                    cap.setProgress(next);
                    MadubiaoCapabilityProvider.syncToPersistentData(player, cap);
                    syncEntity(player);
                }
            }
        } else if (StackData.isEdible(stack) && item.getFoodProperties(stack, player) != null
                && stack.is(net.minecraft.tags.ItemTags.MEAT)) {
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100, 0, true, false));
        }
    }

    @SubscribeEvent
    public static void onServerChat(ServerChatEvent event) {
        ServerPlayer sp = event.getPlayer();
        IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(sp).orElse(null);
        if (cap == null || cap.getStage() < 2) {
            return;
        }
        float chance = cap.isFullyTransformed() ? 0.85f : 0.40f;
        if (sp.getRandom().nextFloat() >= chance) {
            return;
        }
        String suffix = switch (sp.getRandom().nextInt(3)) {
            case 0 -> " ……嘶律律……";
            case 1 -> " ……（啃草声）";
            default -> " ……騳……";
        };
        event.setMessage(event.getMessage().copy().append(Component.literal(suffix)
                .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC)));
    }

    @SubscribeEvent
    public static void onItemExpire(ItemExpireEvent event) {
        ItemEntity itemEnt = event.getEntity();
        if (itemEnt.level() instanceof ServerLevel sl && itemEnt.getItem().getItem() instanceof MadubiaoBadgeItem) {
            handleBadgeItemDestroyed(sl, itemEnt.blockPosition());
        }
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel sl
                && event.getEntity() instanceof ItemEntity itemEnt
                && itemEnt.getItem().getItem() instanceof MadubiaoBadgeItem
                && itemEnt.getRemovalReason() == Entity.RemovalReason.KILLED) {
            handleBadgeItemDestroyed(sl, itemEnt.blockPosition());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.isCanceled()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        IMadubiaoCapability cap = MadubiaoCapabilityProvider.get(entity).orElse(null);
        if (cap == null) {
            return;
        }
        boolean changed = false;
        if (cap.isSaddled()) {
            cap.setSaddled(false);
            changed = true;
            level.addFreshEntity(new ItemEntity(level, entity.getX(), entity.getY() + 0.4, entity.getZ(), new ItemStack(Items.SADDLE)));
        }
        if (cap.hasBadge() && !(entity instanceof Player)) {
            migrateBadgeFrom(level, entity, cap);
            changed = true;
        }
        if (changed) {
            MadubiaoCapabilityProvider.syncToPersistentData(entity, cap);
        }
    }

    @SubscribeEvent
    public static void onLivingConversionPost(LivingConversionEvent.Post event) {
        LivingEntity oldEnt = event.getEntity();
        LivingEntity outcome = event.getOutcome();
        if (!(oldEnt.level() instanceof ServerLevel level) || outcome == null || !outcome.isAlive()) {
            return;
        }
        IMadubiaoCapability oldCap = MadubiaoCapabilityProvider.get(oldEnt).orElse(null);
        if (oldCap == null || (!oldCap.hasBadge() && !oldCap.isFullyTransformed() && oldCap.getProgress() <= 0.0f)) {
            return;
        }
        MadubiaoCapabilityProvider.get(outcome).ifPresent(newCap -> {
            newCap.copyFrom(oldCap);
            MadubiaoCapabilityProvider.syncToPersistentData(outcome, newCap);
            if (newCap.hasBadge()) {
                MadubiaoWorldData worldData = MadubiaoWorldData.get(level.getServer());
                if (oldEnt.getUUID().equals(worldData.getHostUuid())) {
                    worldData.setAttachedToHost(outcome.getUUID(), level.dimension().location().toString(),
                            false, outcome.blockPosition());
                }
            }
            oldCap.setHasBadge(false);
            applyEquineAttributes(outcome, newCap.getStage());
            if (newCap.isFullyTransformed()) {
                outcome.refreshDimensions();
            }
            syncEntity(outcome);
        });
    }

    private static void syncPlayerEquineAndState(ServerPlayer sp) {
        MadubiaoCapabilityProvider.get(sp).ifPresent(cap -> {
            if (cap.getStage() >= 1 || cap.isFullyTransformed()) {
                applyEquineAttributes(sp, cap.getStage());
                if (cap.isFullyTransformed()) {
                    sp.refreshDimensions();
                }
            }
        });
        syncEntity(sp);
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncPlayerEquineAndState(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncPlayerEquineAndState(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncPlayerEquineAndState(sp);
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof LivingEntity living && event.getEntity() instanceof ServerPlayer tracker) {
            MadubiaoCapabilityProvider.get(living).ifPresent(cap -> {
                if (cap.hasBadge() || cap.isFullyTransformed() || cap.getProgress() > 0.0f) {
                    ModNetwork.sendToPlayer(tracker, snapshot(living,cap));
                }
            });
        }
    }
}
