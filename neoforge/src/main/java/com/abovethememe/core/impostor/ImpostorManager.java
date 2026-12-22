package com.abovethememe.core.impostor;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.mimicry.IMimicryCapability;
import com.abovethememe.capability.mimicry.MimicryCapabilityEvents;
import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import com.abovethememe.core.conceptknife.BladeRules;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.network.ImpostorFakeUiPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.registry.ModDamageTypes;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModItems;
import com.abovethememe.world.ImpostorWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MEME-007 [OOB-Impostor] central server orchestrator.
 * Manages mimic wave spawning, shell conversion, nocturnal synchronized stares,
 * cognitive assimilation stages 1-4, fourth-wall fake UI pulses, and zero-Boss-fight pure-rule containment.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class ImpostorManager {

    private static final int CHAT_HISTORY_LIMIT = 15;
    private static final Map<UUID, Deque<String>> PLAYER_CHAT_HISTORY = new ConcurrentHashMap<>();

    public enum PlayerActivityKind {
        MINING,
        BUILDING,
        FARMING
    }

    public record RecentPlayerActivity(PlayerActivityKind kind, long tick, BlockPos pos) {}

    private static final Map<UUID, RecentPlayerActivity> RECENT_ACTIVITIES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Set<UUID>> ACTIVE_IMPOSTORS_BY_DIM = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Set<UUID>> ACTIVE_SHELLS_BY_DIM = new ConcurrentHashMap<>();

    private static final String[] SLEEP_TAMPER_LINES = {
            "你现在不能休息，外面有人在看你",
            "你现在不能休息，门没关",
            "你现在不能休息，羊圈里多了一只"
    };

    private static final String[] CONTEXT_SHORT_LINES = {
            "你家门没关",
            "别往那边挖",
            "你刚才怎么不理我",
            "？",
            "等等"
    };

    private static final String[] DISLOCATION_LINES = {
            "我就在你后面啊",
            "刚刚是不是你开我箱子",
            "你站在树旁边不动干嘛",
            "你那边怎么黑了"
    };

    private static long fakeUiCooldownTick = 0L;
    private static long shellCheckCooldownTick = 0L;
    private static long wallPrankCooldownTick = 0L;
    private static long silentViolateCooldownTick = 0L;
    private static final java.util.Set<UUID> FROZEN_SHELL_IDS = ConcurrentHashMap.newKeySet();
    @Nullable
    private static PendingEchoRepeat pendingEchoRepeat = null;

    private record PendingEchoRepeat(long fireTick, String actorName, String message, List<UUID> recipients) {}

    @net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.MOD)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void onCreateAttributes(EntityAttributeCreationEvent event) {
            event.put(ModEntities.INK_FIGURE.get(),net.minecraft.world.entity.Mob.createMobAttributes().build());
            event.put(ModEntities.IMPOSTOR.get(), ImpostorEntity.createAttributes().build());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        fakeUiCooldownTick = 0L;
        shellCheckCooldownTick = 0L;
        wallPrankCooldownTick = 0L;
        silentViolateCooldownTick = 0L;
        FROZEN_SHELL_IDS.clear();
        ImpostorMemory.clear();
        ACTIVE_IMPOSTORS_BY_DIM.clear();
        ACTIVE_SHELLS_BY_DIM.clear();
        RECENT_ACTIVITIES.clear();
        pendingEchoRepeat = null;
        PLAYER_CHAT_HISTORY.clear();
    }

    public static void trackImpostor(@Nullable ResourceKey<Level> dim, @Nullable UUID id) {
        trackImpostor(dim != null ? dim.location() : null, id);
    }

    public static void trackImpostor(@Nullable ResourceLocation dimId, @Nullable UUID id) {
        if (dimId != null && id != null) {
            ACTIVE_IMPOSTORS_BY_DIM.computeIfAbsent(dimId, k -> ConcurrentHashMap.newKeySet()).add(id);
        }
    }

    public static void untrackImpostor(@Nullable ResourceKey<Level> dim, @Nullable UUID id) {
        untrackImpostor(dim != null ? dim.location() : null, id);
    }

    public static void untrackImpostor(@Nullable ResourceLocation dimId, @Nullable UUID id) {
        if (dimId != null && id != null) {
            Set<UUID> set = ACTIVE_IMPOSTORS_BY_DIM.get(dimId);
            if (set != null) {
                set.remove(id);
            }
        }
    }

    public static boolean isTrackedImpostor(@Nullable ResourceKey<Level> dim, @Nullable UUID id) {
        return isTrackedImpostor(dim != null ? dim.location() : null, id);
    }

    public static boolean isTrackedImpostor(@Nullable ResourceLocation dimId, @Nullable UUID id) {
        if (dimId == null || id == null) {
            return false;
        }
        Set<UUID> set = ACTIVE_IMPOSTORS_BY_DIM.get(dimId);
        return set != null && set.contains(id);
    }

    public static void trackShell(@Nullable ResourceKey<Level> dim, @Nullable UUID id) {
        trackShell(dim != null ? dim.location() : null, id);
    }

    public static void trackShell(@Nullable ResourceLocation dimId, @Nullable UUID id) {
        if (dimId != null && id != null) {
            ACTIVE_SHELLS_BY_DIM.computeIfAbsent(dimId, k -> ConcurrentHashMap.newKeySet()).add(id);
        }
    }

    public static void untrackShell(@Nullable ResourceKey<Level> dim, @Nullable UUID id) {
        untrackShell(dim != null ? dim.location() : null, id);
    }

    public static void untrackShell(@Nullable ResourceLocation dimId, @Nullable UUID id) {
        if (dimId != null && id != null) {
            Set<UUID> set = ACTIVE_SHELLS_BY_DIM.get(dimId);
            if (set != null) {
                set.remove(id);
            }
        }
    }

    public static void clearPlayerActivity(@Nullable UUID playerUuid) {
        if (playerUuid != null) {
            RECENT_ACTIVITIES.remove(playerUuid);
        }
    }

    public static void recordPlayerActivity(@Nullable UUID playerUuid, PlayerActivityKind kind,
                                            long gameTick, @Nullable BlockPos pos) {
        if (playerUuid == null || kind == null) {
            return;
        }
        RECENT_ACTIVITIES.put(playerUuid, new RecentPlayerActivity(
                kind, gameTick, pos != null ? pos.immutable() : BlockPos.ZERO));
    }

    @Nullable
    public static RecentPlayerActivity getRecentActivity(@Nullable UUID playerUuid) {
        return playerUuid != null ? RECENT_ACTIVITIES.get(playerUuid) : null;
    }

    @Nullable
    public static RecentPlayerActivity getRecentActivity(@Nullable UUID playerUuid, long nowTick, long maxAgeTicks) {
        RecentPlayerActivity rec = getRecentActivity(playerUuid);
        if (rec == null || (nowTick - rec.tick()) > maxAgeTicks) {
            return null;
        }
        return rec;
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        ResourceKey<Level> dim = event.getLevel().dimension();
        Entity entity = event.getEntity();
        if (entity instanceof ImpostorEntity imp) {
            if (ImpostorMemory.enabled() && !imp.isExposed() && event.getLevel() instanceof ServerLevel sl
                    && (hasDouble(sl.getServer(),imp.getMimicProfileUuid(),imp)
                        || (event.loadedFromDisk() && DoubleEncounter.unsafeReturn(sl,imp)))) {
                String cover = imp.pickNaturalMobDisguise(sl,imp.blockPosition());
                imp.setMobDisguise(cover,cover);
                imp.setDecoyLure(false);
            }
            trackImpostor(dim, imp.getUUID());
        } else if (entity instanceof LivingEntity living) {
            MimicryCapabilityProvider.get(living).ifPresent(cap -> {
                if (cap.isShell()) {
                    trackShell(dim, living.getUUID());
                }
            });
        }
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        ResourceKey<Level> dim = event.getLevel().dimension();
        UUID id = event.getEntity().getUUID();
        if (event.getEntity() instanceof ImpostorEntity imp) ImpostorCourier.release(imp);
        untrackImpostor(dim, id);
        untrackShell(dim, id);
        boolean stillTrackedElsewhere = false;
        for (Set<UUID> shellSet : ACTIVE_SHELLS_BY_DIM.values()) {
            if (shellSet.contains(id)) {
                stillTrackedElsewhere = true;
                break;
            }
        }
        if (!stillTrackedElsewhere) {
            FROZEN_SHELL_IDS.remove(id);
        }
    }

    private static void work(ServerPlayer player, PlayerActivityKind kind, BlockPos at) {
        recordPlayerActivity(player.getUUID(),kind,player.serverLevel().getGameTime(),at);
        if (ServerConfig.ENABLE_IMPOSTOR_ANOMALY.get() && !ImpostorWorldData.get(player.serverLevel().getServer()).isContained())
            ImpostorMemory.observeWork(player,kind,at);
    }

    @SubscribeEvent
    public static void onBlockBreakActivity(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer sp)
                || sp instanceof net.neoforged.neoforge.common.util.FakePlayer
                || sp.level().isClientSide) {
            return;
        }
        BlockState st = event.getState();
        if (st.getBlock() instanceof CropBlock || st.is(Blocks.FARMLAND) || st.is(Blocks.WHEAT)
                || st.is(Blocks.MELON) || st.is(Blocks.PUMPKIN)) {
            work(sp, PlayerActivityKind.FARMING, event.getPos());
        } else if (st.is(BlockTags.BASE_STONE_OVERWORLD) || st.is(Tags.Blocks.ORES)
                || st.is(Blocks.DEEPSLATE) || st.is(Blocks.STONE) || st.is(Blocks.COBBLESTONE)
                || st.is(Blocks.NETHERRACK) || sp.getY() < 52.0) {
            work(sp, PlayerActivityKind.MINING, event.getPos());
        }
    }

    @SubscribeEvent
    public static void onBlockPlaceActivity(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)
                || sp instanceof net.neoforged.neoforge.common.util.FakePlayer
                || sp.level().isClientSide) {
            return;
        }
        work(sp, PlayerActivityKind.BUILDING, event.getPos());
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null) {
            DoorHabit.interrupt(event.getEntity().getUUID());
            PLAYER_CHAT_HISTORY.remove(event.getEntity().getUUID());
            RECENT_ACTIVITIES.remove(event.getEntity().getUUID());
        }
    }

    public static final String TAG_WATERING_CAN_MELTED = "abovethememe:melted_impostors";
    public static final int WATERING_CAN_MELT_TARGET = 5;

    public static int computeNextWateringMeltCount(int currentCount) {
        return Mth.clamp(Math.max(0, currentCount) + 1, 1, WATERING_CAN_MELT_TARGET);
    }

    public static int clampVillagerVariant(int variant) {
        return Mth.clamp(variant, 0, 6);
    }

    public static float[] resolveDisguiseSize(@Nullable String kind, boolean exposed, boolean crouching) {
        if (exposed) {
            return new float[]{0.6f, 1.85f};
        }
        String k = kind != null ? kind : "minecraft:villager";
        if (k.contains("sheep")) {
            return new float[]{0.9f, 1.3f};
        }
        if (k.contains("cow")) {
            return new float[]{0.9f, 1.4f};
        }
        if (k.contains("pig")) {
            return new float[]{0.9f, 0.9f};
        }
        if (k.contains("wolf")) {
            return new float[]{0.6f, 0.85f};
        }
        if (k.contains("cat")) {
            return new float[]{0.6f, 0.7f};
        }
        if (k.contains("iron_golem")) {
            return new float[]{1.4f, 2.7f};
        }
        if ("minecraft:player".equals(k)) {
            return crouching ? new float[]{0.6f, 1.5f} : new float[]{0.6f, 1.8f};
        }
        if (k.contains("villager") || k.contains("wandering_trader")) {
            return new float[]{0.6f, 1.95f};
        }
        return new float[]{0.6f, 1.8f};
    }

    public static double resolveDisguiseMaxHealth(@Nullable String kind, boolean exposed) {
        if (exposed) {
            return 30.0;
        }
        String k = kind != null ? kind : "minecraft:villager";
        if (k.contains("sheep") || k.contains("wolf")) {
            return 8.0;
        }
        if (k.contains("cow") || k.contains("pig") || k.contains("cat")) {
            return 10.0;
        }
        if (k.contains("iron_golem")) {
            return 100.0;
        }
        return 20.0;
    }

    public static void recordPlayerChatForEcho(@Nullable UUID playerId, @Nullable String rawText) {
        if (playerId == null || rawText == null) {
            return;
        }
        String trimmed = rawText.trim();
        if (trimmed.isEmpty() || trimmed.length() > 48 || trimmed.startsWith("/")) {
            return;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.contains("伪人") || lower.contains("假的") || lower.contains("impostor")) {
            return;
        }
        Deque<String> queue = PLAYER_CHAT_HISTORY.computeIfAbsent(playerId, k -> new ArrayDeque<>());
        synchronized (queue) {
            if (queue.size() >= CHAT_HISTORY_LIMIT) {
                queue.removeFirst();
            }
            queue.addLast(trimmed);
        }
    }

    public static int getRecordedChatCount(@Nullable UUID playerId) {
        if (playerId == null) {
            return 0;
        }
        Deque<String> queue = PLAYER_CHAT_HISTORY.get(playerId);
        if (queue == null) {
            return 0;
        }
        synchronized (queue) {
            return queue.size();
        }
    }

    public static void clearChatHistoryForTest() {
        PLAYER_CHAT_HISTORY.clear();
    }

    @SubscribeEvent
    public static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server == null || !ServerConfig.SPEC.isLoaded()) {
            return;
        }
        ServerLevel overworld = server.overworld();
        if (overworld == null) {
            return;
        }
        long gameTick = overworld.getGameTime();
        ImpostorWorldData data = ImpostorWorldData.get(server);
        boolean enabled = ServerConfig.ENABLE_IMPOSTOR_ANOMALY.get();

        if (!enabled || data.isContained()) {
            if (data.isSilentAnchorActive()) {
                data.clearSilentAnchor();
                broadcastFakeUiClear(server);
            }
            // Tick assimilation effects for already Stage-2..4 afflicted players even after containment
            if (gameTick % 20 == 0) {
                for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                    tickPlayerAssimilationConsequences(sp, gameTick);
                }
            }
            return;
        }

        if (ImpostorMemory.enabled() && server.getPlayerCount()>1
                && (!ACTIVE_IMPOSTORS_BY_DIM.isEmpty() || !ACTIVE_SHELLS_BY_DIM.isEmpty())) {
            for (var player : server.getPlayerList().getPlayers()) DoorHabit.observe(player);
        }

        // Autonomous infiltration wave scheduling (suppressed whenever any player carries Abyssal Soil)
        if (anyPlayerCarryingAbyssalSoil(server)) {
            if (data.getNextWaveTick() <= 0L || gameTick >= data.getNextWaveTick()) {
                scheduleNextWave(server, data, gameTick);
            }
        } else if (data.getNextWaveTick() <= 0L) {
            scheduleNextWave(server, data, gameTick);
        } else if (gameTick >= data.getNextWaveTick()) {
            List<ServerPlayer> candidates = new ArrayList<>();
            for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                if (sp.isAlive() && !sp.isSpectator() && !sp.isCreative()
                        && sp.level().dimension() == Level.OVERWORLD) {
                    candidates.add(sp);
                }
            }
            if (!candidates.isEmpty()) {
                List<ServerPlayer> separated = new ArrayList<>();
                for (ServerPlayer sp : candidates) {
                    if (!findAbsentTeammates(sp.serverLevel(), sp.position(), sp.getUUID(), 32.0).isEmpty()) {
                        separated.add(sp);
                    }
                }
                if (!separated.isEmpty()) {
                    // When teammates split up, spawn an absent-teammate mimic wave near each separated player (up to 2)
                    java.util.Collections.shuffle(separated);
                    int waveTargets = Math.min(2, separated.size());
                    for (int w = 0; w < waveTargets; w++) {
                        ServerPlayer t = separated.get(w);
                        spawnImpostorWaveNear(t.serverLevel(), t, 1 + overworld.random.nextInt(2));
                    }
                } else {
                    ServerPlayer target = candidates.get(overworld.random.nextInt(candidates.size()));
                    spawnImpostorWaveNear(target.serverLevel(), target, 2 + overworld.random.nextInt(2));
                }
            }
            scheduleNextWave(server, data, gameTick);
        }

        // Tick village shells, synchronized night stare, and soul lantern exposure
        if (gameTick >= shellCheckCooldownTick) {
            shellCheckCooldownTick = gameTick + 10L;
            tickShellsAndSoulExposure(server, data);
        }
        if (!FROZEN_SHELL_IDS.isEmpty()) {
            tickFrozenShellsEveryTick(server, gameTick);
        }

        // Tick Path 1 Rule-Horror Silent Containment Anchor
        if (data.isSilentAnchorActive()) {
            tickSilentAnchor(server, data);
        }

        // Player assimilation stages 1-4 feedback & delayed echo footsteps
        if (gameTick % 20 == 0) {
            for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                tickPlayerAssimilationConsequences(sp, gameTick);
                tickDelayedEchoFootsteps(sp, gameTick);
            }
        }

        // Subtle vanilla sound prank behind solid walls
        if (gameTick >= wallPrankCooldownTick) {
            wallPrankCooldownTick = gameTick + 420L + overworld.random.nextInt(400);
            tickWallSoundPrank(server);
        }

        // Delayed verbatim repeat of echoed teammate line
        if (pendingEchoRepeat != null && gameTick >= pendingEchoRepeat.fireTick()) {
            PendingEchoRepeat rep = pendingEchoRepeat;
            pendingEchoRepeat = null;
            ImpostorFakeUiPacket pkt = new ImpostorFakeUiPacket(
                    ImpostorFakeUiPacket.Kind.FAKE_CHAT, rep.actorName(), rep.message(), 0);
            for (UUID rid : rep.recipients()) {
                ServerPlayer rp = server.getPlayerList().getPlayer(rid);
                if (rp != null && rp.isAlive()) {
                    ModNetwork.sendToPlayer(rp, pkt);
                }
            }
        }

        // Fourth-wall UI pulses (rate-limited, safe)
        if (ServerConfig.IMPOSTOR_ENABLE_FAKE_UI.get() && gameTick >= fakeUiCooldownTick) {
            fakeUiCooldownTick = gameTick + 700L + overworld.random.nextInt(500);
            dispatchFourthWallPulse(server, gameTick);
        }
    }

    private static void tickDelayedEchoFootsteps(ServerPlayer sp, long gameTick) {
        double dx = sp.getX() - sp.xOld;
        double dz = sp.getZ() - sp.zOld;
        if (!sp.isAlive() || sp.isSpectator() || (dx * dx + dz * dz) < 0.008) {
            return;
        }
        ServerLevel sl = sp.serverLevel();
        boolean darkOrDim = sl.isNight() || sl.getMaxLocalRawBrightness(sp.blockPosition()) <= 6;
        float progress = MimicryCapabilityProvider.get(sp).map(IMimicryCapability::getProgress).orElse(0.0f);
        if (!darkOrDim && progress < 15.0f) {
            return;
        }
        List<LivingEntity> near = collectActiveSwarmWithin(sl, sp.position(), 24.0);
        if (near.isEmpty()) {
            return;
        }
        if (gameTick % 80 == 0 && sl.random.nextFloat() < 0.25f) {
            Vec3 look = sp.getLookAngle();
            BlockPos behind = BlockPos.containing(sp.getX() - look.x * 2.5, sp.getY() - 0.5, sp.getZ() - look.z * 2.5);
            if (sl.isLoaded(behind)) {
                var stepSnd = sl.getBlockState(behind).getSoundType().getStepSound();
                sl.playSound(null, behind, stepSnd, SoundSource.HOSTILE, 0.32f, 0.90f);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerSleepInBed(CanPlayerSleepEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        ServerLevel sl = sp.serverLevel();
        ImpostorWorldData data = ImpostorWorldData.get(sl.getServer());
        if (data.isContained()) {
            return;
        }
        List<LivingEntity> near = collectActiveSwarmWithin(sl, sp.position(), 32.0);
        if (!near.isEmpty() && sl.random.nextFloat() < 0.55f) {
            event.setProblem(Player.BedSleepingProblem.NOT_SAFE);
            String msg = SLEEP_TAMPER_LINES[sl.random.nextInt(SLEEP_TAMPER_LINES.length)];
            sp.displayClientMessage(Component.literal(msg).withStyle(ChatFormatting.WHITE), true);
        }
    }

    private static void scheduleNextWave(MinecraftServer server, ImpostorWorldData data, long nowTick) {
        int minSec = ServerConfig.IMPOSTOR_MIN_INTERVAL_SECONDS.get();
        int maxSec = Math.max(minSec, ServerConfig.IMPOSTOR_MAX_INTERVAL_SECONDS.get());
        int delayTicks = (minSec + (maxSec > minSec ? server.overworld().random.nextInt(maxSec - minSec + 1) : 0)) * 20;
        data.setNextWaveTick(nowTick + delayTicks);
    }

    public static int countActiveImpostors(MinecraftServer server) {
        int count = 0;
        for (ServerLevel sl : server.getAllLevels()) {
            Set<UUID> dimSet = ACTIVE_IMPOSTORS_BY_DIM.get(sl.dimension().location());
            if (dimSet == null || dimSet.isEmpty()) {
                continue;
            }
            Iterator<UUID> it = dimSet.iterator();
            while (it.hasNext()) {
                UUID id = it.next();
                Entity e = sl.getEntity(id);
                if (e instanceof ImpostorEntity imp && imp.isAlive() && !imp.isMelting()) {
                    count++;
                } else {
                    it.remove();
                }
            }
        }
        return count;
    }

    // Use loaded entity ids, including other dimensions. Chunk re-entry also goes through this check.
    public static boolean hasDouble(MinecraftServer server, UUID profile, ImpostorEntity except) {
        if (profile == null) return false;
        for (ServerLevel level : server.getAllLevels()) {
            var ids = ACTIVE_IMPOSTORS_BY_DIM.get(level.dimension().location());
            if (ids == null) continue;
            for (UUID id : ids) {
                if (except != null && id.equals(except.getUUID())) continue;
                if (level.getEntity(id) instanceof ImpostorEntity other && other.isAlive()
                        && !other.isMelting() && profile.equals(other.getMimicProfileUuid())) return true;
            }
        }
        return false;
    }

    public static ServerPlayer chooseIdentity(ServerLevel sl,List<ServerPlayer> absent) {
        var choices = absent.stream().filter(p -> !hasDouble(sl.getServer(),p.getUUID(),null)).toList();
        if (choices.isEmpty()) return null;
        var known = choices.stream().filter(ImpostorMemory::recognized).toList();
        var pool = known.isEmpty() ? choices : known;
        return pool.get(sl.random.nextInt(pool.size()));
    }

    /** Filter at the actual landing site before giving preference to remembered outfits. */
    public static ServerPlayer chooseIdentity(ServerLevel sl,List<ServerPlayer> absent,Vec3 landing) {
        if (!ImpostorMemory.enabled()) return chooseIdentity(sl,absent);
        return chooseIdentity(sl,absent.stream().filter(p -> !DoubleEncounter.risk(sl,landing,p)).toList());
    }

    public static List<ServerPlayer> findAbsentTeammates(ServerLevel sl, Vec3 nearPos,
                                                         @Nullable UUID viewerUuid, double presenceRadius) {
        List<ServerPlayer> absent = new ArrayList<>();
        if (sl == null || sl.getServer() == null) {
            return absent;
        }
        double radiusSq = presenceRadius * presenceRadius;
        for (ServerPlayer candidate : sl.getServer().getPlayerList().getPlayers()) {
            if (!candidate.isAlive() || candidate.isSpectator()) {
                continue;
            }
            if (viewerUuid != null && candidate.getUUID().equals(viewerUuid)) {
                continue;
            }
            if (candidate.level() != sl || candidate.position().distanceToSqr(nearPos) > radiusSq) {
                absent.add(candidate);
            }
        }
        return absent;
    }

    public static List<ImpostorEntity> spawnImpostorWaveNear(ServerLevel sl, ServerPlayer anchorPlayer, int desiredCount) {
        List<ImpostorEntity> spawned = new ArrayList<>();
        if (sl == null || anchorPlayer == null) {
            return spawned;
        }
        ImpostorWorldData data = ImpostorWorldData.get(sl.getServer());
        data.setContained(false, 0);

        int maxWorld = ServerConfig.SPEC.isLoaded() ? ServerConfig.IMPOSTOR_MAX_ACTIVE_PER_WORLD.get() : 8;
        int current = countActiveImpostors(sl.getServer());
        int room = Math.max(0, maxWorld - current);
        int toSpawn = Math.min(desiredCount, Math.max(1, room));
        if (room <= 0) {
            return spawned;
        }

        String groupId = "wave_" + Long.toHexString(sl.getGameTime());
        List<ServerPlayer> absentTeammates = findAbsentTeammates(sl, anchorPlayer.position(), anchorPlayer.getUUID(), 32.0);

        for (int i = 0; i < toSpawn; i++) {
            Vec3 pos = pickUncannySpawnPos(sl, anchorPlayer, i == 0);

            ImpostorEntity imp = ModEntities.IMPOSTOR.get().create(sl);
            if (imp == null) {
                continue;
            }
            ServerPlayer mimicked = ImpostorMemory.enabled() ? (i == 0 ? chooseIdentity(sl,absentTeammates,pos) : null)
                    : !absentTeammates.isEmpty() && (i == 0 || sl.random.nextFloat() < 0.70f)
                    ? absentTeammates.get(sl.random.nextInt(absentTeammates.size())) : null;
            if (mimicked != null) {
                String fakeName = createConfusingName(mimicked.getGameProfile().getName(), true, sl.random.nextInt(3));
                imp.copyFullAppearanceFrom(mimicked, fakeName);
            } else {
                String natMob = imp.pickNaturalMobDisguise(sl, BlockPos.containing(pos));
                imp.setMobDisguise(natMob, natMob);
            }
            imp.setGroupId(groupId);
            ImpostorEntity.BehaviorMode[] modes = {
                    ImpostorEntity.BehaviorMode.STALK_PEEK,
                    ImpostorEntity.BehaviorMode.MIMIC_PLAYER,
                    ImpostorEntity.BehaviorMode.FAKE_AFK_DECOY
            };
            imp.setBehaviorMode(mimicked != null && ImpostorMemory.enabled()
                    ? ImpostorEntity.BehaviorMode.MIMIC_PLAYER : modes[i % modes.length]);
            imp.moveTo(pos.x, pos.y, pos.z, sl.random.nextFloat() * 360.0f, 0.0f);
            if (sl.addFreshEntity(imp)) {
                spawned.add(imp);
            }
        }

        // Convert up to config cap nearby village/pet entities into silent uncanny shells
        convertNearbyMobsToShells(sl, anchorPlayer.position(), groupId);
        return spawned;
    }

    private static String createConfusingName(String base, boolean multiplayer, int variant) {
        if (multiplayer || variant == 0) {
            return base;
        }
        if (variant == 1 && base.length() > 3) {
            return base + "_";
        }
        return base + " ";
    }

    public static void convertNearbyMobsToShells(ServerLevel sl, Vec3 center, String groupId) {
        int cap = ServerConfig.SPEC.isLoaded() ? ServerConfig.IMPOSTOR_MAX_SHELL_PER_VILLAGE.get() : 6;
        AABB box = new AABB(center, center).inflate(36.0);
        int currentShells = 0;
        List<Mob> candidates = new ArrayList<>();
        for (Mob mob : sl.getEntitiesOfClass(Mob.class, box)) {
            if (!mob.isAlive() || mob instanceof ImpostorEntity) {
                continue;
            }
            IMimicryCapability mCap = MimicryCapabilityProvider.get(mob).orElse(null);
            if (mCap != null && mCap.isShell()) {
                currentShells++;
            } else if (!mob.hasCustomName()
                    && !(mob instanceof net.minecraft.world.entity.TamableAnimal ta && ta.isTame())
                    && (mob instanceof Villager || mob instanceof IronGolem || mob instanceof Animal)) {
                candidates.add(mob);
            }
        }
        int room = Math.max(0, cap - currentShells);
        for (int i = 0; i < Math.min(room, Math.min(3, candidates.size())); i++) {
            Mob chosen = candidates.get(i);
            MimicryCapabilityProvider.get(chosen).ifPresent(mCap -> {
                mCap.setShell(true);
                mCap.setExposed(false);
                mCap.setMimicGroupId(groupId);
                mCap.setUncannyTiltDeg(0.0f);
                MimicryCapabilityEvents.syncToClient(chosen);
            });
        }
    }

    private static void tickShellsAndSoulExposure(MinecraftServer server, ImpostorWorldData data) {
        for (ServerLevel sl : server.getAllLevels()) {
            boolean spookyTime = sl.isNight() || sl.isThundering();
            long gameTick = sl.getGameTime();
            ResourceLocation dimId = sl.dimension().location();
            List<LivingEntity> tracked = new ArrayList<>();
            Set<UUID> impIds = ACTIVE_IMPOSTORS_BY_DIM.get(dimId);
            if (impIds != null && !impIds.isEmpty()) {
                Iterator<UUID> it = impIds.iterator();
                while (it.hasNext()) {
                    UUID id = it.next();
                    Entity e = sl.getEntity(id);
                    if (e instanceof ImpostorEntity imp && imp.isAlive()) {
                        tracked.add(imp);
                    } else {
                        it.remove();
                    }
                }
            }
            Set<UUID> shellIds = ACTIVE_SHELLS_BY_DIM.get(dimId);
            if (shellIds != null && !shellIds.isEmpty()) {
                Iterator<UUID> it = shellIds.iterator();
                while (it.hasNext()) {
                    UUID id = it.next();
                    Entity e = sl.getEntity(id);
                    if (e instanceof LivingEntity living && living.isAlive() && !(living instanceof ImpostorEntity)) {
                        IMimicryCapability cap = MimicryCapabilityProvider.get(living).orElse(null);
                        if (cap != null && cap.isShell()) {
                            tracked.add(living);
                        } else {
                            it.remove();
                            FROZEN_SHELL_IDS.remove(id);
                        }
                    } else {
                        it.remove();
                        FROZEN_SHELL_IDS.remove(id);
                    }
                }
            }
            for (LivingEntity living : tracked) {
                if (!living.isAlive()) {
                    continue;
                }
                if (ImpostorMemory.enabled() && sl.getServer().getPlayerCount() > 1) {
                    boolean hidden = living instanceof ImpostorEntity face ? !face.isExposed() && !face.isMelting()
                            : MimicryCapabilityProvider.get(living).map(cap -> !cap.isExposed()).orElse(false);
                    if (hidden) for (ServerPlayer subject : sl.players()) ImpostorMemory.observe(living,subject);
                }
                if (living instanceof ImpostorEntity imp) {
                    if (imp.isMelting()) {
                        continue;
                    }
                    if (!imp.isExposed() && isNearSoulLight(sl, imp.blockPosition(), imp)) {
                        if (imp.addSoulExposeTicks(10) >= 30) {
                            imp.markExposed(sl, "灵魂火光核验");
                        }
                    } else {
                        imp.resetSoulExposeTicks();
                        if (!imp.isExposed()) {
                            ServerPlayer midSoul = findMidRangeSoulHolder(sl, imp);
                            if (midSoul != null) {
                                Vec3 away = imp.position().subtract(midSoul.position());
                                Vec3 flat = new Vec3(away.x, 0.0, away.z);
                                if (flat.lengthSqr() > 1.0e-4) {
                                    flat = flat.normalize();
                                    imp.getNavigation().moveTo(imp.getX() + flat.x * 1.2, imp.getY(), imp.getZ() + flat.z * 1.2, 0.72);
                                }
                                imp.setSubtleHeadTilt(sl.random.nextBoolean() ? 8.0f : -8.0f);
                            }
                            if (((gameTick / 10L) % 12L) == 0L && sl.random.nextFloat() < 0.35f) {
                                warnNearbyPetsAround(sl, imp);
                            }
                        }
                    }
                    continue;
                }

                IMimicryCapability mCap = MimicryCapabilityProvider.get(living).orElse(null);
                if (mCap == null || !mCap.isShell()) {
                    continue;
                }
                if (mCap.isExposed()) {
                    FROZEN_SHELL_IDS.add(living.getUUID());
                    if (living instanceof Mob mob) {
                        mob.getNavigation().stop();
                        mob.setDeltaMovement(Vec3.ZERO);
                    }
                    continue;
                }
                if (isNearSoulLight(sl, living.blockPosition(), living)) {
                    int prev = living.getPersistentData().getInt("abovethememe:soul_expose_ticks") + 10;
                    living.getPersistentData().putInt("abovethememe:soul_expose_ticks", prev);
                    if (prev >= 30) {
                        markShellExposed(sl, living, mCap);
                        continue;
                    }
                } else {
                    living.getPersistentData().remove("abovethememe:soul_expose_ticks");
                    if (((gameTick / 10L) % 12L) == 0L && sl.random.nextFloat() < 0.25f) {
                        warnNearbyPetsAround(sl, living);
                    }
                }

                // Exposure ripple silent stare (3 seconds freeze + gaze when an Impostor nearby is exposed)
                long rippleUntil = living.getPersistentData().getLong("abovethememe:shell_ripple_stare_until");
                if (rippleUntil > 0L && gameTick <= rippleUntil && living instanceof Mob mob) {
                    FROZEN_SHELL_IDS.add(mob.getUUID());
                    ServerPlayer nearest = sl.getNearestPlayer(mob, 28.0) instanceof ServerPlayer sp ? sp : null;
                    if (nearest != null) {
                        mob.getNavigation().stop();
                        mob.setDeltaMovement(Vec3.ZERO);
                        mob.getLookControl().setLookAt(nearest.getX(), nearest.getEyeY(), nearest.getZ(), 40.0f, 30.0f);
                    }
                    continue;
                } else if (rippleUntil > 0L) {
                    living.getPersistentData().remove("abovethememe:shell_ripple_stare_until");
                    FROZEN_SHELL_IDS.remove(living.getUUID());
                }

                // Night/storm subtle gaze only when nearby (< 16 blocks) and player isn't looking straight at the shell
                if (spookyTime && living instanceof Mob mob) {
                    ServerPlayer nearest = null;
                    double bestDist = 16.0 * 16.0;
                    for (ServerPlayer sp : sl.players()) {
                        if (sp.isAlive() && !sp.isSpectator()) {
                            double d = sp.distanceToSqr(mob);
                            if (d < bestDist) {
                                bestDist = d;
                                nearest = sp;
                            }
                        }
                    }
                    if (nearest != null) {
                        Vec3 toShell = mob.getEyePosition().subtract(nearest.getEyePosition());
                        double len = toShell.length();
                        boolean viewerDirectlyLooking = len > 0.1
                                && nearest.getLookAngle().normalize().dot(toShell.scale(1.0 / len)) > 0.90
                                && nearest.hasLineOfSight(mob);
                        if (!viewerDirectlyLooking) {
                            mob.getNavigation().stop();
                            mob.getLookControl().setLookAt(nearest.getX(), nearest.getEyeY(), nearest.getZ(), 32.0f, 30.0f);
                        }
                    }
                }
            }
        }
    }

    private static void warnNearbyPetsAround(ServerLevel sl, LivingEntity anomaly) {
        for (Mob pet : sl.getEntitiesOfClass(Mob.class, anomaly.getBoundingBox().inflate(3.5),
                m -> m.isAlive() && ((m instanceof Wolf w && w.isTame()) || (m instanceof Cat c && c.isTame())))) {
            pet.getLookControl().setLookAt(anomaly.getX(), anomaly.getEyeY(), anomaly.getZ(), 45.0f, 30.0f);
            SoundEvent petSnd = pet instanceof Cat ? SoundEvents.CAT_HISS : SoundEvents.WOLF_GROWL;
            sl.playSound(null, pet.blockPosition(), petSnd, SoundSource.NEUTRAL, 0.35f, 0.95f);
            break;
        }
    }

    private static void tickFrozenShellsEveryTick(MinecraftServer server, long gameTick) {
        for (UUID id : FROZEN_SHELL_IDS) {
            LivingEntity found = null;
            ServerLevel foundSl = null;
            for (ServerLevel sl : server.getAllLevels()) {
                Entity e = sl.getEntity(id);
                if (e instanceof LivingEntity le && le.isAlive()) {
                    found = le;
                    foundSl = sl;
                    break;
                }
            }
            if (found == null) {
                FROZEN_SHELL_IDS.remove(id);
                continue;
            }
            IMimicryCapability mCap = MimicryCapabilityProvider.get(found).orElse(null);
            long rippleUntil = found.getPersistentData().getLong("abovethememe:shell_ripple_stare_until");
            boolean stillRippling = rippleUntil > 0L && gameTick <= rippleUntil;
            if (mCap == null || !mCap.isShell() || (!mCap.isExposed() && !stillRippling)) {
                if (rippleUntil > 0L && gameTick > rippleUntil) {
                    found.getPersistentData().remove("abovethememe:shell_ripple_stare_until");
                }
                FROZEN_SHELL_IDS.remove(id);
                continue;
            }
            if (found instanceof Mob mob) {
                mob.getNavigation().stop();
                mob.setDeltaMovement(Vec3.ZERO);
                if (stillRippling && !mCap.isExposed()) {
                    ServerPlayer nearest = foundSl.getNearestPlayer(mob, 28.0) instanceof ServerPlayer sp ? sp : null;
                    if (nearest != null) {
                        mob.getLookControl().setLookAt(nearest.getX(), nearest.getEyeY(), nearest.getZ(), 45.0f, 30.0f);
                    }
                }
            }
        }
    }

    public static void onImpostorExposedRipple(ServerLevel sl, ImpostorEntity exposedImp) {
        if (sl == null || exposedImp == null) {
            return;
        }
        long until = sl.getGameTime() + 60L;
        int count = 0;
        for (Mob mob : sl.getEntitiesOfClass(Mob.class, exposedImp.getBoundingBox().inflate(24.0))) {
            if (!mob.isAlive() || mob instanceof ImpostorEntity) {
                continue;
            }
            IMimicryCapability mCap = MimicryCapabilityProvider.get(mob).orElse(null);
            if (mCap != null && mCap.isShell() && !mCap.isExposed()) {
                mob.getPersistentData().putLong("abovethememe:shell_ripple_stare_until", until);
                FROZEN_SHELL_IDS.add(mob.getUUID());
                if (++count >= 3) {
                    break;
                }
            }
        }
    }

    @Nullable
    private static ServerPlayer findMidRangeSoulHolder(ServerLevel sl, ImpostorEntity imp) {
        for (ServerPlayer sp : sl.players()) {
            if (!sp.isAlive() || sp.isSpectator()) {
                continue;
            }
            double dSq = sp.distanceToSqr(imp);
            if (dSq > 25.0 && dSq <= 72.25
                    && (isSoulLightItem(sp.getMainHandItem()) || isSoulLightItem(sp.getOffhandItem()))) {
                return sp;
            }
        }
        return null;
    }

    private static boolean isNearSoulLight(ServerLevel sl, BlockPos pos, LivingEntity entity) {
        // Check held Soul Torch / Soul Lantern by nearby players within 5 blocks
        for (ServerPlayer sp : sl.players()) {
            if (!sp.isAlive() || sp.isSpectator()) {
                continue;
            }
            if (sp.distanceToSqr(entity) <= 25.0) {
                if (isSoulLightItem(sp.getMainHandItem()) || isSoulLightItem(sp.getOffhandItem())) {
                    return true;
                }
            }
        }
        // Check placed Soul Torch / Soul Lantern within 3 blocks
        for (BlockPos bp : BlockPos.betweenClosed(pos.offset(-3, -2, -3), pos.offset(3, 2, 3))) {
            BlockState bs = sl.getBlockState(bp);
            if (bs.is(Blocks.SOUL_TORCH) || bs.is(Blocks.SOUL_WALL_TORCH)
                    || bs.is(Blocks.SOUL_LANTERN) || bs.is(Blocks.SOUL_CAMPFIRE)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSoulLightItem(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(Items.SOUL_TORCH) || stack.is(Items.SOUL_LANTERN));
    }

    private static boolean isModSpecialTool(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof com.abovethememe.item.ConceptKnifeItem
                || com.abovethememe.core.conceptknife.ConceptBladeAttachment.isConceptBlade(stack)
                || stack.getItem() instanceof com.abovethememe.item.AuthorBrushItem
                || stack.getItem() instanceof com.abovethememe.item.JsonTraitPaperItem
                || stack.getItem() instanceof com.abovethememe.item.ImpostorWateringCanItem
                || stack.getItem() instanceof com.abovethememe.item.AbyssalSoilItem);
    }

    private static final String TAG_SOIL_PLANTED_SHELL = "abovethememe:soil_planted_shell";

    public static boolean playerCarriesAbyssalSoil(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        var soilItem = ModItems.ABYSSAL_SOIL.get();
        if (player.getInventory().hasAnyMatching(s -> !s.isEmpty() && s.is(soilItem))) {
            return true;
        }
        return player.containerMenu != null && player.containerMenu.getCarried().is(soilItem);
    }

    public static boolean anyPlayerCarryingAbyssalSoil(@Nullable MinecraftServer server) {
        if (server == null) {
            return false;
        }
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (playerCarriesAbyssalSoil(sp)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isWorldImpostorSpawnSuppressed(@Nullable MinecraftServer server) {
        return anyPlayerCarryingAbyssalSoil(server);
    }

    private static void clearShellState(LivingEntity living, IMimicryCapability mCap) {
        mCap.setShell(false);
        mCap.setExposed(false);
        mCap.setMimicGroupId("");
        mCap.setUncannyTiltDeg(0.0f);
        FROZEN_SHELL_IDS.remove(living.getUUID());
        living.getPersistentData().remove("abovethememe:soul_expose_ticks");
        living.getPersistentData().remove("abovethememe:shell_ripple_stare_until");
        living.getPersistentData().remove("abovethememe:shell_probe_tick");
        living.getPersistentData().remove("abovethememe:shell_probe_count");
        living.getPersistentData().remove(TAG_SOIL_PLANTED_SHELL);
        if (living.hasCustomName() && "[已证伪]".equals(living.getCustomName().getString())) {
            living.setCustomName(null);
            living.setCustomNameVisible(false);
        }
        MimicryCapabilityEvents.syncToClient(living);
    }

    public static boolean meltShellParasite(ServerLevel sl, @Nullable ServerPlayer actor, LivingEntity shellTarget,
                                            IMimicryCapability mCap, @Nullable ItemStack canStack) {
        if (shellTarget == null || mCap == null || !mCap.isShell()) {
            return false;
        }
        boolean wasPlayerPlanted = shellTarget.getPersistentData().getBoolean(TAG_SOIL_PLANTED_SHELL);
        clearShellState(shellTarget, mCap);

        sl.playSound(null, shellTarget.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 0.85f, 0.65f);
        sl.playSound(null, shellTarget.blockPosition(), SoundEvents.MUD_BREAK, SoundSource.PLAYERS, 0.9f, 0.72f);
        sl.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
                shellTarget.getX(), shellTarget.getY() + shellTarget.getBbHeight() * 0.65, shellTarget.getZ(),
                18, 0.3, 0.35, 0.3, 0.06);
        if (!wasPlayerPlanted) {
            com.abovethememe.item.ImpostorWateringCanItem.recordMeltedImpostor(sl, actor, canStack);
        } else if (actor != null) {
            actor.displayClientMessage(Component.literal("✦ 已将亲手种下的黑泥剥离洗净（自种空壳不计入 5 具凝结进度）")
                    .withStyle(ChatFormatting.GRAY), true);
        }
        return true;
    }

    public static boolean plantImpostorMemeOnEntity(ServerLevel sl, @Nullable ServerPlayer actor, LivingEntity rawTarget) {
        LivingEntity target = com.abovethememe.util.EntityUtils.unwrapLiving(rawTarget);
        if (target == null || !target.isAlive() || target == actor
                || target instanceof ArmorStand
                || !target.canChangeDimensions(target.level(), target.level())
                || target.getType().is(Tags.EntityTypes.BOSSES)) {
            return false;
        }
        if (target instanceof OwnableEntity oe && oe.getOwnerUUID() != null
                && (actor == null || !actor.getUUID().equals(oe.getOwnerUUID()))) {
            return false;
        }
        if (target instanceof ImpostorEntity imp) {
            if (imp.isMelting()) {
                return false;
            }
            imp.triggerCausalMutation(ImpostorEntity.MUT_MULTI_EYES, 24, false, false);
            sl.playSound(null, target.blockPosition(), SoundEvents.MUD_STEP, SoundSource.HOSTILE, 0.85f, 0.65f);
            sl.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
                    target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                    12, 0.25, 0.25, 0.25, 0.04);
            return true;
        }
        if (target instanceof ServerPlayer targetSp) {
            if (targetSp.isCreative() || targetSp.isSpectator()) {
                return false;
            }
            if (sl.getServer() != null && !sl.getServer().isPvpAllowed()) {
                return false;
            }
            if (actor != null && !actor.canHarmPlayer(targetSp)) {
                return false;
            }
            addAssimilation(sl, targetSp, 35.0f);
            sl.playSound(null, targetSp.blockPosition(), SoundEvents.MUD_STEP, SoundSource.HOSTILE, 0.85f, 0.6f);
            sl.sendParticles(ParticleTypes.SCULK_SOUL, targetSp.getX(), targetSp.getY() + 1.0, targetSp.getZ(),
                    10, 0.3, 0.4, 0.3, 0.03);
            if (actor != null) {
                actor.displayClientMessage(Component.translatable(
                                "message." + AboveTheMemeMod.MOD_ID + ".abyssal_soil.planted",
                                targetSp.getDisplayName())
                        .withStyle(ChatFormatting.DARK_PURPLE), true);
            }
            return true;
        }
        var capOpt = MimicryCapabilityProvider.get(target);
        if (!capOpt.isPresent()) {
            return false;
        }
        IMimicryCapability existing = capOpt.orElse(null);
        if (existing == null || existing.isShell()) {
            return false;
        }
        existing.setShell(true);
        existing.setExposed(false);
        existing.setMimicGroupId("soil_" + Long.toHexString(sl.getGameTime()));
        existing.setUncannyTiltDeg(10.0f);
        target.getPersistentData().putBoolean(TAG_SOIL_PLANTED_SHELL, true);
        MimicryCapabilityEvents.syncToClient(target);
        sl.playSound(null, target.blockPosition(), SoundEvents.MUD_PLACE, SoundSource.HOSTILE, 0.9f, 0.65f);
        sl.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
                target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                14, 0.28, 0.3, 0.28, 0.05);
        sl.sendParticles(ParticleTypes.SCULK_SOUL, target.getX(), target.getY() + target.getBbHeight() * 0.8, target.getZ(),
                6, 0.25, 0.25, 0.25, 0.02);
        if (actor != null) {
            actor.displayClientMessage(Component.translatable(
                            "message." + AboveTheMemeMod.MOD_ID + ".abyssal_soil.planted",
                            target.getDisplayName())
                    .withStyle(ChatFormatting.DARK_PURPLE), true);
        }
        return true;
    }

    public static int scatterAbyssalSoilCompletely(ServerLevel sl, ServerPlayer actor, ItemStack soilStack) {
        if (!actor.getAbilities().instabuild && soilStack.getItem() instanceof com.abovethememe.item.AbyssalSoilItem) {
            soilStack.shrink(1);
        }
        int infected = 0;
        for (LivingEntity cand : sl.getEntitiesOfClass(LivingEntity.class, actor.getBoundingBox().inflate(16.0),
                e -> e.isAlive() && e != actor && !(e instanceof ImpostorEntity))) {
            if (cand instanceof ServerPlayer otherSp) {
                if (otherSp.isCreative() || otherSp.isSpectator()
                        || (sl.getServer() != null && !sl.getServer().isPvpAllowed())
                        || !actor.canHarmPlayer(otherSp)) {
                    continue;
                }
                addAssimilation(sl, otherSp, 25.0f);
                infected++;
            } else if (plantImpostorMemeOnEntity(sl, null, cand)) {
                infected++;
            }
            if (infected >= 8) {
                break;
            }
        }
        ImpostorWorldData.get(sl.getServer()).setContained(false, 0);
        spawnImpostorWaveNear(sl, actor, 3);
        sl.playSound(null, actor.blockPosition(), SoundEvents.MUD_BREAK, SoundSource.HOSTILE, 1.1f, 0.55f);
        sl.playSound(null, actor.blockPosition(), SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 0.65f, 0.72f);
        sl.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
                actor.getX(), actor.getY() + 0.8, actor.getZ(), 42, 2.2, 0.8, 2.2, 0.14);
        sl.sendParticles(ParticleTypes.SCULK_SOUL, actor.getX(), actor.getY() + 0.9, actor.getZ(), 24, 2.0, 0.8, 2.0, 0.04);
        actor.displayClientMessage(Component.translatable(
                        "message." + AboveTheMemeMod.MOD_ID + ".abyssal_soil.scattered", infected)
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
        RealityLogLedger.appendEntry(RealityLogEntry.Category.ANOMALY,
                "[IMPOSTOR_SOIL_SCATTER] " + actor.getName().getString() + " 将深渊之土完全撒开，唤醒伪人集群",
                false, sl.dimension().location().toString(), actor.blockPosition(),
                List.of(actor.getUUID()), null);
        return infected;
    }

    public static void containViaAbyssalSoil(ServerLevel sl, ServerPlayer sp, @Nullable ItemStack boxStack) {
        containViaAbyssalSoil(sl, sp, boxStack, true);
    }

    public static void containViaAbyssalSoil(ServerLevel sl, ServerPlayer sp, @Nullable ItemStack boxStack, boolean sealBox) {
        int clearedCount = 5;
        for (ServerLevel lvl : sl.getServer().getAllLevels()) {
            ResourceLocation dimId = lvl.dimension().location();
            Set<UUID> impIds = ACTIVE_IMPOSTORS_BY_DIM.get(dimId);
            if (impIds != null) {
                for (UUID id : List.copyOf(impIds)) {
                    Entity e = lvl.getEntity(id);
                    if (e instanceof ImpostorEntity imp && imp.isAlive()) {
                        lvl.sendParticles(ParticleTypes.SMOKE, imp.getX(), imp.getY() + 0.8, imp.getZ(),
                                8, 0.25, 0.4, 0.25, 0.03);
                        imp.discard();
                        clearedCount++;
                    }
                }
            }
            Set<UUID> shellIds = ACTIVE_SHELLS_BY_DIM.get(dimId);
            if (shellIds != null) {
                for (UUID id : List.copyOf(shellIds)) {
                    Entity e = lvl.getEntity(id);
                    if (e instanceof LivingEntity living && living.isAlive()) {
                        MimicryCapabilityProvider.get(living).ifPresent(mCap -> clearShellState(living, mCap));
                    }
                }
            }
        }
        FROZEN_SHELL_IDS.clear();

        if (sealBox) {
            ItemStack sealedBox = boxStack;
            if (sealedBox == null || !(sealedBox.getItem() instanceof ContainmentBoxItem) || ContainmentBoxItem.isSealed(sealedBox)) {
                sealedBox = findAvailableContainmentBox(sp);
            }
            if (sealedBox != null) {
                ContainmentBoxItem.sealImpostor(sealedBox, clearedCount);
                Counterfeit.archive(sp,sealedBox);
            } else {
                ItemStack fresh = new ItemStack(ModItems.CONTAINMENT_BOX.get());
                ContainmentBoxItem.sealImpostor(fresh, clearedCount);
                Counterfeit.archive(sp,fresh);
                if (!sp.getInventory().add(fresh)) {
                    sp.drop(fresh, false);
                }
            }
        }

        ImpostorWorldData data = ImpostorWorldData.get(sl.getServer());
        data.setContained(true, clearedCount);
        data.clearSilentAnchor();
        sp.getCooldowns().addCooldown(ModItems.CONTAINMENT_BOX.get(), 15);
        broadcastFakeUiClear(sl.getServer());
        sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0f, 1.35f);
        sl.sendParticles(ParticleTypes.END_ROD, sp.getX(), sp.getY() + 0.9, sp.getZ(), 20, 0.35, 0.4, 0.35, 0.05);
        sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".containment.sealed_impostor_soil")
                .withStyle(ChatFormatting.GREEN), false);
        RealityLogLedger.appendEntry(RealityLogEntry.Category.ANOMALY,
                "[IMPOSTOR_CONTAINED] " + sp.getName().getString() + " 将深渊之土封入收容盒，完成 MEME-007 收容",
                false, sl.dimension().location().toString(), sp.blockPosition(),
                List.of(sp.getUUID()), null);
    }

    private static boolean hasToolOrBox(@Nullable ServerPlayer sp) {
        return sp != null && (com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(sp)
                || sp.getMainHandItem().getItem() instanceof ContainmentBoxItem
                || sp.getOffhandItem().getItem() instanceof ContainmentBoxItem);
    }

    public static void markShellExposed(ServerLevel sl, LivingEntity living, IMimicryCapability mCap) {
        if (mCap == null || mCap.isExposed()) {
            return;
        }
        mCap.setExposed(true);
        mCap.setUncannyTiltDeg(28.0f);
        FROZEN_SHELL_IDS.add(living.getUUID());
        living.setCustomName(Component.literal("[已证伪]"));
        living.setCustomNameVisible(true);
        if (living instanceof Mob mob) {
            mob.getNavigation().stop();
        }
        MimicryCapabilityEvents.syncToClient(living);
        sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, living.getX(), living.getY() + 1.0, living.getZ(),
                14, 0.3, 0.5, 0.3, 0.04);
        sl.playSound(null, living.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 0.65f, 0.6f);
    }

    // -----------------------------------------------------------------------
    // Path 1: Rule-Horror Silent Containment
    // -----------------------------------------------------------------------

    public static boolean activateSilentAnchor(ServerLevel sl, ServerPlayer player, BlockPos pos) {
        ImpostorWorldData data = ImpostorWorldData.get(sl.getServer());
        if (data.isSilentAnchorActive()) {
            UUID prevOwner = data.getSilentAnchorOwner();
            if (prevOwner != null && !prevOwner.equals(player.getUUID())
                    && sl.getServer().getPlayerList().getPlayer(prevOwner) != null) {
                player.displayClientMessage(Component.literal("✦ 已有队友正在维持一处【MEME-007 规则收容锚点】，请等待其收敛完成。")
                        .withStyle(ChatFormatting.YELLOW), true);
                return false;
            }
        }
        List<LivingEntity> swarm = collectActiveSwarmWithin(sl, Vec3.atCenterOf(pos), 64.0);
        if (swarm.isEmpty()) {
            player.displayClientMessage(Component.literal("✦ 周围 64 格内暂无游荡的伪人或空壳体。")
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        data.activateSilentAnchor(sl.dimension().location().toString(), pos, player.getUUID());
        sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.getX() + 0.5, pos.getY() + 0.4, pos.getZ() + 0.5,
                20, 0.4, 0.3, 0.4, 0.03);
        sl.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 0.7f, 0.8f);
        player.displayClientMessage(Component.literal(
                        "✦ 【MEME-007 规则收容锚点已激活】三不守则：不回头直视、不动手、不回应（持续 "
                                + ServerConfig.IMPOSTOR_SILENT_CONTAIN_SECONDS.get() + " 秒）")
                .withStyle(ChatFormatting.AQUA), false);
        return true;
    }

    private static void tickSilentAnchor(MinecraftServer server, ImpostorWorldData data) {
        UUID ownerId = data.getSilentAnchorOwner();
        ServerPlayer owner = ownerId != null ? server.getPlayerList().getPlayer(ownerId) : null;
        ServerLevel anchorLevel = owner != null ? owner.serverLevel() : server.overworld();
        BlockPos anchorPos = data.getSilentAnchorPos();
        if (owner == null || !owner.isAlive()
                || !anchorLevel.dimension().location().toString().equals(data.getSilentAnchorDim())
                || owner.blockPosition().distSqr(anchorPos) > 24.0 * 24.0) {
            data.clearSilentAnchor();
            if (owner != null) {
                ModNetwork.sendToPlayer(owner, new ImpostorFakeUiPacket(
                        ImpostorFakeUiPacket.Kind.SILENT_RULE_PROGRESS, "", "", 0));
            }
            return;
        }

        List<LivingEntity> swarm = collectActiveSwarmWithin(anchorLevel, Vec3.atCenterOf(anchorPos), 64.0);
        if (swarm.isEmpty()) {
            data.clearSilentAnchor();
            ModNetwork.sendToPlayer(owner, new ImpostorFakeUiPacket(
                    ImpostorFakeUiPacket.Kind.SILENT_RULE_PROGRESS, "", "", 0));
            return;
        }

        // Check Rule 1: Must not turn around and stare directly at any Impostor or shell (cooldown-gated)
        long gameTick = anchorLevel.getGameTime();
        if (gameTick >= silentViolateCooldownTick) {
            Vec3 look = owner.getLookAngle().normalize();
            for (LivingEntity target : swarm) {
                Vec3 toTarget = target.getEyePosition().subtract(owner.getEyePosition());
                double d = toTarget.length();
                if (d > 0.8 && d < 32.0 && look.dot(toTarget.normalize()) > 0.92 && owner.hasLineOfSight(target)) {
                    silentViolateCooldownTick = gameTick + 25L;
                    violateSilentRule(anchorLevel, owner, data, "你回头直视了它们！规则收容进度回落！");
                    return;
                }
            }
        }

        int targetTicks = Math.max(40, ServerConfig.IMPOSTOR_SILENT_CONTAIN_SECONDS.get() * 20);
        int next = data.getSilentProgressTicks() + 1;
        data.setSilentProgressTicks(next);

        if (next % 5 == 0 || next >= targetTicks) {
            int pct = Mth.clamp(Math.round(next * 100.0f / targetTicks), 0, 100);
            ModNetwork.sendToPlayer(owner, new ImpostorFakeUiPacket(
                    ImpostorFakeUiPacket.Kind.SILENT_RULE_PROGRESS, "", "守则收敛中", pct));
        }

        // Near completion: command all Impostors to silently line up toward anchor
        if (next >= (int) (targetTicks * 0.72f)) {
            for (LivingEntity e : swarm) {
                if (e instanceof ImpostorEntity imp) {
                    imp.startSelfContainWalk(anchorPos);
                } else if (e instanceof Mob mob) {
                    mob.getNavigation().moveTo(anchorPos.getX() + 0.5, anchorPos.getY(), anchorPos.getZ() + 0.5, 0.85);
                }
            }
        }

        if (next >= targetTicks) {
            completeWholeSwarmContainment(anchorLevel, owner, Vec3.atCenterOf(anchorPos), 64.0, null, "守则收敛");
        }
    }

    private static void violateSilentRule(ServerLevel sl, ServerPlayer offender, ImpostorWorldData data, String reason) {
        data.setSilentProgressTicks(Math.max(0, data.getSilentProgressTicks() - 70));
        sl.playSound(null, offender.blockPosition(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.HOSTILE, 0.4f, 1.3f);
        offender.displayClientMessage(Component.literal("✖ " + reason).withStyle(ChatFormatting.RED), true);
        UUID ownerId = data.getSilentAnchorOwner();
        ServerPlayer owner = (ownerId != null && sl.getServer() != null)
                ? sl.getServer().getPlayerList().getPlayer(ownerId) : offender;
        if (owner != null) {
            if (owner != offender) {
                owner.displayClientMessage(Component.literal("✖ " + offender.getName().getString() + " 触犯守则：" + reason)
                        .withStyle(ChatFormatting.RED), true);
            }
            ModNetwork.sendToPlayer(owner, new ImpostorFakeUiPacket(
                    ImpostorFakeUiPacket.Kind.SILENT_RULE_PROGRESS, "", reason, 0));
        }
    }

    private static boolean isSubjectToSilentAnchor(ServerPlayer sp, ImpostorWorldData data) {
        if (!data.isSilentAnchorActive()) {
            return false;
        }
        if (sp.getUUID().equals(data.getSilentAnchorOwner())) {
            return true;
        }
        return sp.level().dimension().location().toString().equals(data.getSilentAnchorDim())
                && sp.blockPosition().distSqr(data.getSilentAnchorPos()) <= 24.0 * 24.0;
    }

    // -----------------------------------------------------------------------
    // Path 2: Census Exposure & Whole-Swarm Single-Box Suction
    // -----------------------------------------------------------------------

    public static InteractionResult tryBoxSwarmContainment(ServerLevel sl, ServerPlayer sp, ItemStack boxStack, LivingEntity clicked) {
        boolean isImpostorOrShell = clicked instanceof ImpostorEntity
                || MimicryCapabilityProvider.get(clicked).map(IMimicryCapability::isShell).orElse(false);
        if (!isImpostorOrShell) {
            return InteractionResult.PASS;
        }
        List<LivingEntity> swarm = collectActiveSwarmWithin(sl, clicked.position(), 48.0);
        int unexposed = 0;
        for (LivingEntity e : swarm) {
            if (e instanceof ImpostorEntity imp) {
                if (!imp.isExposed()) {
                    unexposed++;
                }
            } else {
                boolean exp = MimicryCapabilityProvider.get(e).map(IMimicryCapability::isExposed).orElse(false);
                if (!exp) {
                    unexposed++;
                }
            }
        }
        if (unexposed > 0) {
            sp.displayClientMessage(Component.literal(
                            "✦ 周围 48 格内仍有 " + unexposed + " 名仿体尚未证伪！用【敲钟 / 灵魂灯笼 / 命名牌 / 聊天点破】全员证伪后再一次收齐。")
                    .withStyle(ChatFormatting.YELLOW), true);
            sl.playSound(null, clicked.blockPosition(), SoundEvents.CHEST_LOCKED, SoundSource.PLAYERS, 0.7f, 0.7f);
            return InteractionResult.SUCCESS;
        }

        completeWholeSwarmContainment(sl, sp, clicked.position(), 48.0, boxStack, "全员证伪吸纳");
        return InteractionResult.SUCCESS;
    }

    private static void completeWholeSwarmContainment(ServerLevel sl, ServerPlayer sp, Vec3 center,
                                                      double radius, @Nullable ItemStack targetBox, String methodLabel) {
        List<LivingEntity> swarm = collectActiveSwarmWithin(sl, center, radius);
        int containedCount = 0;
        for (LivingEntity e : swarm) {
            if (e instanceof ImpostorEntity) {
                sl.sendParticles(ParticleTypes.SMOKE, e.getX(), e.getY() + 0.9, e.getZ(), 12, 0.3, 0.5, 0.3, 0.03);
                e.discard();
                containedCount++;
            } else {
                // Free the original village creature from shell parasitism
                MimicryCapabilityProvider.get(e).ifPresent(mCap -> clearShellState(e, mCap));
                sl.sendParticles(ParticleTypes.END_ROD, e.getX(), e.getY() + 0.9, e.getZ(), 8, 0.3, 0.4, 0.3, 0.03);
                containedCount++;
            }
        }
        if (containedCount <= 0) {
            containedCount = 1;
        }

        // Put seal tag into target box or player's held/inventory containment box
        ItemStack sealedBox = targetBox;
        if (sealedBox == null || !(sealedBox.getItem() instanceof ContainmentBoxItem) || ContainmentBoxItem.isSealed(sealedBox)) {
            sealedBox = findAvailableContainmentBox(sp);
        }
        if (sealedBox != null) {
            ContainmentBoxItem.sealImpostor(sealedBox, containedCount);
            Counterfeit.archive(sp,sealedBox);
        } else {
            ItemStack fresh = new ItemStack(ModItems.CONTAINMENT_BOX.get());
            ContainmentBoxItem.sealImpostor(fresh, containedCount);
            Counterfeit.archive(sp,fresh);
            if (!sp.getInventory().add(fresh)) {
                sp.drop(fresh, false);
            }
        }

        ImpostorWorldData data = ImpostorWorldData.get(sl.getServer());
        int remainingActive = countActiveImpostors(sl.getServer());
        data.setContained(remainingActive == 0, containedCount);
        data.clearSilentAnchor();
        sp.getCooldowns().addCooldown(ModItems.CONTAINMENT_BOX.get(), 15);
        broadcastFakeUiClear(sl.getServer());

        sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0f, 1.3f);
        sp.displayClientMessage(Component.literal(
                        "✦ 【MEME-007 收容完成】已通过「" + methodLabel + "」将 " + containedCount
                                + " 个伪人/空壳一网打尽封入异常收容盒！")
                .withStyle(ChatFormatting.GREEN), false);
        RealityLogLedger.appendEntry(RealityLogEntry.Category.ANOMALY,
                "[IMPOSTOR_CONTAINED] " + sp.getName().getString() + " 通过" + methodLabel + "封存伪人集群 (" + containedCount + ")",
                false, sl.dimension().location().toString(), sp.blockPosition(),
                List.of(sp.getUUID()), null);
    }

    @Nullable
    private static ItemStack findAvailableContainmentBox(ServerPlayer sp) {
        if (sp.getMainHandItem().getItem() instanceof ContainmentBoxItem && !ContainmentBoxItem.isSealed(sp.getMainHandItem())) {
            return sp.getMainHandItem();
        }
        if (sp.getOffhandItem().getItem() instanceof ContainmentBoxItem && !ContainmentBoxItem.isSealed(sp.getOffhandItem())) {
            return sp.getOffhandItem();
        }
        for (int i = 0; i < sp.getInventory().getContainerSize(); i++) {
            ItemStack st = sp.getInventory().getItem(i);
            if (st.getItem() instanceof ContainmentBoxItem && !ContainmentBoxItem.isSealed(st)) {
                return st;
            }
        }
        return null;
    }

    public static List<LivingEntity> collectActiveSwarmWithin(ServerLevel sl, Vec3 center, double radius) {
        List<LivingEntity> list = new ArrayList<>();
        AABB box = new AABB(center, center).inflate(radius);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box)) {
            if (!e.isAlive()) {
                continue;
            }
            if (e instanceof ImpostorEntity imp) {
                if (!imp.isMelting()) {
                    list.add(e);
                }
            } else if (MimicryCapabilityProvider.get(e).map(IMimicryCapability::isShell).orElse(false)) {
                list.add(e);
            }
        }
        return list;
    }

    private static void broadcastFakeUiClear(MinecraftServer server) {
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            ModNetwork.sendToPlayer(sp, new ImpostorFakeUiPacket(
                    ImpostorFakeUiPacket.Kind.CLEAR_ALL, "", "", 0));
        }
    }

    // -----------------------------------------------------------------------
    // Interactive Exposures, Shell Giveaways & Anti-Boss-Fight Guards
    // -----------------------------------------------------------------------

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        BlockState state = sl.getBlockState(event.getPos());
        DoorHabit.clicked(sp,event.getPos(),state);
        if (state.getBlock() instanceof BellBlock) {
            List<LivingEntity> swarm = collectActiveSwarmWithin(sl, Vec3.atCenterOf(event.getPos()), 48.0);
            if (!swarm.isEmpty()) {
                for (LivingEntity target : swarm) {
                    if (target instanceof ImpostorEntity imp) {
                        imp.markExposed(sl, "钟声共振");
                        imp.getLookControl().setLookAt(sp.getX(), sp.getEyeY(), sp.getZ(), 180.0f, 90.0f);
                    } else if (target instanceof Mob mob) {
                        MimicryCapabilityProvider.get(mob).ifPresent(mCap -> markShellExposed(sl, mob, mCap));
                        mob.getNavigation().stop();
                        mob.getLookControl().setLookAt(sp.getX(), sp.getEyeY(), sp.getZ(), 180.0f, 90.0f);
                    }
                    sl.sendParticles(ParticleTypes.SOUL, target.getX(), target.getY() + 1.8, target.getZ(),
                            6, 0.2, 0.2, 0.2, 0.02);
                }
                if (hasToolOrBox(sp)) {
                    sp.displayClientMessage(Component.literal(
                                    "✦ 钟声回荡……共有 " + swarm.size() + " 名未躲避的仿体/空壳发生畸变显形并定格 [已证伪]！")
                            .withStyle(ChatFormatting.GOLD), false);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Entity rawTarget = event.getTarget();
        ItemStack stack = event.getItemStack();
        Player interactor = event.getEntity();

        // Intercept Watering Can & Abyssal Soil BEFORE vanilla entity.interact() (Villager trade, Horse mount, Allay grab)
        if (stack.getItem() instanceof com.abovethememe.item.ImpostorWateringCanItem can) {
            LivingEntity unwrapped = com.abovethememe.util.EntityUtils.unwrapLiving(rawTarget);
            if (unwrapped != null && unwrapped.isAlive()) {
                if (interactor.getCooldowns().isOnCooldown(can)) {
                    event.setCanceled(true);
                    event.setCancellationResult(InteractionResult.CONSUME);
                    return;
                }
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
                if (interactor instanceof ServerPlayer sp && event.getLevel() instanceof ServerLevel sl) {
                    can.performSpray(sl, sp, stack, unwrapped);
                }
                return;
            }
        } else if (stack.getItem() instanceof com.abovethememe.item.AbyssalSoilItem soil) {
            LivingEntity unwrapped = com.abovethememe.util.EntityUtils.unwrapLiving(rawTarget);
            if (unwrapped != null && unwrapped.isAlive()) {
                if (interactor.getCooldowns().isOnCooldown(soil)) {
                    event.setCanceled(true);
                    event.setCancellationResult(InteractionResult.CONSUME);
                    return;
                }
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
                if (interactor instanceof ServerPlayer sp && event.getLevel() instanceof ServerLevel sl) {
                    if (plantImpostorMemeOnEntity(sl, sp, unwrapped)) {
                        sp.getCooldowns().addCooldown(soil, 10);
                    }
                }
                return;
            }
        }

        if (!(rawTarget instanceof LivingEntity target)) {
            return;
        }
        if (target instanceof ImpostorEntity meltingImp && meltingImp.isMelting()) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }
        boolean isImpostor = target instanceof ImpostorEntity;
        IMimicryCapability mCap = MimicryCapabilityProvider.get(target).orElse(null);
        boolean isShell = mCap != null && mCap.isShell();

        if (!isImpostor && !isShell) {
            return;
        }
        if (isModSpecialTool(stack)
                || (stack.getItem() instanceof ContainmentBoxItem && ContainmentBoxItem.isSealed(stack))) {
            return;
        }

        ItemStack otherHandStack = event.getEntity().getItemInHand(
                event.getHand() == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        boolean otherHandIsTool = otherHandStack.is(Items.NAME_TAG)
                || isSoulLightItem(otherHandStack)
                || isModSpecialTool(otherHandStack)
                || (otherHandStack.getItem() instanceof ContainmentBoxItem && !ContainmentBoxItem.isSealed(otherHandStack));
        boolean activeTool = stack.is(Items.NAME_TAG)
                || isSoulLightItem(stack)
                || (stack.getItem() instanceof ContainmentBoxItem && !ContainmentBoxItem.isSealed(stack));
        if (!activeTool) {
            if (event.getHand() != InteractionHand.MAIN_HAND || otherHandIsTool) {
                return;
            }
        }

        boolean animalProbe = stack.isEmpty() || stack.is(Items.WHEAT) || stack.is(Items.CARROT)
                || stack.is(Items.POTATO) || stack.is(Items.BEETROOT) || stack.is(Items.WHEAT_SEEDS)
                || stack.is(Items.SHEARS) || stack.is(Items.BUCKET) || stack.is(Items.BONE) || stack.is(Items.COD);
        boolean shouldCancelAnimalImpostor = (target instanceof ImpostorEntity impChk && !impChk.isExposed() && !impChk.isPlayerDisguise()
                && (!impChk.isQuadrupedAnimalDisguise() || animalProbe));
        boolean shouldCancelVillagerShell = isShell && !mCap.isExposed() && (target instanceof Villager)
                && !event.getEntity().level().isClientSide
                && target.getPersistentData().getInt("abovethememe:shell_probe_count") >= 2;
        if (activeTool || shouldCancelAnimalImpostor || shouldCancelVillagerShell
                || (isShell && !mCap.isExposed() && (target instanceof Animal))) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }

        if (!(event.getEntity() instanceof ServerPlayer sp) || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }

        if (target instanceof ImpostorEntity seen && Counterfeit.inspect(sp,seen)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        // Name Tag exposure (non-consumable)
        if (stack.is(Items.NAME_TAG)) {
            if (target instanceof ImpostorEntity imp) {
                imp.markExposed(sl, "命名牌撕假名");
            } else {
                markShellExposed(sl, target, mCap);
            }
            if (hasToolOrBox(sp)) {
                sp.displayClientMessage(Component.literal("✦ 你扯碎了它的伪装铭牌！该目标已标为 [已证伪]。")
                        .withStyle(ChatFormatting.AQUA), true);
            }
            return;
        }

        // Soul Torch / Soul Lantern immediate face check
        if (isSoulLightItem(stack)) {
            if (target instanceof ImpostorEntity imp) {
                imp.markExposed(sl, "灵魂火光贴脸核验");
            } else {
                markShellExposed(sl, target, mCap);
            }
            if (hasToolOrBox(sp)) {
                sp.displayClientMessage(Component.literal("✦ 灵魂火光照出了空洞黑脸！目标已定格 [已证伪]。")
                        .withStyle(ChatFormatting.AQUA), true);
            }
            return;
        }

        // Containment Box whole-swarm suction if right-clicked cleanly via entity interact
        if (stack.getItem() instanceof ContainmentBoxItem && !ContainmentBoxItem.isSealed(stack)) {
            tryBoxSwarmContainment(sl, sp, stack, target);
            return;
        }

        // Cause 2A & 2B: Multi-stage natural-first ecological probing (normal -> subtle tilt -> silent micro-slip -> full visceral rupture)
        if (target instanceof ImpostorEntity imp && !imp.isExposed() && !imp.isPlayerDisguise()) {
            if (imp.isQuadrupedAnimalDisguise()) {
                if (animalProbe) {
                    int probe = imp.recordInteractProbe();
                    if (probe == 1) {
                        playNormalAnimalCall(sl, imp);
                        if (stack.is(Items.WHEAT)) {
                            sl.sendParticles(ParticleTypes.HEART, imp.getX(), imp.getY() + 0.9, imp.getZ(),
                                    2, 0.25, 0.25, 0.25, 0.02);
                        }
                    } else if (probe == 2) {
                        imp.getNavigation().stop();
                        imp.setGazeFreezeTicks(16);
                        imp.setSubtleHeadTilt(sl.random.nextBoolean() ? 10.0f : -10.0f);
                        playSlightlyOffAnimalCall(sl, imp);
                    } else if (probe == 3) {
                        imp.triggerCausalMutation(ImpostorEntity.MUT_MULTI_EYES, 9, true, true);
                        sl.playSound(null, target.blockPosition(), SoundEvents.BONE_BLOCK_STEP, SoundSource.HOSTILE, 0.32f, 0.52f);
                    } else {
                        imp.triggerCausalMutation(ImpostorEntity.MUT_PETAL_MAW | ImpostorEntity.MUT_MULTI_EYES, 52, false, false);
                        playDistortedAnimalCall(sl, imp);
                    }
                }
            } else {
                int probe = imp.recordInteractProbe();
                if (probe == 1) {
                    if (imp.isVillagerDisguise() && !imp.getPersistentData().getBoolean("abovethememe:uncanny_trade_opened")) {
                        imp.getPersistentData().putBoolean("abovethememe:uncanny_trade_opened", true);
                        event.setCanceled(true);
                        event.setCancellationResult(InteractionResult.SUCCESS);
                        ImpostorUncannyMerchant merchant = new ImpostorUncannyMerchant(imp, sl, sp);
                        merchant.openTradingScreen(sp, imp.getDisplayName(), 1);
                    } else {
                        sl.playSound(null, target.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.8f, 1.0f);
                    }
                } else if (probe == 2) {
                    imp.getNavigation().stop();
                    imp.setGazeFreezeTicks(16);
                    imp.setSubtleHeadTilt(sl.random.nextBoolean() ? 11.0f : -11.0f);
                    sl.playSound(null, target.blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 0.6f, 0.84f);
                } else if (probe == 3) {
                    imp.triggerCausalMutation(ImpostorEntity.MUT_JAW_UNHINGE, 9, true, true);
                    sl.playSound(null, target.blockPosition(), SoundEvents.BONE_BLOCK_STEP, SoundSource.HOSTILE, 0.32f, 0.52f);
                } else {
                    imp.triggerCausalMutation(
                            ImpostorEntity.MUT_HYPER_ARMS | ImpostorEntity.MUT_JAW_UNHINGE | ImpostorEntity.MUT_ELONGATED_NECK,
                            52, false, false);
                    sl.playSound(null, target.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.7f, 0.48f);
                }
            }
            return;
        }
        if (isShell && !mCap.isExposed()) {
            long gameTick = sl.getGameTime();
            long lastProbeTick = target.getPersistentData().getLong("abovethememe:shell_probe_tick");
            int sProbe = (gameTick - lastProbeTick > 400L) ? 1 : (target.getPersistentData().getInt("abovethememe:shell_probe_count") + 1);
            target.getPersistentData().putLong("abovethememe:shell_probe_tick", gameTick);
            target.getPersistentData().putInt("abovethememe:shell_probe_count", sProbe);
            if (sProbe <= 2) {
                if (target instanceof Animal animal) {
                    sl.playSound(null, target.blockPosition(), resolveNormalAnimalAmbient(animal), SoundSource.NEUTRAL, 0.7f, 1.0f);
                }
            } else {
                if (target instanceof Villager) {
                    mCap.setUncannyTiltDeg(45.0f);
                    MimicryCapabilityEvents.syncToClient(target);
                    event.setCanceled(true);
                    event.setCancellationResult(InteractionResult.SUCCESS);
                    sl.playSound(null, target.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.7f, 0.58f);
                } else if (target instanceof Animal animal) {
                    sl.playSound(null, target.blockPosition(), resolveNormalAnimalAmbient(animal), SoundSource.NEUTRAL, 0.6f, 0.58f);
                }
            }
        }
    }

    private static SoundEvent resolveNormalAnimalAmbient(Animal animal) {
        if (animal instanceof net.minecraft.world.entity.animal.Cow) return SoundEvents.COW_AMBIENT;
        if (animal instanceof net.minecraft.world.entity.animal.Pig) return SoundEvents.PIG_AMBIENT;
        if (animal instanceof net.minecraft.world.entity.animal.Chicken) return SoundEvents.CHICKEN_AMBIENT;
        if (animal instanceof net.minecraft.world.entity.animal.horse.AbstractHorse) return SoundEvents.HORSE_AMBIENT;
        if (animal instanceof Wolf) return SoundEvents.WOLF_AMBIENT;
        if (animal instanceof Cat) return SoundEvents.CAT_AMBIENT;
        return SoundEvents.SHEEP_AMBIENT;
    }

    private static void playNormalAnimalCall(ServerLevel sl, ImpostorEntity imp) {
        String kind = imp.getDisguiseKind();
        SoundEvent base = SoundEvents.SHEEP_AMBIENT;
        if (kind.contains("cow")) base = SoundEvents.COW_AMBIENT;
        else if (kind.contains("pig")) base = SoundEvents.PIG_AMBIENT;
        else if (kind.contains("wolf")) base = SoundEvents.WOLF_AMBIENT;
        else if (kind.contains("cat")) base = SoundEvents.CAT_AMBIENT;
        sl.playSound(null, imp.blockPosition(), base, SoundSource.NEUTRAL, 0.7f, 1.0f);
    }

    private static void playSlightlyOffAnimalCall(ServerLevel sl, ImpostorEntity imp) {
        String kind = imp.getDisguiseKind();
        SoundEvent base = SoundEvents.SHEEP_AMBIENT;
        if (kind.contains("cow")) base = SoundEvents.COW_AMBIENT;
        else if (kind.contains("pig")) base = SoundEvents.PIG_AMBIENT;
        else if (kind.contains("wolf")) base = SoundEvents.WOLF_AMBIENT;
        else if (kind.contains("cat")) base = SoundEvents.CAT_AMBIENT;
        sl.playSound(null, imp.blockPosition(), base, SoundSource.NEUTRAL, 0.60f, 0.86f);
    }

    private static void playDistortedAnimalCall(ServerLevel sl, ImpostorEntity imp) {
        String kind = imp.getDisguiseKind();
        SoundEvent base = SoundEvents.SHEEP_AMBIENT;
        if (kind.contains("cow")) base = SoundEvents.COW_AMBIENT;
        else if (kind.contains("pig")) base = SoundEvents.PIG_AMBIENT;
        else if (kind.contains("wolf")) base = SoundEvents.WOLF_GROWL;
        else if (kind.contains("cat")) base = SoundEvents.CAT_HISS;
        sl.playSound(null, imp.blockPosition(), base, SoundSource.HOSTILE, 0.75f, 0.45f);
    }

    @SubscribeEvent
    public static void onLivingAttack(LivingIncomingDamageEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel sl)) {
            return;
        }
        ImpostorWorldData data = ImpostorWorldData.get(sl.getServer());
        if (event.getSource().getEntity() instanceof ServerPlayer sp) {
            if (isSubjectToSilentAnchor(sp, data)) {
                violateSilentRule(sl, sp, data, "规则收容期间禁止动手攻击！");
            }
            if (event.getEntity() instanceof ImpostorEntity imp
                    && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                if (imp.isMelting()) {
                    event.setCanceled(true);
                    return;
                }
                // Cause 4: 4-stage physical attack probe (natural red flash + flee x2 -> silent micro-slip -> bloody ribcage split)
                // An arrow does not gain a blade's identity when its owner switches slots.
                boolean bladeHit = event.getSource().getDirectEntity() == sp
                        && ConceptBladeAttachment.isConceptBlade(sp.getMainHandItem()) && BladeRules.permitsShortcut(sp);
                if (!bladeHit) {
                    event.setCanceled(true);
                    // This probe writes HP itself, before LivingDamageEvent.Pre can defer
                    // damage. A frozen mask cannot react or store a lethal burst.
                    if (!imp.isAlive() || imp.hurtTime > 0 || !(event.getAmount() > 0)
                            || SeveredCapabilityProvider.get(imp).map(c -> c.getTimeFreezeTicks() > 0).orElse(false)
                            || WorldConceptHandler.isInsideActiveTimeStop(sl, imp)) {
                        return;
                    }
                    int hit = imp.recordAttackProbe();
                    if (hit <= 2 && !imp.isExposed()) {
                        float nextHp = Math.max(2.0f, imp.getHealth() - Math.min(4.0f, Math.max(1.0f, event.getAmount())));
                        imp.setHealth(Math.min(imp.getHealth(), nextHp));
                        imp.hurtTime = 10;
                        imp.hurtDuration = 10;
                        sl.getChunkSource().broadcast(imp, new ClientboundHurtAnimationPacket(imp));
                        imp.knockback(hit == 1 ? 0.45 : 0.35, sp.getX() - imp.getX(), sp.getZ() - imp.getZ());
                        imp.resetSilentHealDelay(100);
                        playAuthenticDisguiseHurtSound(sl, imp);
                        imp.triggerNaturalPanicFlee(sp, hit == 1 ? 35 : 18);
                    } else if (hit == 3 && !imp.isExposed()) {
                        imp.hurtTime = 10;
                        imp.hurtDuration = 10;
                        imp.getNavigation().stop();
                        imp.setDeltaMovement(Vec3.ZERO);
                        imp.setGazeFreezeTicks(16);
                        int slipMask = imp.isQuadrupedAnimalDisguise()
                                ? ImpostorEntity.MUT_MULTI_EYES
                                : ImpostorEntity.MUT_JAW_UNHINGE;
                        imp.triggerCausalMutation(slipMask, 10, true, true);
                        sl.playSound(null, imp.blockPosition(), SoundEvents.BONE_BLOCK_STEP, SoundSource.HOSTILE, 0.38f, 0.55f);
                        addAssimilation(sl, sp, 0.8f);
                    } else {
                        imp.hurtTime = 10;
                        imp.hurtDuration = 10;
                        int woundMask = ImpostorEntity.MUT_RIBCAGE_SPLIT
                                | (imp.isQuadrupedAnimalDisguise() ? ImpostorEntity.MUT_PETAL_MAW : ImpostorEntity.MUT_JAW_UNHINGE);
                        imp.triggerCausalMutation(woundMask, 32, false, false);
                        sl.playSound(null, imp.blockPosition(), SoundEvents.BONE_BLOCK_BREAK, SoundSource.HOSTILE, 0.85f, 0.55f);
                        sl.playSound(null, imp.blockPosition(), SoundEvents.PLAYER_HURT, SoundSource.HOSTILE, 0.65f, 0.46f);
                        long now = sl.getGameTime();
                        long lastHint = sp.getPersistentData().getLong("abovethememe:impostor_hit_hint_tick");
                        if (now - lastHint >= 600L) {
                            sp.getPersistentData().putLong("abovethememe:impostor_hit_hint_tick", now);
                            if (com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(sp)) {
                                sp.displayClientMessage(Component.literal("伤口的骨头很快又自己合上了……普通攻击杀不死它。")
                                        .withStyle(ChatFormatting.GRAY), true);
                            }
                        }
                        addAssimilation(sl, sp, 1.5f);
                    }
                }
            }
        }
    }

    public static void playAuthenticDisguiseHurtSound(ServerLevel sl, ImpostorEntity imp) {
        if (imp.isPlayerDisguise()) {
            sl.playSound(null, imp.blockPosition(), SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 0.9f, 1.0f);
            return;
        }
        String k = imp.getDisguiseKind();
        SoundEvent snd = SoundEvents.VILLAGER_HURT;
        if (k.contains("sheep")) snd = SoundEvents.SHEEP_HURT;
        else if (k.contains("cow")) snd = SoundEvents.COW_HURT;
        else if (k.contains("pig")) snd = SoundEvents.PIG_HURT;
        else if (k.contains("wolf")) snd = SoundEvents.WOLF_HURT;
        else if (k.contains("cat")) snd = SoundEvents.CAT_HURT;
        else if (k.contains("iron_golem")) snd = SoundEvents.IRON_GOLEM_HURT;
        sl.playSound(null, imp.blockPosition(), snd, SoundSource.NEUTRAL, 0.9f, 1.0f);
    }

    /** A chat message can challenge at most the visible suspect under the crosshair. */
    public static void investigate(ServerPlayer sp,String message) {
        var level = sp.serverLevel();
        if (sp.isSpectator() || !sp.isAlive()) return;
        String lower = message.toLowerCase(Locale.ROOT);
        Vec3 eye = sp.getEyePosition(), end = eye.add(sp.getLookAngle().scale(24));
        LivingEntity target = null;
        double best = 24 * 24;
        for (var e : collectActiveSwarmWithin(level,sp.position(),24)) {
            if (!ImpostorMemory.sees(sp,e,24,0.7)) continue;
            var hit = e.getBoundingBox().inflate(0.15).clip(eye,end);
            if (hit.isPresent() && hit.get().distanceToSqr(eye)<best) {
                target=e;
                best=hit.get().distanceToSqr(eye);
            }
        }
        if (target instanceof ImpostorEntity imp && !imp.isExposed()) {
            if (imp.isPlayerDisguise()) {
                var name = imp.getMimicName().toLowerCase(Locale.ROOT);
                boolean named = !name.isBlank() && java.util.regex.Pattern.compile(
                        "(?<![a-z0-9_])"+java.util.regex.Pattern.quote(name)+"(?![a-z0-9_])").matcher(lower).find();
                imp.hearDoubt(sp,named);
            } else if (lower.contains("这只") || lower.contains("这个") || lower.contains("this ")) {
                Counterfeit.record(sp,imp,0);
                imp.markExposed(level,"当面指认");
            }
        } else if (target != null && (lower.contains("这只") || lower.contains("这个") || lower.contains("this "))) {
            var cap = MimicryCapabilityProvider.get(target).orElse(null);
            if (cap != null && cap.isShell() && !cap.isExposed()) markShellExposed(level,target,cap);
        }
    }

    private static boolean hasDoubtCue(String lower) {
        return lower.contains("不是") || lower.contains("假") || lower.contains("冒牌")
                || lower.contains("伪装") || lower.contains("两个") || lower.contains("你是谁")
                || lower.contains("不对劲") || lower.contains("fake") || lower.contains("not real");
    }

    @SubscribeEvent
    public static void onServerChat(ServerChatEvent event) {
        ServerPlayer sp = event.getPlayer();
        ServerLevel sl = sp.serverLevel();
        ImpostorWorldData data = ImpostorWorldData.get(sl.getServer());
        String raw = event.getRawText();
        if (isSubjectToSilentAnchor(sp, data)) {
            violateSilentRule(sl, sp, data, "守则期间禁止回应/发言！");
            return;
        }
        if (raw == null || raw.isEmpty()) {
            return;
        }
        recordPlayerChatForEcho(sp.getUUID(), raw);
        String lower = raw.toLowerCase(Locale.ROOT);
        boolean keywordHit = lower.contains("伪人") || lower.contains("假的") || lower.contains("impostor");
        boolean doubtCue = hasDoubtCue(lower);
        if (ImpostorMemory.enabled() && sl.getServer().getPlayerCount() > 1) {
            if (keywordHit || doubtCue) investigate(sp,lower);
            return;
        }
        int exposedCount = 0;
        for (LivingEntity e : collectActiveSwarmWithin(sl, sp.position(), 32.0)) {
            if (e instanceof ImpostorEntity imp && !imp.isExposed()) {
                String mimicName = imp.getMimicName().trim().toLowerCase(Locale.ROOT);
                boolean accusedByName = doubtCue && imp.isPlayerDisguise()
                        && !mimicName.isEmpty() && lower.contains(mimicName);
                if (keywordHit || accusedByName) {
                    imp.markExposed(sl, "聊天点破");
                    exposedCount++;
                }
            } else if (keywordHit) {
                IMimicryCapability mCap = MimicryCapabilityProvider.get(e).orElse(null);
                if (mCap != null && mCap.isShell() && !mCap.isExposed()) {
                    markShellExposed(sl, e, mCap);
                    exposedCount++;
                }
            }
        }
        if (exposedCount > 0 && hasToolOrBox(sp)) {
            sp.displayClientMessage(Component.literal("✦ 你点破了虚假的身份！" + exposedCount + " 个目标彻底定格 [已证伪]。")
                    .withStyle(ChatFormatting.AQUA), true);
        }
    }

    // -----------------------------------------------------------------------
    // Stage 1-4 Cognitive Assimilation Progression & Consequences
    // -----------------------------------------------------------------------

    public static void addAssimilation(ServerLevel sl, ServerPlayer sp, float deltaPct) {
        if (sl == null || sp == null || sp.isCreative() || sp.isSpectator() || deltaPct <= 0.0f) {
            return;
        }
        MimicryCapabilityProvider.get(sp).ifPresent(cap -> {
            float prev = cap.getProgress();
            float next = Math.min(100.0f, prev + deltaPct);
            cap.setAfflicted(next > 0.0f);
            cap.setProgress(next);
            if (next >= 100.0f) {
                cap.setFullyTransformed(true);
            }
            MimicryCapabilityEvents.syncToClient(sp);
            RealityLogLedger.recordAnomalyEvent(sl, sp, "MEME-007 OOB-伪人",
                    cap.getStage(), next);

            if (com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(sp)) {
                if (prev < 100.0f && next >= 100.0f) {
                    sp.displayClientMessage(Component.literal(
                                    "你已彻底不再确定自己是谁——村民会躲避你，铁傀儡将视你为异端 [LOCKED]")
                            .withStyle(ChatFormatting.DARK_RED), false);
                } else if (prev < 70.0f && next >= 70.0f) {
                    sp.displayClientMessage(Component.literal(
                                    "视界边缘正在褪色……在彻底被替代之前，还可以用概念刀或作者之笔剥离")
                            .withStyle(ChatFormatting.RED), false);
                }
            }
        });
    }

    private static void tickPlayerAssimilationConsequences(ServerPlayer sp, long gameTick) {
        IMimicryCapability cap = MimicryCapabilityProvider.get(sp).orElse(null);
        if (cap == null || !cap.isAfflicted()) {
            return;
        }
        int stage = cap.getStage();
        if (stage >= 1 && gameTick % 200 == 0 && sp.getRandom().nextFloat() < 0.35f) {
            sp.playNotifySound(SoundEvents.GRASS_STEP, SoundSource.HOSTILE, 0.35f, 0.6f);
        }
        if (stage >= 2) {
            AABB box = sp.getBoundingBox().inflate(14.0);
            for (Villager v : sp.serverLevel().getEntitiesOfClass(Villager.class, box)) {
                if (MimicryCapabilityProvider.get(v).map(IMimicryCapability::isShell).orElse(false)) {
                    continue;
                }
                if (stage >= 4) {
                    Vec3 away = v.position().subtract(sp.position()).normalize();
                    v.getNavigation().moveTo(v.getX() + away.x * 8.0, v.getY(), v.getZ() + away.z * 8.0, 0.85);
                } else {
                    v.getLookControl().setLookAt(sp.getX(), sp.getEyeY(), sp.getZ());
                }
            }
            if (stage >= 4 && !sp.isCreative() && !sp.isSpectator()) {
                for (IronGolem g : sp.serverLevel().getEntitiesOfClass(IronGolem.class, box)) {
                    if (MimicryCapabilityProvider.get(g).map(IMimicryCapability::isShell).orElse(false)) {
                        continue;
                    }
                    g.setTarget(sp);
                }
                // Rare lethal collapse when already 100% transformed and wandering alone at low HP
                if (sp.getHealth() <= 2.0f && gameTick % 100 == 0 && sp.getRandom().nextFloat() < 0.2f) {
                    sp.hurt(ModDamageTypes.impostorAssimilation(sp.serverLevel()), 10.0f);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp
                && event.getSource().is(ModDamageTypes.IMPOSTOR_ASSIMILATION)) {
            sp.getPersistentData().putBoolean(MimicryCapabilityEvents.TAG_DIED_OF_ASSIMILATION, true);
        }
    }

    private static Vec3 pickUncannySpawnPos(ServerLevel sl, ServerPlayer anchor, boolean preferAnomalySpot) {
        if (preferAnomalySpot && anchor.getY() < 20.0) {
            // Deep cave corner spawn ahead of player's general heading
            Vec3 look = anchor.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0.0, look.z);
            flat = flat.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : flat.normalize();
            double tx = anchor.getX() + flat.x * (12.0 + sl.random.nextDouble() * 8.0) + (sl.random.nextDouble() - 0.5) * 6.0;
            double tz = anchor.getZ() + flat.z * (12.0 + sl.random.nextDouble() * 8.0) + (sl.random.nextDouble() - 0.5) * 6.0;
            BlockPos probe = BlockPos.containing(tx, anchor.getY() + 2.0, tz);
            for (int dy = 0; dy >= -6; dy--) {
                BlockPos foot = probe.offset(0, dy, 0);
                if (isSolidSpawnSpot(sl, foot)) {
                    return new Vec3(foot.getX() + 0.5, foot.getY(), foot.getZ() + 0.5);
                }
            }
        }
        if (preferAnomalySpot && sl.isNight()) {
            // Look for a door/window structure near the player to stand quietly outside
            BlockPos center = anchor.blockPosition();
            for (BlockPos bp : BlockPos.betweenClosed(center.offset(-14, -3, -14), center.offset(14, 4, 14))) {
                BlockState st = sl.getBlockState(bp);
                if (st.getBlock() instanceof DoorBlock || st.is(Blocks.GLASS_PANE) || st.is(Blocks.GLASS)) {
                    for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                        BlockPos out = bp.relative(d, 2);
                        if (isSolidSpawnSpot(sl, out)) {
                            return new Vec3(out.getX() + 0.5, out.getY(), out.getZ() + 0.5);
                        }
                    }
                }
            }
        }
        double angle = sl.random.nextDouble() * Math.PI * 2.0;
        double dist = 16.0 + sl.random.nextDouble() * 14.0;
        double sx = anchor.getX() + Math.cos(angle) * dist;
        double sz = anchor.getZ() + Math.sin(angle) * dist;
        BlockPos probe = BlockPos.containing(sx, anchor.getY() + 3.0, sz);
        for (int dy = 0; dy >= -8; dy--) {
            BlockPos foot = probe.offset(0, dy, 0);
            if (isSolidSpawnSpot(sl, foot)) {
                return new Vec3(foot.getX() + 0.5, foot.getY(), foot.getZ() + 0.5);
            }
        }
        return anchor.position();
    }

    private static boolean isSolidSpawnSpot(ServerLevel sl, BlockPos foot) {
        return sl.isLoaded(foot)
                && sl.isLoaded(foot.below())
                && sl.isLoaded(foot.above())
                && sl.getBlockState(foot.below()).isFaceSturdy(sl, foot.below(), net.minecraft.core.Direction.UP)
                && sl.getFluidState(foot).isEmpty()
                && sl.getBlockState(foot).getCollisionShape(sl, foot).isEmpty()
                && sl.getBlockState(foot.above()).getCollisionShape(sl, foot.above()).isEmpty();
    }

    private static void tickWallSoundPrank(MinecraftServer server) {
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (!sp.isAlive() || sp.isSpectator()) {
                continue;
            }
            ServerLevel sl = sp.serverLevel();
            if (collectActiveSwarmWithin(sl, sp.position(), 24.0).isEmpty()) {
                continue;
            }
            if (sl.random.nextFloat() < 0.25f) {
                double ang = sl.random.nextDouble() * Math.PI * 2.0;
                BlockPos soundPos = BlockPos.containing(
                        sp.getX() + Math.cos(ang) * 4.5,
                        sp.getY(),
                        sp.getZ() + Math.sin(ang) * 4.5);
                if (!sl.getBlockState(soundPos).isAir() || !sl.getBlockState(soundPos.above()).isAir()) {
                    SoundEvent[] pranks = {
                            SoundEvents.STONE_BREAK,
                            SoundEvents.WOOD_BREAK,
                            SoundEvents.CHEST_OPEN,
                            SoundEvents.GENERIC_EAT
                    };
                    SoundEvent chosen = pranks[sl.random.nextInt(pranks.length)];
                    sl.playSound(null, soundPos, chosen, SoundSource.BLOCKS, 0.45f, 0.96f);
                    return;
                }
            }
        }
    }

    public static String mutateEchoLineForUncanny(@Nullable String line, int variant) {
        if (line == null || line.isEmpty()) {
            return "";
        }
        int v = Math.floorMod(variant, 3);
        if (v == 1) {
            return (line.endsWith("？") || line.endsWith("?")) ? line : (line + "？");
        }
        if (v == 2) {
            int cpCount = line.codePointCount(0, line.length());
            int keepCps = Math.min(4, cpCount);
            int startIdx = line.offsetByCodePoints(0, cpCount - keepCps);
            return line + " " + line.substring(startIdx);
        }
        return line;
    }

    private static String describeItemInChinese(ItemStack stack) {
        if (stack.getItem() instanceof PickaxeItem) return "镐子";
        if (stack.getItem() instanceof SwordItem) return "剑";
        if (stack.getItem() instanceof AxeItem) return "斧头";
        if (stack.getItem() instanceof ShovelItem) return "铲子";
        if (stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem) return "弓";
        if (stack.is(Items.TORCH) || stack.is(Items.SOUL_TORCH)) return "火把";
        if (stack.getItem() instanceof ArmorItem) return "装备";
        if (stack.getItem() instanceof BlockItem) return "方块";
        return "那玩意";
    }

    public static String pickContextualFakeLine(boolean underground, boolean nightOrRain, boolean nearChestOrVillage, int roll) {
        int r = Math.floorMod(roll, 4);
        if (underground) {
            return switch (r) {
                case 0 -> "我这边矿洞看到钻石了你过来下";
                case 1 -> "火把怎么突然灭了一根";
                case 2 -> "下面好像有水声";
                default -> "别往深处挖了";
            };
        }
        if (nearChestOrVillage) {
            return switch (r) {
                case 0 -> "刚刚是不是你开我箱子";
                case 1 -> "你家门没关";
                case 2 -> "村民怎么都不动了";
                default -> "我仓库门怎么自己开了";
            };
        }
        if (nightOrRain) {
            return switch (r) {
                case 0 -> "天黑了快回家";
                case 1 -> "外面好像站了个人";
                case 2 -> "先关门别出去了";
                default -> "你听到敲门声了吗";
            };
        }
        return switch (r) {
            case 0 -> "你站在树旁边不动干嘛";
            case 1 -> "？";
            case 2 -> "等等";
            default -> "我就在你后面啊";
        };
    }

    public static String buildNaturalFakeChat(ServerPlayer target, @Nullable ServerPlayer mimicked,
                                              @Nullable BlockPos lurePos, RandomSource random, boolean allowEcho) {
        if (allowEcho && mimicked != null) {
            Deque<String> hist = PLAYER_CHAT_HISTORY.get(mimicked.getUUID());
            if (hist != null && !hist.isEmpty() && random.nextFloat() < 0.42f) {
                synchronized (hist) {
                    if (!hist.isEmpty()) {
                        int pick = random.nextInt(hist.size());
                        int idx = 0;
                        for (String line : hist) {
                            if (idx++ == pick) {
                                return mutateEchoLineForUncanny(line, random.nextInt(3));
                            }
                        }
                    }
                }
            }
        }
        if (random.nextFloat() < 0.55f) {
            if (lurePos != null && random.nextFloat() < 0.45f) {
                return "来下 " + lurePos.getX() + " " + lurePos.getY() + " " + lurePos.getZ();
            }
            ItemStack main = target.getMainHandItem();
            if (!main.isEmpty() && random.nextFloat() < 0.45f) {
                return "你拿" + describeItemInChinese(main) + "干嘛";
            }
            ServerLevel sl = target.serverLevel();
            boolean underground = target.getY() < 48.0;
            boolean nightOrRain = sl.isNight() || sl.isRaining();
            boolean nearChestOrVillage = !sl.getEntitiesOfClass(Villager.class, target.getBoundingBox().inflate(10.0)).isEmpty();
            if (!nearChestOrVillage) {
                BlockPos center = target.blockPosition();
                for (BlockPos bp : BlockPos.betweenClosed(center.offset(-6, -2, -6), center.offset(6, 2, 6))) {
                    BlockState bs = sl.getBlockState(bp);
                    if (bs.is(Blocks.CHEST) || bs.is(Blocks.TRAPPED_CHEST) || bs.is(Blocks.BARREL)) {
                        nearChestOrVillage = true;
                        break;
                    }
                }
            }
            return pickContextualFakeLine(underground, nightOrRain, nearChestOrVillage, random.nextInt(4));
        }
        return DISLOCATION_LINES[random.nextInt(DISLOCATION_LINES.length)];
    }

    private static List<ServerPlayer> collectRecipientsForFakeChat(MinecraftServer server, ServerPlayer primary,
                                                                    @Nullable UUID impersonatedUuid) {
        String scope = ServerConfig.SPEC.isLoaded()
                ? ServerConfig.IMPOSTOR_FAKE_CHAT_SCOPE.get()
                : "EXCLUDE_IMPERSONATED";
        List<ServerPlayer> all = server.getPlayerList().getPlayers();
        if ("ALL_PLAYERS".equals(scope)) {
            return new ArrayList<>(all);
        }
        if ("EXCLUDE_IMPERSONATED".equals(scope) && all.size() >= 3 && server.overworld().random.nextFloat() < 0.25f) {
            List<ServerPlayer> list = new ArrayList<>();
            for (ServerPlayer sp : all) {
                if (impersonatedUuid == null || !sp.getUUID().equals(impersonatedUuid)) {
                    list.add(sp);
                }
            }
            if (!list.isEmpty()) {
                return list;
            }
        }
        return List.of(primary);
    }

    private static void dispatchFourthWallPulse(MinecraftServer server, long gameTick) {
        List<ServerPlayer> targets = new ArrayList<>();
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (!sp.isAlive() || sp.isSpectator()) {
                continue;
            }
            List<LivingEntity> near = collectActiveSwarmWithin(sp.serverLevel(), sp.position(), 28.0);
            if (!near.isEmpty()) {
                targets.add(sp);
            }
        }
        if (targets.isEmpty()) {
            return;
        }
        ServerPlayer sp = targets.get(server.overworld().random.nextInt(targets.size()));
        ServerLevel sl = sp.serverLevel();
        List<LivingEntity> near = collectActiveSwarmWithin(sl, sp.position(), 28.0);

        List<ServerPlayer> absentTeammates = findAbsentTeammates(sl, sp.position(), sp.getUUID(), 28.0);
        if (absentTeammates.isEmpty()) {
            // Singleplayer or standing beside teammates: NEVER inject fake chat, fake join/leave, or fake TAB
            if (sp.getRandom().nextFloat() < 0.45f) {
                ModNetwork.sendToPlayer(sp, new ImpostorFakeUiPacket(
                        ImpostorFakeUiPacket.Kind.SCREEN_PEEK_PULSE, "", "", 1));
            }
            return;
        }

        ServerPlayer mimicked = absentTeammates.get(sp.getRandom().nextInt(absentTeammates.size()));
        String actorName = mimicked.getGameProfile().getName();
        for (LivingEntity e : near) {
            if (e instanceof ImpostorEntity imp && imp.isPlayerDisguise() && imp.getMimicProfileUuid() != null) {
                ServerPlayer found = server.getPlayerList().getPlayer(imp.getMimicProfileUuid());
                if (found != null && absentTeammates.contains(found)) {
                    mimicked = found;
                    actorName = imp.getMimicName();
                    break;
                }
            }
        }

        int roll = sp.getRandom().nextInt(5);
        if (roll == 0) {
            List<ServerPlayer> recs = collectRecipientsForFakeChat(server, sp, mimicked.getUUID());
            int isJoin = sp.getRandom().nextBoolean() ? 1 : 0;
            ImpostorFakeUiPacket pkt = new ImpostorFakeUiPacket(
                    ImpostorFakeUiPacket.Kind.FAKE_JOIN_LEFT, actorName, "", isJoin);
            for (ServerPlayer r : recs) {
                ModNetwork.sendToPlayer(r, pkt);
            }
        } else if (roll <= 2) {
            // Check if sending a real coordinate lure & arming wall-facing decoy
            int maxWorld = ServerConfig.SPEC.isLoaded() ? ServerConfig.IMPOSTOR_MAX_ACTIVE_PER_WORLD.get() : 8;
            boolean canSpawnDecoy = !anyPlayerCarryingAbyssalSoil(server) && countActiveImpostors(server) < maxWorld + 2
                    && (!ImpostorMemory.enabled() || !hasDouble(server,mimicked.getUUID(),null));
            RecentPlayerActivity mimickedAct = ImpostorMemory.enabled() ? null : getRecentActivity(mimicked.getUUID(), gameTick, 1200L);
            BlockPos lurePos = null;
            if (canSpawnDecoy) {
                lurePos = (mimickedAct != null && mimickedAct.kind() == PlayerActivityKind.MINING)
                        ? findDarkCaveLureSpotNear(sl, sp)
                        : BlockPos.containing(pickUncannySpawnPos(sl, sp, false));
                if (lurePos == null || !isSolidSpawnSpot(sl, lurePos)) {
                    BlockPos fallback = BlockPos.containing(pickUncannySpawnPos(sl, sp, false));
                    lurePos = isSolidSpawnSpot(sl, fallback) ? fallback : null;
                }
            }
            // Check the final position including the fallback before composing a coordinate lure.
            if (lurePos != null && ImpostorMemory.enabled()
                    && DoubleEncounter.risk(sl,Vec3.atBottomCenterOf(lurePos),mimicked)) lurePos = null;
            boolean allowEcho = !ServerConfig.SPEC.isLoaded() || ServerConfig.IMPOSTOR_CHAT_ECHO_HISTORY_ENABLED.get();
            String msg = buildNaturalFakeChat(sp, mimicked, lurePos, sp.getRandom(), allowEcho);
            String expectedLure = lurePos != null
                    ? ("来下 " + lurePos.getX() + " " + lurePos.getY() + " " + lurePos.getZ()) : null;
            if (expectedLure != null && msg.equals(expectedLure)) {
                ImpostorEntity decoy = ModEntities.IMPOSTOR.get().create(sl);
                if (decoy != null) {
                    decoy.copyFullAppearanceFrom(mimicked, actorName);
                    decoy.setDecoyLure(true);
                    decoy.setBehaviorMode(ImpostorEntity.BehaviorMode.FAKE_AFK_DECOY);
                    decoy.moveTo(lurePos.getX() + 0.5, lurePos.getY(), lurePos.getZ() + 0.5, sp.getYRot(), 0.0f);
                    if (!sl.addFreshEntity(decoy)) return;
                } else return;
            }
            List<ServerPlayer> recs = collectRecipientsForFakeChat(server, sp, mimicked.getUUID());
            ImpostorFakeUiPacket pkt = new ImpostorFakeUiPacket(ImpostorFakeUiPacket.Kind.FAKE_CHAT, actorName, msg, 0);
            List<UUID> recIds = new ArrayList<>();
            for (ServerPlayer r : recs) {
                ModNetwork.sendToPlayer(r, pkt);
                recIds.add(r.getUUID());
            }
            if (sp.getRandom().nextFloat() < 0.18f && !recIds.isEmpty()) {
                pendingEchoRepeat = new PendingEchoRepeat(gameTick + 60L, actorName, msg, recIds);
            }
        } else if (roll == 3) {
            ModNetwork.sendToPlayer(sp, new ImpostorFakeUiPacket(ImpostorFakeUiPacket.Kind.FAKE_TAB_ENTRY, actorName, "", 1));
        } else {
            ModNetwork.sendToPlayer(sp, new ImpostorFakeUiPacket(ImpostorFakeUiPacket.Kind.SCREEN_PEEK_PULSE, actorName, "", 1));
        }
    }

    @Nullable
    private static BlockPos findDarkCaveLureSpotNear(ServerLevel sl, ServerPlayer anchor) {
        BlockPos best = null;
        for (int attempt = 0; attempt < 8; attempt++) {
            BlockPos cand = BlockPos.containing(pickUncannySpawnPos(sl, anchor, false));
            if (isSolidSpawnSpot(sl, cand)
                    && sl.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, cand) <= 3
                    && sl.getBrightness(net.minecraft.world.level.LightLayer.SKY, cand) <= 2) {
                best = cand;
                break;
            }
        }
        return best;
    }

    private static final class ImpostorUncannyMerchant implements Merchant {

        private final ImpostorEntity imp;
        private final ServerLevel sl;
        @Nullable
        private Player tradingPlayer;
        private final MerchantOffers offers = new MerchantOffers();
        private final MerchantOffer eerieOffer;

        private ImpostorUncannyMerchant(ImpostorEntity imp, ServerLevel sl, ServerPlayer opener) {
            this.imp = imp;
            this.sl = sl;
            this.tradingPlayer = opener;
            this.offers.add(new MerchantOffer(
                    new net.minecraft.world.item.trading.ItemCost(Items.EMERALD, 1),
                    new ItemStack(Items.BREAD, 3),
                    6, 1, 0.05f));
            this.offers.add(new MerchantOffer(
                    new net.minecraft.world.item.trading.ItemCost(Items.EMERALD, 1),
                    new ItemStack(Items.TORCH, 2),
                    4, 1, 0.05f));
            ItemStack creepyPaper = new ItemStack(Items.PAPER, 1);
            StackData.setHoverName(creepyPaper, Component.literal("别回头 · " + opener.getGameProfile().getName())
                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
            this.eerieOffer = new MerchantOffer(
                    new net.minecraft.world.item.trading.ItemCost(Items.EMERALD, 1),
                    creepyPaper,
                    1, 0, 0.0f);
            this.offers.add(this.eerieOffer);
        }

        @Override
        public void openTradingScreen(Player opener, Component title, int merchantLevel) {
            OptionalInt opt = opener.openMenu(new SimpleMenuProvider(
                    (containerId, inv, ply) -> new MerchantMenu(containerId, inv, this) {
                        @Override
                        public boolean stillValid(Player viewer) {
                            return super.stillValid(viewer)
                                    && imp.isAlive()
                                    && !imp.isRemoved()
                                    && !imp.isExposed()
                                    && imp.level() == viewer.level()
                                    && viewer.distanceToSqr(imp) <= 64.0;
                        }
                    }, title));
            if (opt.isPresent()) {
                MerchantOffers list = this.getOffers();
                if (!list.isEmpty()) {
                    opener.sendMerchantOffers(opt.getAsInt(), list, merchantLevel,
                            this.getVillagerXp(), this.showProgressBar(), this.canRestock());
                }
            }
        }

        @Override
        public void setTradingPlayer(@Nullable Player player) {
            this.tradingPlayer = player;
        }

        @Nullable
        @Override
        public Player getTradingPlayer() {
            return this.tradingPlayer;
        }

        @Override
        public MerchantOffers getOffers() {
            return this.offers;
        }

        @Override
        public void overrideOffers(MerchantOffers offers) {
        }

        @Override
        public void notifyTrade(MerchantOffer offer) {
            offer.increaseUses();
            ServerPlayer trader = this.tradingPlayer instanceof ServerPlayer sp ? sp : null;
            if (!this.imp.isAlive() || this.imp.isRemoved() || this.imp.isExposed()
                    || trader == null || this.imp.level() != trader.level() || trader.distanceToSqr(this.imp) > 64.0) {
                if (trader != null && trader.containerMenu instanceof MerchantMenu) {
                    sl.getServer().execute(() -> {
                        if (trader.containerMenu instanceof MerchantMenu) {
                            trader.closeContainer();
                        }
                    });
                }
                return;
            }
            if (offer == this.eerieOffer) {
                this.imp.getNavigation().stop();
                this.imp.triggerCausalMutation(
                        ImpostorEntity.MUT_JAW_UNHINGE | ImpostorEntity.MUT_MULTI_EYES,
                        28, false, false);
                this.imp.getLookControl().setLookAt(trader.getX(), trader.getEyeY(), trader.getZ(), 180.0f, 90.0f);
                sl.getServer().execute(() -> {
                    if (trader.containerMenu instanceof MerchantMenu) {
                        trader.closeContainer();
                    }
                });
                sl.playSound(null, this.imp.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.HOSTILE, 0.85f, 0.42f);
                sl.playSound(null, this.imp.blockPosition(), SoundEvents.BONE_BLOCK_STEP, SoundSource.HOSTILE, 0.55f, 0.48f);
            } else {
                sl.playSound(null, this.imp.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.8f, 0.96f);
            }
        }

        @Override
        public void notifyTradeUpdated(ItemStack stack) {
        }

        @Override
        public int getVillagerXp() {
            return 0;
        }

        @Override
        public void overrideXp(int xp) {
        }

        @Override
        public boolean showProgressBar() {
            return false;
        }

        @Override
        public SoundEvent getNotifyTradeSound() {
            return SoundEvents.VILLAGER_TRADE;
        }

        @Override
        public boolean isClientSide() {
            return false;
        }
    }
}
