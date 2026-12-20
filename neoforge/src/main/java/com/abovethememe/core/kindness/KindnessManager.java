package com.abovethememe.core.kindness;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.ai.UniversalAiController;
import com.abovethememe.core.sin.SinScoreTracker;
import com.abovethememe.entity.KindnessSwordEntity;
import com.abovethememe.item.KindnessSwordItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.MonologueToastPacket;
import com.abovethememe.network.SyncKindnessPacket;
import com.abovethememe.registry.ModDamageTypes;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModItems;
import com.abovethememe.util.EntityUtils;
import com.abovethememe.world.KindnessWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class KindnessManager {

    public static boolean isBoundBySword(LivingEntity entity) {
        return KindnessCapabilityProvider.get(entity).map(IKindnessCapability::isSwordHost).orElse(false);
    }

    public static boolean isWorldContained(ServerLevel level) {
        return level != null && (KindnessWorldData.get(level.getServer()).getState() == KindnessWorldData.SwordState.CONTAINED
                || com.abovethememe.core.conceptknife.WorldConceptSavedData.isContagionSevered(
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_MEME_CONTAGION)
                || com.abovethememe.core.authorbrush.AuthorWorldLawManager.isModInfectionSpreadBlocked());
    }

    public static void discardWorldSwordEntity(MinecraftServer server, @Nullable UUID swordUuid, @Nullable Entity except) {
        if (server == null || swordUuid == null) {
            return;
        }
        for (ServerLevel lvl : server.getAllLevels()) {
            Entity existing = lvl.getEntity(swordUuid);
            if (existing instanceof KindnessSwordEntity sword && existing != except && sword.isAlive()) {
                sword.discard();
            }
        }
    }

    @Nullable
    public static KindnessSwordEntity findWorldSwordEntity(MinecraftServer server, @Nullable UUID swordUuid) {
        if (server == null || swordUuid == null) {
            return null;
        }
        for (ServerLevel lvl : server.getAllLevels()) {
            Entity existing = lvl.getEntity(swordUuid);
            if (existing instanceof KindnessSwordEntity sword && sword.isAlive()) {
                return sword;
            }
        }
        return null;
    }

    public static boolean hasSwordInInventory(Player player) {
        if (player == null) {
            return false;
        }
        if (player.containerMenu != null && player.containerMenu.getCarried().getItem() instanceof KindnessSwordItem) {
            return true;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).getItem() instanceof KindnessSwordItem) {
                return true;
            }
        }
        return false;
    }

    public static void syncEntity(LivingEntity entity) {
        if (entity.level().isClientSide) {
            return;
        }
        KindnessCapabilityProvider.get(entity).ifPresent(cap ->
                ModNetwork.sendToTracking(entity, new SyncKindnessPacket(entity.getId(), cap.serializeNBT()))
        );
    }

    public static void infectEntity(LivingEntity target, @Nullable LivingEntity evangelist) {
        infectEntity(target, evangelist, false);
    }

    public static void infectEntity(LivingEntity target, @Nullable LivingEntity evangelist, boolean bypassSinThreshold) {
        if (target.level().isClientSide || !target.isAlive() || SinScoreTracker.isExemptEntity(target)) {
            return;
        }
        if (target.level() instanceof ServerLevel sl && isWorldContained(sl)) {
            return;
        }
        IKindnessCapability existing = KindnessCapabilityProvider.get(target).orElse(null);
        if (existing == null) {
            return;
        }
        if (!bypassSinThreshold && target instanceof Player player && !existing.isInfected() && !existing.isSwordHost()
                && !SinScoreTracker.meetsPlayerInfectionThreshold(player)) {
            int mySin = (int) Math.round(SinScoreTracker.getSinScore(player));
            int reqSin = (int) Math.round(ServerConfig.PLAYER_INFECTION_SIN_THRESHOLD.get());
            if (target instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable(
                        "message." + AboveTheMemeMod.MOD_ID + ".kindness.sin_too_low", mySin, reqSin)
                        .withStyle(ChatFormatting.GOLD), true);
            }
            if (evangelist instanceof ServerPlayer asp && asp != target) {
                asp.displayClientMessage(Component.literal("✦ 目标玩家「" + target.getDisplayName().getString()
                                + "」的罪孽值不足 (" + mySin + "/" + reqSin + ")，暂时免疫被动善意感染（可用善意之剑或善意纸强制转化）！")
                        .withStyle(ChatFormatting.GOLD), true);
            }
            return;
        }
        int prevStage = existing.getStage();
        boolean firstInfection = !existing.isInfected();
        if (firstInfection) {
            existing.setInfected(true);
            existing.setKindnessProgress(Math.max(15.0f, existing.getKindnessProgress()));
            if (!(target instanceof Player)) {
                boolean isBoss = SinScoreTracker.isBossEntity(target);
                int maxDrops = isBoss ? ServerConfig.BOSS_MAX_DROPS.get() : ServerConfig.NORMAL_MOB_MAX_DROPS.get();
                existing.setDevotionDropsLeft(maxDrops);
                existing.setNextDropCooldownTicks(20); // Welcome gift in 1s
            }
        } else {
            double spreadRate = Math.max(0.0, com.abovethememe.core.authorbrush.AuthorWorldLawManager.getInfectionSpreadRate());
            existing.setKindnessProgress(existing.getKindnessProgress() + (float) (8.0 * spreadRate));
        }
        KindnessCapabilityProvider.syncToPersistentData(target, existing);
        syncEntity(target);
        if ((firstInfection || existing.getStage() != prevStage || existing.isFullyTransformed())
                && target.level() instanceof ServerLevel sl) {
            com.abovethememe.core.authorbrush.RealityLogLedger.recordAnomalyEvent(
                    sl, target, "OOB-Kindness", existing.getStage(), existing.getKindnessProgress());
        }

        if (firstInfection && target instanceof ServerPlayer sp) {
            ModNetwork.sendToPlayer(sp, new MonologueToastPacket("message." + AboveTheMemeMod.MOD_ID + ".kindness.infected_player"));
        }

        if (target instanceof Mob mob) {
            mob.setTarget(null);
            UniversalAiController.ensureGoalsInjected(mob);
        }

        if (evangelist != null) {
            SinScoreTracker.addRedemption(evangelist, 20.0);
        }
    }

    public static void bindSwordToEntity(LivingEntity host, @Nullable KindnessSwordEntity swordEntity) {
        if (!(host.level() instanceof ServerLevel level) || !host.isAlive()) {
            return;
        }
        UUID swordId = swordEntity != null ? swordEntity.getUUID() : UUID.randomUUID();
        KindnessWorldData worldData = KindnessWorldData.get(level.getServer());

        if (ServerConfig.UNIQUE_WORLD_SWORD.get()) {
            if (worldData.getHostEntityUuid() != null && !worldData.getHostEntityUuid().equals(host.getUUID())) {
                LivingEntity prevHost = findLivingAcrossLevels(level.getServer(), worldData.getHostEntityUuid());
                if (prevHost != null) {
                    unbindFromHost(prevHost);
                }
            }
            if (worldData.getSwordEntityUuid() != null) {
                discardWorldSwordEntity(level.getServer(), worldData.getSwordEntityUuid(), swordEntity);
            }
        }

        // Clear attraction from all nearby mobs
        for (LivingEntity nearby : level.getEntitiesOfClass(LivingEntity.class, host.getBoundingBox().inflate(48.0))) {
            KindnessCapabilityProvider.get(nearby).ifPresent(c -> c.setAttractedToSwordUuid(null));
        }

        boolean[] logStage1 = {false};
        if (host instanceof Player player) {
            KindnessCapabilityProvider.get(player).ifPresent(cap -> {
                boolean wasInf = cap.isInfected();
                int prevSt = cap.getStage();
                cap.setInfected(true);
                cap.setSwordHost(true);
                cap.setBoundSwordUuid(swordId);
                cap.setKindnessProgress(Math.max(25.0f, cap.getKindnessProgress()));
                KindnessCapabilityProvider.syncToPersistentData(player, cap);
                if (!wasInf || cap.getStage() != prevSt) {
                    logStage1[0] = true;
                }
            });
            ensureSwordInPlayerInventory(player);
            if (player instanceof ServerPlayer sp) {
                ModNetwork.sendToPlayer(sp, new MonologueToastPacket("message." + AboveTheMemeMod.MOD_ID + ".kindness.bound_player"));
            }
        } else {
            KindnessCapabilityProvider.get(host).ifPresent(cap -> {
                boolean wasInf = cap.isInfected();
                int prevSt = cap.getStage();
                cap.setInfected(true);
                cap.setSwordHost(true);
                cap.setBoundSwordUuid(swordId);
                cap.setKindnessProgress(Math.max(45.0f, cap.getKindnessProgress()));
                boolean isBoss = SinScoreTracker.isBossEntity(host);
                cap.setDevotionDropsLeft(isBoss ? ServerConfig.BOSS_MAX_DROPS.get() : ServerConfig.NORMAL_MOB_MAX_DROPS.get());
                cap.setNextDropCooldownTicks(20);
                KindnessCapabilityProvider.syncToPersistentData(host, cap);
                if (!wasInf || cap.getStage() != prevSt) {
                    logStage1[0] = true;
                }
            });
            if (host instanceof Mob mob) {
                mob.setTarget(null);
                UniversalAiController.ensureGoalsInjected(mob);
            }
        }

        worldData.setBoundToEntity(host.getUUID(), swordId, level.dimension().location().toString(),
                host instanceof Player, host.blockPosition());
        syncEntity(host);
        if (logStage1[0]) {
            KindnessCapabilityProvider.get(host).ifPresent(cap ->
                    com.abovethememe.core.authorbrush.RealityLogLedger.recordAnomalyEvent(
                            level, host, "OOB-Kindness", cap.getStage(), cap.getKindnessProgress()));
        }

        level.sendParticles(ParticleTypes.END_ROD, host.getX(), host.getY() + host.getBbHeight() * 0.7, host.getZ(), 25, 0.5, 0.8, 0.5, 0.08);
        level.playSound(null, host.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8f, 1.4f);

        if (swordEntity != null && swordEntity.isAlive()) {
            swordEntity.discard();
        }
    }

    public static void unbindFromHost(LivingEntity oldHost) {
        KindnessStageHandler.clearAscensionState(oldHost);
        KindnessStageHandler.removeSpeedBoost(oldHost);
        KindnessCapabilityProvider.get(oldHost).ifPresent(cap -> {
            cap.setSwordHost(false);
            cap.setBoundSwordUuid(null);
            cap.setAllowOverKindnessDeath(false);
            if (!cap.isFullyTransformed()) {
                cap.setInfected(false);
                cap.setKindnessProgress(0.0f);
            }
            KindnessCapabilityProvider.syncToPersistentData(oldHost, cap);
        });
        if (oldHost instanceof Player player) {
            removeSwordFromPlayerInventory(player);
        }
        syncEntity(oldHost);
    }

    public static void ensureSwordInPlayerInventory(Player player) {
        if (player.containerMenu != null && player.containerMenu.getCarried().getItem() instanceof KindnessSwordItem) {
            return;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).getItem() instanceof KindnessSwordItem) {
                return;
            }
        }
        ItemStack stack = new ItemStack(ModItems.KINDNESS_SWORD.get());
        if (!player.getInventory().add(stack)) {
            boolean nearbyGroundSword = !player.level().getEntitiesOfClass(ItemEntity.class,
                    player.getBoundingBox().inflate(8.0),
                    e -> e.isAlive() && e.getItem().getItem() instanceof KindnessSwordItem).isEmpty();
            if (!nearbyGroundSword) {
                player.drop(stack, false);
            }
        }
    }

    private static ItemStack afterSwordRemoval(ItemStack sword) {
        if (!ConceptBladeAttachment.isAttached(sword)) return ItemStack.EMPTY;
        ItemStack knife = ConceptBladeAttachment.storedBlade(sword);
        // Keep unreadable attachments intact rather than minting or destroying a knife.
        return knife.isEmpty() ? sword : knife;
    }

    public static void removeSwordFromPlayerInventory(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s.getItem() instanceof KindnessSwordItem) {
                player.getInventory().setItem(i, afterSwordRemoval(s));
            }
        }
        if (player.containerMenu != null && player.containerMenu.getCarried().getItem() instanceof KindnessSwordItem) {
            player.containerMenu.setCarried(afterSwordRemoval(player.containerMenu.getCarried()));
            player.containerMenu.broadcastChanges();
        }
    }

    public static void forceSwapSwordToMainHand(Player player) {
        if (player.getMainHandItem().getItem() instanceof KindnessSwordItem) {
            return;
        }
        int swordSlot = -1;
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            if (player.getInventory().items.get(i).getItem() instanceof KindnessSwordItem) {
                swordSlot = i;
                break;
            }
        }
        if (swordSlot >= 0) {
            int selected = player.getInventory().selected;
            ItemStack oldMain = player.getInventory().items.get(selected).copy();
            ItemStack sword = player.getInventory().items.get(swordSlot).copy();
            player.getInventory().items.set(selected, sword);
            player.getInventory().items.set(swordSlot, oldMain);
            player.inventoryMenu.broadcastChanges();
        } else if (player.getOffhandItem().getItem() instanceof KindnessSwordItem) {
            int selected = player.getInventory().selected;
            ItemStack oldMain = player.getInventory().items.get(selected).copy();
            ItemStack sword = player.getOffhandItem().copy();
            player.getInventory().items.set(selected, sword);
            player.getInventory().offhand.set(0, oldMain);
            player.inventoryMenu.broadcastChanges();
        }
    }

    /** Detach only this player's binding. Do not disturb a different host's unique sword. */
    public static void releaseOnDeath(ServerPlayer player) {
        KindnessStageHandler.clearAscensionState(player);
        KindnessStageHandler.removeSpeedBoost(player);
        KindnessWorldData world = KindnessWorldData.get(player.serverLevel().getServer());
        if (player.getUUID().equals(world.getHostEntityUuid())) {
            world.setDormant();
            removeSwordFromPlayerInventory(player);
        }
    }

    public static boolean hasInfection(IKindnessCapability cap) {
        return cap != null && (cap.isInfected() || cap.isSwordHost()
                || cap.isFullyTransformed() || cap.getKindnessProgress() > 0);
    }

    /** Only the knife can cut through the final stage. Normal remedies keep their own rules. */
    public static boolean severInfection(ServerLevel level, LivingEntity entity) {
        return clearKindness(level, entity, true);
    }

    public static boolean cureKindness(ServerLevel level, LivingEntity entity) {
        return clearKindness(level, entity, false);
    }

    private static boolean clearKindness(ServerLevel level, LivingEntity entity, boolean sever) {
        if (level == null || entity == null) {
            return false;
        }
        IKindnessCapability cap = KindnessCapabilityProvider.get(entity).orElse(null);
        if (!hasInfection(cap) || (!sever && cap.isFullyTransformed())) return false;
        // While latched, even writing zero sets progression straight back to 100.
        cap.setFullyTransformed(false);
        cap.setAscendedOnce(false);
        cap.setNextDropCooldownTicks(0);
        cap.setProtectHurtUntilTick(0);
        KindnessStageHandler.clearAscensionState(entity);
        KindnessStageHandler.removeSpeedBoost(entity);
        if (entity instanceof Player p) {
            removeSwordFromPlayerInventory(p);
        }
        cap.setInfected(false);
        cap.setSwordHost(false);
        cap.setKindnessProgress(0.0f);
        cap.setBoundSwordUuid(null);
        cap.setAttractedToSwordUuid(null);
        cap.setDevotionDropsLeft(0);
        cap.setAllowOverKindnessDeath(false);
        KindnessCapabilityProvider.syncToPersistentData(entity, cap);
        syncEntity(entity);
        KindnessWorldData worldData = KindnessWorldData.get(level.getServer());
        if (worldData.getHostEntityUuid() != null && worldData.getHostEntityUuid().equals(entity.getUUID())) {
            worldData.setDormant();
        }
        if (entity instanceof Mob mob) {
            mob.setTarget(null);
        }
        return true;
    }

    public static boolean containSwordFromPlayer(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        IKindnessCapability cap = KindnessCapabilityProvider.get(player).orElse(null);
        boolean hasSword = hasSwordInInventory(player);
        if (!hasSword && (cap == null || !cap.isSwordHost())) {
            return false;
        }
        KindnessStageHandler.clearAscensionState(player);
        removeSwordFromPlayerInventory(player);
        if (cap != null) {
            cap.setSwordHost(false);
            cap.setBoundSwordUuid(null);
            cap.setAttractedToSwordUuid(null);
            cap.setAllowOverKindnessDeath(false);
            if (!cap.isFullyTransformed()) {
                KindnessStageHandler.removeSpeedBoost(player);
                cap.setInfected(false);
                cap.setKindnessProgress(0.0f);
            } else {
                cap.setInfected(true);
                cap.setKindnessProgress(100.0f);
                cap.setFullyTransformed(true);
            }
            KindnessCapabilityProvider.syncToPersistentData(player, cap);
            syncEntity(player);
        }
        KindnessWorldData worldData = KindnessWorldData.get(level.getServer());
        if (worldData.getHostEntityUuid() != null && !player.getUUID().equals(worldData.getHostEntityUuid())) {
            LivingEntity otherHost = findLivingAcrossLevels(level.getServer(), worldData.getHostEntityUuid());
            if (otherHost != null) {
                unbindFromHost(otherHost);
            }
        }
        if (worldData.getSwordEntityUuid() != null) {
            discardWorldSwordEntity(level.getServer(), worldData.getSwordEntityUuid(), null);
        }
        worldData.setContained();
        return true;
    }

    public static void containGroundSword(ServerLevel level, KindnessSwordEntity sword) {
        KindnessWorldData worldData = KindnessWorldData.get(level.getServer());
        if (worldData.getHostEntityUuid() != null) {
            LivingEntity prevHost = findLivingAcrossLevels(level.getServer(), worldData.getHostEntityUuid());
            if (prevHost != null) {
                unbindFromHost(prevHost);
            }
        }
        if (worldData.getSwordEntityUuid() != null) {
            discardWorldSwordEntity(level.getServer(), worldData.getSwordEntityUuid(), sword);
        }
        if (sword.isAlive()) {
            sword.discard();
        }
        worldData.setContained();
    }

    public static boolean containSwordFromHost(ServerLevel level, LivingEntity host) {
        if (level == null || host == null) {
            return false;
        }
        IKindnessCapability cap = KindnessCapabilityProvider.get(host).orElse(null);
        if (cap == null || !cap.isSwordHost()) {
            return false;
        }
        KindnessWorldData worldData = KindnessWorldData.get(level.getServer());
        if (worldData.getSwordEntityUuid() != null) {
            discardWorldSwordEntity(level.getServer(), worldData.getSwordEntityUuid(), null);
        }
        unbindFromHost(host);
        cap.setAttractedToSwordUuid(null);
        if (!cap.isFullyTransformed()) {
            KindnessStageHandler.removeSpeedBoost(host);
            cap.setInfected(false);
            cap.setKindnessProgress(0.0f);
        } else {
            cap.setInfected(true);
            cap.setKindnessProgress(100.0f);
            cap.setFullyTransformed(true);
        }
        KindnessCapabilityProvider.syncToPersistentData(host, cap);
        syncEntity(host);
        worldData.setContained();
        level.sendParticles(ParticleTypes.END_ROD, host.getX(), host.getY() + host.getBbHeight() * 0.7, host.getZ(),
                24, 0.4, 0.5, 0.4, 0.05);
        level.playSound(null, host.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9f, 1.4f);
        return true;
    }

    public static void unbindPreviousWorldSwordHolder(MinecraftServer server, @Nullable Player ignorePlayer) {
        if (server == null) {
            return;
        }
        KindnessWorldData worldData = KindnessWorldData.get(server);
        if (worldData.getSwordEntityUuid() != null) {
            discardWorldSwordEntity(server, worldData.getSwordEntityUuid(), null);
        }
        UUID prevHostUuid = worldData.getHostEntityUuid();
        if (prevHostUuid != null && (ignorePlayer == null || !prevHostUuid.equals(ignorePlayer.getUUID()))) {
            LivingEntity prevHost = findLivingAcrossLevels(server, prevHostUuid);
            if (prevHost != null) {
                unbindFromHost(prevHost);
            }
        }
    }

    public static void releaseSwordFromBox(ServerLevel level, ServerPlayer player, BlockPos pos) {
        if (ServerConfig.UNIQUE_WORLD_SWORD.get()) {
            unbindPreviousWorldSwordHolder(level.getServer(), null);
        }
        KindnessSwordEntity sword = new KindnessSwordEntity(ModEntities.KINDNESS_SWORD.get(), level);
        sword.setPos(pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5);
        level.addFreshEntity(sword);
        KindnessWorldData.get(level.getServer()).setActiveOnGround(sword.getUUID(), level.dimension().location().toString(), pos);
        level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 30, 0.3, 1.2, 0.3, 0.05);
        level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9f, 1.4f);
    }

    @SubscribeEvent
    public static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server == null || server.overworld() == null) {
            return;
        }
        int tickCount = server.getTickCount();
        KindnessWorldData worldData = KindnessWorldData.get(server);

        // Every 40 ticks: check host vitality & transfer ("betrayal" to higher sin entity)
        if (!isWorldContained(server.overworld())) {
            if (tickCount % 40 == 0 && worldData.getState() == KindnessWorldData.SwordState.BOUND_TO_ENTITY) {
                handleTransferCheck(server, worldData);
            } else if (tickCount % 40 == 0 && worldData.getState() == KindnessWorldData.SwordState.ACTIVE_ON_GROUND) {
                KindnessSwordEntity sw = findWorldSwordEntity(server, worldData.getSwordEntityUuid());
                if (sw != null) {
                    worldData.updateTrackingPosition(sw.blockPosition(), sw.level().dimension().location().toString());
                } else if (isTrackingChunkLoaded(server, worldData)) {
                    worldData.setDormant();
                }
            }

            // Every 100 ticks: autonomous manifestation if dormant
            if (tickCount % 100 == 0 && worldData.getState() == KindnessWorldData.SwordState.DORMANT
                    && ServerConfig.UNIQUE_WORLD_SWORD.get()) {
                tryAutonomousManifest(server, worldData);
            }
        }
    }

    private static boolean isTrackingChunkLoaded(MinecraftServer server, KindnessWorldData worldData) {
        if (!worldData.hasLastKnownPos()) {
            return true;
        }
        ResourceLocation dimRl = ResourceLocation.tryParse(worldData.getDimensionId());
        if (dimRl == null) {
            return true;
        }
        ServerLevel targetLevel = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimRl));
        if (targetLevel == null) {
            return true;
        }
        return targetLevel.isLoaded(BlockPos.of(worldData.getLastKnownPos()));
    }

    private static void handleTransferCheck(MinecraftServer server, KindnessWorldData worldData) {
        UUID hostUuid = worldData.getHostEntityUuid();
        if (hostUuid == null) {
            worldData.setDormant();
            return;
        }
        LivingEntity host = findLivingAcrossLevels(server, hostUuid);
        if (host == null) {
            // Keep bound if player is offline or if the non-player host's chunk is unloaded
            if (worldData.isHostPlayer()) {
                return;
            }
            if (server.getPlayerList().getPlayer(hostUuid) == null && server.getProfileCache() != null
                    && server.getProfileCache().get(hostUuid).isPresent()) {
                return;
            }
            if (isTrackingChunkLoaded(server, worldData)) {
                worldData.setDormant();
            }
            return;
        }
        if (!host.isAlive() || host.isRemoved()) {
            if (worldData.isHostPlayer() && host instanceof ServerPlayer) {
                return;
            }
            worldData.setDormant();
            return;
        }
        if (!(host.level() instanceof ServerLevel level)) {
            return;
        }
        worldData.updateTrackingPosition(host.blockPosition(), level.dimension().location().toString());
        double hostSin = SinScoreTracker.getSinScore(host);
        double requiredSin = hostSin + ServerConfig.TRANSFER_SIN_GAP.get();

        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, host.getBoundingBox().inflate(48.0),
                e -> e != host && e.isAlive() && !SinScoreTracker.isExemptEntity(e)
                        && !KindnessCapabilityProvider.get(e).map(IKindnessCapability::isInfected).orElse(false));

        LivingEntity worst = null;
        double worstSin = requiredSin;
        for (LivingEntity cand : candidates) {
            if (cand instanceof Player && !SinScoreTracker.meetsPlayerInfectionThreshold(cand)) {
                continue;
            }
            double s = SinScoreTracker.getSinScore(cand);
            if (s > worstSin) {
                worstSin = s;
                worst = cand;
            }
        }

        if (worst != null) {
            Vec3 oldPos = host.position().add(0, host.getBbHeight() * 0.7, 0);
            Vec3 newPos = worst.position().add(0, worst.getBbHeight() * 0.7, 0);
            spawnTransferTrail(level, oldPos, newPos);
            if (host instanceof ServerPlayer sp) {
                ModNetwork.sendToPlayer(sp, new MonologueToastPacket("message." + AboveTheMemeMod.MOD_ID + ".monologue.transfer"));
            }
            unbindFromHost(host);
            bindSwordToEntity(worst, null);
        }
    }

    private static void spawnTransferTrail(ServerLevel level, Vec3 from, Vec3 to) {
        int steps = 18;
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            Vec3 p = from.lerp(to, t);
            level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 2, 0.05, 0.05, 0.05, 0.01);
        }
    }

    private static void tryAutonomousManifest(MinecraftServer server, KindnessWorldData worldData) {
        double threshold = ServerConfig.MANIFEST_SIN_THRESHOLD.get();
        LivingEntity worstTarget = null;
        double highestSin = threshold - 0.001;

        for (ServerLevel level : server.getAllLevels()) {
            for (Entity e : level.getAllEntities()) {
                if (e instanceof LivingEntity living && living.isAlive() && !living.isRemoved()
                        && !SinScoreTracker.isExemptEntity(living)) {
                    boolean alreadyInfected = KindnessCapabilityProvider.get(living).map(IKindnessCapability::isInfected).orElse(false);
                    if (alreadyInfected) {
                        continue;
                    }
                    if (living instanceof Player && !SinScoreTracker.meetsPlayerInfectionThreshold(living)) {
                        continue;
                    }
                    double score = SinScoreTracker.getSinScore(living);
                    if (score > highestSin) {
                        highestSin = score;
                        worstTarget = living;
                    }
                }
            }
        }

        if (worstTarget != null && worstTarget.level() instanceof ServerLevel targetLevel) {
            BlockPos spawnPos = findSafeManifestPos(targetLevel, worstTarget.blockPosition());
            KindnessSwordEntity sword = new KindnessSwordEntity(ModEntities.KINDNESS_SWORD.get(), targetLevel);
            sword.setPos(spawnPos.getX() + 0.5, spawnPos.getY() + 1.0, spawnPos.getZ() + 0.5);
            sword.setBeamTicks(40);
            targetLevel.addFreshEntity(sword);
            worldData.setActiveOnGround(sword.getUUID(), targetLevel.dimension().location().toString(), spawnPos);
            targetLevel.playSound(null, spawnPos, SoundEvents.BEACON_POWER_SELECT, SoundSource.AMBIENT, 1.2f, 1.3f);
        }
    }

    private static BlockPos findSafeManifestPos(ServerLevel level, BlockPos around) {
        for (int attempt = 0; attempt < 10; attempt++) {
            double angle = level.random.nextDouble() * Math.PI * 2.0;
            double dist = 3.0 + level.random.nextDouble() * 3.0;
            int x = around.getX() + (int) Math.round(Math.cos(angle) * dist);
            int z = around.getZ() + (int) Math.round(Math.sin(angle) * dist);
            int y = around.getY();
            BlockPos candidate = new BlockPos(x, y, z);
            if (level.isEmptyBlock(candidate) && level.isEmptyBlock(candidate.above())) {
                return candidate;
            }
            int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos surface = new BlockPos(x, surfaceY, z);
            if (Math.abs(surfaceY - around.getY()) <= 8) {
                return surface;
            }
        }
        return around.above(2);
    }

    @Nullable
    private static LivingEntity findLivingAcrossLevels(MinecraftServer server, UUID uuid) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity e = level.getEntity(uuid);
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
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        IKindnessCapability cap = KindnessCapabilityProvider.get(entity).orElse(null);
        if (cap == null) {
            return;
        }
        if (entity instanceof Player player && (player.tickCount + player.getId()) % 1200 == 0 && cap.getSinScoreBonus() > 0) {
            cap.setSinScoreBonus(Math.max(0.0, cap.getSinScoreBonus() - 2.0));
            KindnessCapabilityProvider.syncToPersistentData(player, cap);
            syncEntity(player);
        }

        if (cap.isInfected() || cap.isSwordHost()) {
            KindnessStageHandler.tickInfectedEntity(level, entity, cap);
        }

        if (entity instanceof Player player && cap.isSwordHost() && (player.tickCount % 20 == 0)) {
            if (player.containerMenu != null && player.containerMenu != player.inventoryMenu) {
                boolean movedOut = false;
                for (Slot slot : player.containerMenu.slots) {
                    if (slot.container != player.getInventory() && slot.getItem().getItem() instanceof KindnessSwordItem) {
                        slot.set(ItemStack.EMPTY);
                        movedOut = true;
                    }
                }
                if (movedOut) {
                    player.containerMenu.broadcastChanges();
                    if (player instanceof ServerPlayer sp) {
                        ModNetwork.sendToPlayer(sp, new MonologueToastPacket(
                                "message." + AboveTheMemeMod.MOD_ID + ".kindness.cannot_store"));
                    }
                }
            }
            ensureSwordInPlayerInventory(player);
        }

        if (entity instanceof ServerPlayer sp) {
            if (ServerConfig.UNIQUE_WORLD_SWORD.get() && (sp.tickCount + sp.getId()) % 40 == 0) {
                reconcilePlayerHostState(level, sp, KindnessWorldData.get(level.getServer()));
                if (!sp.isCreative()) {
                    enforceUniqueSwordForPlayer(level, sp);
                }
            }
        }
    }

    private static void reconcilePlayerHostState(ServerLevel level, ServerPlayer player, KindnessWorldData worldData) {
        IKindnessCapability cap = KindnessCapabilityProvider.get(player).orElse(null);
        if (cap == null || !cap.isSwordHost()) {
            return;
        }
        KindnessWorldData.SwordState state = worldData.getState();
        UUID holderUuid = worldData.getHostEntityUuid();
        boolean staleHost = state == KindnessWorldData.SwordState.CONTAINED
                || (ServerConfig.UNIQUE_WORLD_SWORD.get()
                && ((state != KindnessWorldData.SwordState.BOUND_TO_ENTITY && state != KindnessWorldData.SwordState.HELD_BY_PLAYER)
                || holderUuid == null || !player.getUUID().equals(holderUuid)));
        if (staleHost) {
            unbindFromHost(player);
        }
    }

    private static void enforceUniqueSwordForPlayer(ServerLevel level, ServerPlayer player) {
        KindnessWorldData worldData = KindnessWorldData.get(level.getServer());
        reconcilePlayerHostState(level, player, worldData);
        int swordStacks = 0;
        if (player.containerMenu != null && player.containerMenu.getCarried().getItem() instanceof KindnessSwordItem) {
            swordStacks++;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).getItem() instanceof KindnessSwordItem) {
                swordStacks++;
            }
        }
        if (swordStacks <= 0) {
            return;
        }

        KindnessWorldData.SwordState state = worldData.getState();
        UUID holderUuid = worldData.getHostEntityUuid();
        boolean activeGroundExists = state == KindnessWorldData.SwordState.ACTIVE_ON_GROUND
                && findWorldSwordEntity(level.getServer(), worldData.getSwordEntityUuid()) != null;
        boolean heldByOtherAliveHolder = state == KindnessWorldData.SwordState.HELD_BY_PLAYER
                && holderUuid != null && !player.getUUID().equals(holderUuid)
                && findLivingAcrossLevels(level.getServer(), holderUuid) instanceof Player otherPlayer
                && hasSwordInInventory(otherPlayer);
        boolean unauthorized = state == KindnessWorldData.SwordState.CONTAINED
                || activeGroundExists
                || (state == KindnessWorldData.SwordState.BOUND_TO_ENTITY && holderUuid != null && !player.getUUID().equals(holderUuid))
                || heldByOtherAliveHolder;

        if (unauthorized) {
            removeSwordFromPlayerInventory(player);
            level.sendParticles(ParticleTypes.CHERRY_LEAVES, player.getX(), player.getY() + 1.0, player.getZ(),
                    10, 0.35, 0.35, 0.35, 0.04);
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.5f);
            player.displayClientMessage(Component.translatable(
                    "message." + AboveTheMemeMod.MOD_ID + ".kindness.unique_collapse").withStyle(ChatFormatting.GOLD), true);
            return;
        }

        if (state == KindnessWorldData.SwordState.DORMANT
                || (state == KindnessWorldData.SwordState.HELD_BY_PLAYER && !player.getUUID().equals(holderUuid))) {
            worldData.setHeldByPlayer(player.getUUID(), level.dimension().location().toString());
        }

        if (swordStacks > 1) {
            boolean keptOne = false;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                if (player.getInventory().getItem(i).getItem() instanceof KindnessSwordItem) {
                    if (!keptOne) {
                        keptOne = true;
                    } else {
                        player.getInventory().setItem(i, afterSwordRemoval(player.getInventory().getItem(i)));
                    }
                }
            }
            if (keptOne && player.containerMenu != null && player.containerMenu.getCarried().getItem() instanceof KindnessSwordItem) {
                player.containerMenu.setCarried(afterSwordRemoval(player.containerMenu.getCarried()));
                player.containerMenu.broadcastChanges();
            }
            level.sendParticles(ParticleTypes.CHERRY_LEAVES, player.getX(), player.getY() + 1.0, player.getZ(),
                    8, 0.3, 0.3, 0.3, 0.03);
            player.displayClientMessage(Component.translatable(
                    "message." + AboveTheMemeMod.MOD_ID + ".kindness.unique_collapse").withStyle(ChatFormatting.GOLD), true);
        }
    }

    @SubscribeEvent
    public static void onItemToss(ItemTossEvent event) {
        if (event.getPlayer().level().isClientSide) {
            return;
        }
        ItemStack tossed = event.getEntity().getItem();
        if (tossed.getItem() instanceof KindnessSwordItem && isBoundBySword(event.getPlayer())) {
            event.setCanceled(true);
            if (ConceptBladeAttachment.isAttached(tossed)) {
                ConceptBladeAttachment.returnKeptItem(event.getPlayer(), tossed);
            } else {
                ensureSwordInPlayerInventory(event.getPlayer());
            }
            if (event.getPlayer() instanceof ServerPlayer sp) {
                ModNetwork.sendToPlayer(sp, new MonologueToastPacket("message." + AboveTheMemeMod.MOD_ID + ".kindness.cannot_drop"));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof Player player && isBoundBySword(player)) {
            Iterator<ItemEntity> it = event.getDrops().iterator();
            while (it.hasNext()) {
                ItemStack sword = it.next().getItem();
                if (sword.getItem() instanceof KindnessSwordItem && !ConceptBladeAttachment.isAttached(sword)) {
                    it.remove();
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            KindnessCapabilityProvider.get(sp).ifPresent(cap -> {
                if (cap.isSwordHost()) {
                    ensureSwordInPlayerInventory(sp);
                }
            });
            syncEntity(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl) {
            reconcilePlayerHostState(sl, sp, KindnessWorldData.get(sl.getServer()));
            syncEntity(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncEntity(sp);
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer sp
                && event.getTarget() instanceof LivingEntity living && !living.level().isClientSide) {
            KindnessCapabilityProvider.get(living).ifPresent(cap -> {
                if (cap.isInfected() || cap.isSwordHost()) {
                    ModNetwork.sendToPlayer(sp,
                            new SyncKindnessPacket(living.getId(), cap.serializeNBT()));
                }
            });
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
        IKindnessCapability cap = KindnessCapabilityProvider.get(entity).orElse(null);
        if (entity instanceof Player && event.getSource().typeHolder().unwrapKey()
                .map(k -> k.equals(ModDamageTypes.OVER_KINDNESS)).orElse(false)) {
            KindnessStageHandler.clearAscensionState(entity);
            if (cap != null) {
                cap.setAllowOverKindnessDeath(false);
                cap.setAscendedOnce(true);
                KindnessCapabilityProvider.syncToPersistentData(entity, cap);
                syncEntity(entity);
            }
        }
        if (cap != null && cap.isSwordHost() && !(entity instanceof Player)) {
            KindnessWorldData worldData = KindnessWorldData.get(level.getServer());
            if (entity.getUUID().equals(worldData.getHostEntityUuid())) {
                unbindFromHost(entity);
                worldData.setDormant();
            }
        }
    }

    @SubscribeEvent
    public static void onServerChat(ServerChatEvent event) {
        if (!ServerConfig.ENABLE_CHAT_MEME_POLLUTION.get()) {
            return;
        }
        ServerPlayer sp = event.getPlayer();
        IKindnessCapability cap = KindnessCapabilityProvider.get(sp).orElse(null);
        if (cap == null || (!cap.isInfected() && !cap.isSwordHost()) || cap.getStage() < 2) {
            return;
        }
        float chance = cap.getStage() >= 3 ? 0.75f : 0.35f;
        if (sp.getRandom().nextFloat() >= chance) {
            return;
        }
        int idx = sp.getRandom().nextInt(4);
        Component note = Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".kindness.chat_note." + idx)
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC);
        event.setMessage(event.getMessage().copy().append(Component.literal(" ")).append(note));
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide || !ServerConfig.ALLOW_BOSS_PEACEFUL_FAREWELL.get()
                || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator() || !player.isShiftKeyDown()) {
            return;
        }
        LivingEntity target = EntityUtils.unwrapLiving(event.getTarget());
        if (target == null || target instanceof Player || !(target.level() instanceof ServerLevel level)) {
            return;
        }
        if (target instanceof net.minecraft.world.entity.OwnableEntity own
                && own.getOwnerUUID() != null && !own.getOwnerUUID().equals(player.getUUID())) {
            return;
        }
        KindnessCapabilityProvider.get(target).ifPresent(cap -> {
            if (cap.isInfected() && cap.getStage() >= 3 && cap.getDevotionDropsLeft() <= 0) {
                event.setCanceled(true);
                cap.setAllowOverKindnessDeath(true);
                // Trigger kill credit attributed to player while displaying peaceful departure
                target.setLastHurtByPlayer(player);
                target.hurt(com.abovethememe.registry.ModDamageTypes.overKindness(level), Float.MAX_VALUE);
                if (target.isAlive()) {
                    target.setHealth(0.0f);
                    target.die(com.abovethememe.registry.ModDamageTypes.overKindness(level));
                }
                level.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + 1.0, target.getZ(), 50, 0.9, 1.0, 0.9, 0.1);
                level.playSound(null, target.blockPosition(), SoundEvents.ALLAY_DEATH, SoundSource.NEUTRAL, 1.0f, 1.2f);
                ModNetwork.sendToPlayer(player, new MonologueToastPacket("message." + AboveTheMemeMod.MOD_ID + ".kindness.peaceful_farewell"));
            }
        });
    }

    @SubscribeEvent
    public static void onLivingConversionPost(LivingConversionEvent.Post event) {
        LivingEntity oldEnt = event.getEntity();
        LivingEntity outcome = event.getOutcome();
        if (!(oldEnt.level() instanceof ServerLevel level) || outcome == null || !outcome.isAlive()) {
            return;
        }
        IKindnessCapability oldCap = KindnessCapabilityProvider.get(oldEnt).orElse(null);
        if (oldCap == null || (!oldCap.isInfected() && !oldCap.isSwordHost() && !oldCap.isFullyTransformed())) {
            return;
        }
        KindnessCapabilityProvider.get(outcome).ifPresent(newCap -> {
            newCap.copyFrom(oldCap);
            KindnessCapabilityProvider.syncToPersistentData(outcome, newCap);
            if (newCap.isSwordHost()) {
                KindnessWorldData worldData = KindnessWorldData.get(level.getServer());
                if (oldEnt.getUUID().equals(worldData.getHostEntityUuid())) {
                    worldData.setBoundToEntity(outcome.getUUID(), worldData.getSwordEntityUuid(),
                            level.dimension().location().toString(), false, outcome.blockPosition());
                }
            }
            if ((newCap.isInfected() || newCap.isSwordHost()) && outcome instanceof Mob mob) {
                mob.setTarget(null);
                UniversalAiController.ensureGoalsInjected(mob);
            }
            oldCap.setSwordHost(false);
            syncEntity(outcome);
        });
    }

    @SubscribeEvent
    public static void onKindnessSwordItemExpire(ItemExpireEvent event) {
        ItemEntity ent = event.getEntity();
        if (ent.level() instanceof ServerLevel sl && ent.getItem().getItem() instanceof KindnessSwordItem) {
            KindnessWorldData wd = KindnessWorldData.get(sl.getServer());
            if (wd.getState() == KindnessWorldData.SwordState.HELD_BY_PLAYER) {
                wd.setDormant();
            }
        }
    }

    @SubscribeEvent
    public static void onKindnessSwordItemLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel sl
                && event.getEntity() instanceof ItemEntity ent
                && ent.getItem().getItem() instanceof KindnessSwordItem
                && ent.getRemovalReason() == Entity.RemovalReason.KILLED) {
            KindnessWorldData wd = KindnessWorldData.get(sl.getServer());
            if (wd.getState() == KindnessWorldData.SwordState.HELD_BY_PLAYER) {
                wd.setDormant();
            }
        }
    }
}
