package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.block.MinedEntityBlockEntity;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.MinedEntityBlockItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks Players who have been mined with block hardness into a live {@link MinedEntityBlockItem} / {@link MinedEntityBlockEntity}.
 * Keeps the victim tethered to whichever dropped ItemEntity, carrier Player, placed MinedEntityBlock, or Container holds their token,
 * while providing struggle break-free, Concept Knife release, and anti-dupe / anti-softlock safety nets.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class PlayerBlockCaptivityManager {

    public static final String KEY_MINED_AS_BLOCK = "player:mined_as_block";
    public static final String TAG_CAPTURED_TOKEN = "capturedPlayerToken";
    public static final String TAG_LIVE_CAPTURED_PLAYER = "liveCapturedPlayer";

    public static final int STRUGGLE_REQUIRED_TICKS = 60;
    public static final int STRUGGLE_GRACE_TICKS = 10;
    public static final int MISSING_RELEASE_TICKS = 40;

    private static final Set<RelativeMovement> KEEP_ROTATION = EnumSet.of(RelativeMovement.Y_ROT, RelativeMovement.X_ROT);

    public enum HostKind {
        ITEM_ENTITY,
        CARRIER_PLAYER,
        PLACED_BLOCK,
        CONTAINER_BLOCK
    }

    public static final class CaptivityRecord {
        public final UUID playerUuid;
        public final UUID token;
        public final String mimicBlockId;
        public final boolean selfMined;
        public WeakReference<ServerPlayer> victimRef;

        public HostKind hostKind;
        public ResourceKey<Level> dimension;
        public double anchorX;
        public double anchorY;
        public double anchorZ;
        public float anchorYaw;

        @Nullable
        public UUID itemEntityUuid;
        @Nullable
        public UUID carrierUuid;
        public WeakReference<ServerPlayer> carrierRef = new WeakReference<>(null);
        public String carrierName = "";
        @Nullable
        public BlockPos blockPos;

        public int ageTicks;
        public int struggleTicks;
        public int missingTicks;

        private CaptivityRecord(ServerPlayer victim, UUID token, String mimicBlockId, boolean selfMined,
                                ResourceKey<Level> dimension, double anchorX, double anchorY, double anchorZ, float anchorYaw) {
            this.playerUuid = victim.getUUID();
            this.token = token;
            this.mimicBlockId = mimicBlockId == null || mimicBlockId.isEmpty() ? "minecraft:stone" : mimicBlockId;
            this.selfMined = selfMined;
            this.victimRef = new WeakReference<>(victim);
            this.hostKind = HostKind.ITEM_ENTITY;
            this.dimension = dimension;
            this.anchorX = anchorX;
            this.anchorY = anchorY;
            this.anchorZ = anchorZ;
            this.anchorYaw = anchorYaw;
        }
    }

    private static final Map<UUID, CaptivityRecord> ACTIVE_BY_PLAYER = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> TOKEN_TO_PLAYER = new ConcurrentHashMap<>();

    private PlayerBlockCaptivityManager() {
    }

    public static boolean isPlayerBlockified(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        if (!player.level().isClientSide && ACTIVE_BY_PLAYER.containsKey(player.getUUID())) {
            return true;
        }
        return SeveredCapabilityProvider.get(player)
                .map(c -> c.hasSeveredKey(KEY_MINED_AS_BLOCK))
                .orElse(false);
    }

    @Nullable
    public static CaptivityRecord getRecord(@Nullable UUID playerUuid) {
        return playerUuid != null ? ACTIVE_BY_PLAYER.get(playerUuid) : null;
    }

    @Nullable
    public static UUID extractToken(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof MinedEntityBlockItem)) {
            return null;
        }
        CompoundTag bet = BlockItem.getBlockEntityData(stack);
        if (bet != null && bet.hasUUID(TAG_CAPTURED_TOKEN)) {
            return bet.getUUID(TAG_CAPTURED_TOKEN);
        }
        return null;
    }

    public static boolean isLiveCapturedPlayerBlock(@Nullable Level level, @Nullable MinedEntityBlockEntity be) {
        if (be == null) {
            return false;
        }
        UUID token = be.getCapturedPlayerToken();
        if (token == null) {
            return false;
        }
        if (level != null && !level.isClientSide) {
            return TOKEN_TO_PLAYER.containsKey(token);
        }
        return true;
    }

    public static void beginCaptivity(ServerLevel level, ServerPlayer victim, @Nullable ServerPlayer miner,
                                      ItemEntity droppedItemEntity, UUID token, String mimicBlockId) {
        if (victim == null || token == null || droppedItemEntity == null) {
            return;
        }
        MinecraftServer server = level.getServer();
        if (ACTIVE_BY_PLAYER.containsKey(victim.getUUID())) {
            releasePlayer(server, victim.getUUID(), level, victim.getX(), victim.getY(), victim.getZ(), true, null);
        }

        victim.stopRiding();
        victim.ejectPassengers();
        victim.closeContainer();

        SeveredCapabilityProvider.get(victim).ifPresent(cap -> {
            cap.addSeveredKey(KEY_MINED_AS_BLOCK);
            cap.setEntityMineProgress(0.0f);
            SeveredCapabilityProvider.syncToPersistentData(victim, cap);
            ConceptKnifeDispatcher.syncSever(victim);
        });

        applyCaptivePhysics(victim);

        boolean selfMined = (miner == null || miner == victim);
        CaptivityRecord rec = new CaptivityRecord(
                victim, token, mimicBlockId, selfMined,
                level.dimension(),
                droppedItemEntity.getX(), droppedItemEntity.getY(), droppedItemEntity.getZ(),
                victim.getYRot()
        );
        rec.hostKind = HostKind.ITEM_ENTITY;
        rec.itemEntityUuid = droppedItemEntity.getUUID();

        ACTIVE_BY_PLAYER.put(victim.getUUID(), rec);
        TOKEN_TO_PLAYER.put(token, victim.getUUID());

        victim.displayClientMessage(
                Component.literal("⛏ 你已被彻底挖成实体方块！正作为掉落物留在原地（长按 [Shift] 可从内部挣脱）")
                        .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                true);
        if (miner != null && miner != victim) {
            miner.displayClientMessage(
                    Component.literal("⛏ 成功将玩家「" + victim.getDisplayName().getString()
                                    + "」完整挖成了活体 3D 方块！捡起并摆下后可用【OOB-概念刀】释放")
                            .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                    true);
        }
    }

    public static void onTokenJoinedAsItemEntity(ServerLevel level, ItemEntity ie, UUID token) {
        UUID playerUuid = TOKEN_TO_PLAYER.get(token);
        CaptivityRecord rec = playerUuid != null ? ACTIVE_BY_PLAYER.get(playerUuid) : null;
        if (rec == null) {
            return;
        }
        rec.hostKind = HostKind.ITEM_ENTITY;
        rec.dimension = level.dimension();
        rec.itemEntityUuid = ie.getUUID();
        rec.carrierUuid = null;
        rec.carrierRef = new WeakReference<>(null);
        rec.carrierName = "";
        rec.blockPos = null;
        rec.anchorX = ie.getX();
        rec.anchorY = ie.getY();
        rec.anchorZ = ie.getZ();
        rec.missingTicks = 0;
    }

    public static void onTokenPickedUpByPlayer(UUID token, ServerPlayer picker) {
        UUID playerUuid = TOKEN_TO_PLAYER.get(token);
        CaptivityRecord rec = playerUuid != null ? ACTIVE_BY_PLAYER.get(playerUuid) : null;
        if (rec == null || picker == null) {
            return;
        }
        if (picker.getUUID().equals(rec.playerUuid)) {
            return;
        }
        rec.hostKind = HostKind.CARRIER_PLAYER;
        rec.dimension = picker.serverLevel().dimension();
        rec.itemEntityUuid = null;
        rec.blockPos = null;
        rec.carrierUuid = picker.getUUID();
        rec.carrierRef = new WeakReference<>(picker);
        rec.carrierName = picker.getDisplayName().getString();
        rec.anchorX = picker.getX();
        rec.anchorY = picker.getY();
        rec.anchorZ = picker.getZ();
        rec.missingTicks = 0;

        ServerPlayer victim = resolveVictim(picker.serverLevel().getServer(), rec);
        if (victim != null) {
            victim.displayClientMessage(
                    Component.literal("⛏ 你的方块形态被「" + rec.carrierName + "」捡起并揣进了背包！")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    true);
        }
        picker.displayClientMessage(
                Component.literal("⛏ 你捡起了活体玩家方块「" + (victim != null ? victim.getDisplayName().getString() : "玩家") + "」！")
                        .withStyle(ChatFormatting.AQUA),
                true);
    }

    public static void onTokenPlacedAsBlock(ServerLevel level, BlockPos pos, MinedEntityBlockEntity be) {
        UUID token = be.getCapturedPlayerToken();
        if (token == null) {
            return;
        }
        UUID playerUuid = TOKEN_TO_PLAYER.get(token);
        CaptivityRecord rec = playerUuid != null ? ACTIVE_BY_PLAYER.get(playerUuid) : null;
        if (rec == null) {
            return;
        }
        rec.hostKind = HostKind.PLACED_BLOCK;
        rec.dimension = level.dimension();
        rec.itemEntityUuid = null;
        rec.carrierUuid = null;
        rec.carrierRef = new WeakReference<>(null);
        rec.carrierName = "";
        rec.blockPos = pos.immutable();
        rec.anchorX = pos.getX() + 0.5;
        rec.anchorY = pos.getY() + 0.05;
        rec.anchorZ = pos.getZ() + 0.5;
        rec.anchorYaw = be.getFacingYaw();
        rec.missingTicks = 0;

        ServerPlayer victim = resolveVictim(level.getServer(), rec);
        if (victim != null) {
            victim.displayClientMessage(
                    Component.literal(String.format("⛏ 你已被摆放在 (%d, %d, %d) 化作实体方块雕像！",
                            pos.getX(), pos.getY(), pos.getZ()))
                            .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD),
                    true);
        }
    }

    public static boolean releasePlayerFromBlock(ServerLevel level, BlockPos pos, MinedEntityBlockEntity be, @Nullable Player rescuer) {
        UUID token = be.getCapturedPlayerToken();
        if (token == null) {
            return false;
        }
        UUID playerUuid = TOKEN_TO_PLAYER.get(token);
        if (playerUuid == null) {
            return false;
        }
        ServerPlayer victim = resolveVictim(level.getServer(), ACTIVE_BY_PLAYER.get(playerUuid));
        String victimName = victim != null ? victim.getDisplayName().getString() : be.getEntityName();
        be.setCapturedPlayerToken(null);
        level.removeBlock(pos, false);
        level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                20, 0.35, 0.45, 0.35, 0.08);
        level.playSound(null, pos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 0.9f, 1.3f);

        releasePlayer(
                level.getServer(), playerUuid, level,
                pos.getX() + 0.5, pos.getY() + 0.05, pos.getZ() + 0.5,
                false,
                Component.literal("✦ 你的方块化特性被概念刀剥离，重新恢复为自由之身！")
                        .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
        );

        if (rescuer != null) {
            rescuer.displayClientMessage(
                    Component.literal("✦ 已切掉玩家「" + victimName + "」的方块化特性，使其恢复人形！")
                            .withStyle(ChatFormatting.AQUA),
                    true);
        }
        return true;
    }

    public static void releasePlayer(@Nullable MinecraftServer server, UUID playerUuid,
                                     @Nullable ServerLevel targetLevel, double rx, double ry, double rz,
                                     boolean removeHost, @Nullable Component msg) {
        CaptivityRecord rec = ACTIVE_BY_PLAYER.remove(playerUuid);
        if (rec != null) {
            TOKEN_TO_PLAYER.remove(rec.token);
            if (removeHost && server != null) {
                removeHostTokenArtifacts(server, rec);
            }
        }

        ServerPlayer sp = resolveVictim(server, rec);
        if (sp == null && server != null) {
            sp = server.getPlayerList().getPlayer(playerUuid);
        }
        if (sp == null) {
            return;
        }

        final ServerPlayer freed = sp;
        SeveredCapabilityProvider.get(freed).ifPresent(cap -> {
            cap.getSeveredKeys().remove(KEY_MINED_AS_BLOCK);
            cap.removeBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS);
            cap.setEntityMineProgress(0.0f);
            SeveredCapabilityProvider.syncToPersistentData(freed, cap);
            ConceptKnifeDispatcher.syncSever(freed);
        });

        restoreNormalPhysics(freed);

        ServerLevel dest = targetLevel != null ? targetLevel : freed.serverLevel();
        double safeX = Double.isFinite(rx) ? rx : freed.getX();
        double safeY = Double.isFinite(ry) ? ry : freed.getY();
        double safeZ = Double.isFinite(rz) ? rz : freed.getZ();
        teleportKeepLook(freed, dest, safeX, safeY, safeZ, true);

        BlockPos bp = BlockPos.containing(safeX, safeY, safeZ);
        dest.sendParticles(ParticleTypes.END_ROD, safeX, safeY + 0.9, safeZ, 18, 0.35, 0.45, 0.35, 0.07);
        dest.playSound(null, bp, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.85f, 1.25f);
        if (msg != null) {
            freed.displayClientMessage(msg, true);
        }
    }

    public static void tickAll(@Nullable MinecraftServer server) {
        if (server == null || ACTIVE_BY_PLAYER.isEmpty()) {
            return;
        }
        for (CaptivityRecord rec : new ArrayList<>(ACTIVE_BY_PLAYER.values())) {
            tickRecord(server, rec);
        }
    }

    private static void tickRecord(MinecraftServer server, CaptivityRecord rec) {
        ServerPlayer sp = resolveVictim(server, rec);
        if (sp == null || sp.isRemoved() || !sp.isAlive()) {
            ACTIVE_BY_PLAYER.remove(rec.playerUuid);
            TOKEN_TO_PLAYER.remove(rec.token);
            return;
        }

        rec.ageTicks++;

        boolean located = verifyCurrentHost(server, rec);
        if (!located) {
            located = relocateToken(server, rec);
        }
        if (!located) {
            rec.missingTicks++;
            if (rec.missingTicks > MISSING_RELEASE_TICKS) {
                ServerLevel fallbackLevel = server.getLevel(rec.dimension);
                if (fallbackLevel == null) {
                    fallbackLevel = sp.serverLevel();
                }
                releasePlayer(
                        server, rec.playerUuid, fallbackLevel,
                        rec.anchorX, rec.anchorY + 0.25, rec.anchorZ,
                        false,
                        Component.literal("✦ 方块载体已消失/被毁，你重新凝聚回实体形态！")
                                .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
                );
                return;
            }
        } else {
            rec.missingTicks = 0;
        }

        ServerLevel hostLevel = server.getLevel(rec.dimension);
        if (hostLevel == null) {
            hostLevel = sp.serverLevel();
        }

        applyCaptivePhysics(sp);
        sp.stopRiding();

        double targetY = rec.hostKind == HostKind.PLACED_BLOCK ? rec.anchorY : rec.anchorY;
        teleportKeepLook(sp, hostLevel, rec.anchorX, targetY, rec.anchorZ, false);

        // Struggle break-free mechanic (hold Shift for 3s)
        if (rec.ageTicks >= STRUGGLE_GRACE_TICKS && sp.isShiftKeyDown()) {
            rec.struggleTicks++;
            if (rec.struggleTicks % 10 == 0) {
                BlockState mimic = EntityBlockMiningHandler.resolveMimicState(rec.mimicBlockId);
                hostLevel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, mimic),
                        rec.anchorX, rec.anchorY + 0.35, rec.anchorZ,
                        8, 0.25, 0.25, 0.25, 0.06);
                hostLevel.playSound(null, BlockPos.containing(rec.anchorX, rec.anchorY, rec.anchorZ),
                        mimic.getSoundType().getHitSound(), SoundSource.BLOCKS, 0.8f, 0.9f + (rec.struggleTicks / (float) STRUGGLE_REQUIRED_TICKS) * 0.4f);
            }
            if (rec.struggleTicks >= STRUGGLE_REQUIRED_TICKS) {
                ServerPlayer carrier = resolveCarrier(server, rec);
                if (carrier != null && carrier != sp) {
                    carrier.displayClientMessage(
                            Component.literal("💥 你携带的玩家方块「" + sp.getDisplayName().getString() + "」从内部震碎逃脱了！")
                                    .withStyle(ChatFormatting.RED),
                            true);
                }
                releasePlayer(
                        server, rec.playerUuid, hostLevel,
                        rec.anchorX, rec.anchorY + 0.15, rec.anchorZ,
                        true,
                        Component.literal("💥 你从方块内部震碎了束缚，恢复了自由之身！")
                                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                );
                return;
            }
        } else {
            rec.struggleTicks = Math.max(0, rec.struggleTicks - 2);
        }

        if (rec.struggleTicks > 0 || rec.ageTicks % 10 == 0) {
            sendHostStatusActionbar(sp, rec);
        }
    }

    private static void sendHostStatusActionbar(ServerPlayer sp, CaptivityRecord rec) {
        String stateText = switch (rec.hostKind) {
            case ITEM_ENTITY -> "正在地上作为掉落物块滚动";
            case CARRIER_PLAYER -> "正被「" + (rec.carrierName.isEmpty() ? "其他玩家" : rec.carrierName) + "」揣在背包里";
            case PLACED_BLOCK -> rec.blockPos != null
                    ? String.format("正被摆在 (%d, %d, %d) 当作雕像方块", rec.blockPos.getX(), rec.blockPos.getY(), rec.blockPos.getZ())
                    : "正被摆成实体方块雕像";
            case CONTAINER_BLOCK -> rec.blockPos != null
                    ? String.format("正被塞在 (%d, %d, %d) 的容器方块内", rec.blockPos.getX(), rec.blockPos.getY(), rec.blockPos.getZ())
                    : "正被塞在箱子容器内";
        };
        if (rec.struggleTicks > 0) {
            int pct = Math.min(100, Math.round((rec.struggleTicks * 100.0f) / STRUGGLE_REQUIRED_TICKS));
            int bars = Math.min(10, Math.round((rec.struggleTicks * 10.0f) / STRUGGLE_REQUIRED_TICKS));
            String bar = "█".repeat(bars) + "░".repeat(10 - bars);
            sp.displayClientMessage(
                    Component.literal("⛏ 方块化挣脱中 " + bar + " " + pct + "% · " + stateText)
                            .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD),
                    true);
        } else {
            sp.displayClientMessage(
                    Component.literal("⛏ [方块化态] " + stateText + "（长按 [Shift] 挣脱）")
                            .withStyle(ChatFormatting.AQUA),
                    true);
        }
    }

    private static boolean verifyCurrentHost(MinecraftServer server, CaptivityRecord rec) {
        ServerLevel level = server.getLevel(rec.dimension);
        switch (rec.hostKind) {
            case ITEM_ENTITY -> {
                if (level != null && rec.itemEntityUuid != null) {
                    Entity e = level.getEntity(rec.itemEntityUuid);
                    if (e instanceof ItemEntity ie && ie.isAlive() && !ie.getItem().isEmpty()
                            && rec.token.equals(extractToken(ie.getItem()))) {
                        rec.anchorX = ie.getX();
                        rec.anchorY = ie.getY();
                        rec.anchorZ = ie.getZ();
                        return true;
                    }
                }
                return false;
            }
            case CARRIER_PLAYER -> {
                ServerPlayer carrier = resolveCarrier(server, rec);
                if (carrier != null && carrier.isAlive() && !carrier.isRemoved() && playerHoldsToken(carrier, rec.token)) {
                    rec.dimension = carrier.serverLevel().dimension();
                    rec.carrierName = carrier.getDisplayName().getString();
                    rec.anchorX = carrier.getX();
                    rec.anchorY = carrier.getY();
                    rec.anchorZ = carrier.getZ();
                    return true;
                }
                return false;
            }
            case PLACED_BLOCK -> {
                if (level != null && rec.blockPos != null && level.isLoaded(rec.blockPos)) {
                    if (level.getBlockEntity(rec.blockPos) instanceof MinedEntityBlockEntity be
                            && rec.token.equals(be.getCapturedPlayerToken())) {
                        rec.anchorX = rec.blockPos.getX() + 0.5;
                        rec.anchorY = rec.blockPos.getY() + 0.05;
                        rec.anchorZ = rec.blockPos.getZ() + 0.5;
                        rec.anchorYaw = be.getFacingYaw();
                        return true;
                    }
                }
                return false;
            }
            case CONTAINER_BLOCK -> {
                if (level != null && rec.blockPos != null && level.isLoaded(rec.blockPos)) {
                    BlockEntity be = level.getBlockEntity(rec.blockPos);
                    if (be != null && blockEntityContainsToken(be, rec.token)) {
                        rec.anchorX = rec.blockPos.getX() + 0.5;
                        rec.anchorY = rec.blockPos.getY() + 0.2;
                        rec.anchorZ = rec.blockPos.getZ() + 0.5;
                        return true;
                    }
                }
                return false;
            }
        }
        return false;
    }

    private static boolean relocateToken(MinecraftServer server, CaptivityRecord rec) {
        // 1. Check all online players (+ carrierRef)
        for (ServerPlayer online : server.getPlayerList().getPlayers()) {
            if (!online.getUUID().equals(rec.playerUuid) && playerHoldsToken(online, rec.token)) {
                rec.hostKind = HostKind.CARRIER_PLAYER;
                rec.dimension = online.serverLevel().dimension();
                rec.itemEntityUuid = null;
                rec.blockPos = null;
                rec.carrierUuid = online.getUUID();
                rec.carrierRef = new WeakReference<>(online);
                rec.carrierName = online.getDisplayName().getString();
                rec.anchorX = online.getX();
                rec.anchorY = online.getY();
                rec.anchorZ = online.getZ();
                return true;
            }
        }
        ServerPlayer cachedCarrier = rec.carrierRef.get();
        if (cachedCarrier != null && cachedCarrier.isAlive() && !cachedCarrier.isRemoved()
                && !cachedCarrier.getUUID().equals(rec.playerUuid)
                && playerHoldsToken(cachedCarrier, rec.token)) {
            rec.hostKind = HostKind.CARRIER_PLAYER;
            rec.dimension = cachedCarrier.serverLevel().dimension();
            rec.itemEntityUuid = null;
            rec.blockPos = null;
            rec.carrierUuid = cachedCarrier.getUUID();
            rec.carrierName = cachedCarrier.getDisplayName().getString();
            rec.anchorX = cachedCarrier.getX();
            rec.anchorY = cachedCarrier.getY();
            rec.anchorZ = cachedCarrier.getZ();
            return true;
        }

        // 2. Search nearby ItemEntities, MinedEntityBlocks, and Containers around last anchor
        ServerLevel level = server.getLevel(rec.dimension);
        if (level != null) {
            AABB box = new AABB(rec.anchorX, rec.anchorY, rec.anchorZ, rec.anchorX, rec.anchorY, rec.anchorZ).inflate(8.0);
            for (ItemEntity ie : level.getEntitiesOfClass(ItemEntity.class, box, Entity::isAlive)) {
                if (rec.token.equals(extractToken(ie.getItem()))) {
                    onTokenJoinedAsItemEntity(level, ie, rec.token);
                    return true;
                }
            }
            BlockPos center = BlockPos.containing(rec.anchorX, rec.anchorY, rec.anchorZ);
            for (BlockPos p : BlockPos.betweenClosed(center.offset(-6, -6, -6), center.offset(6, 6, 6))) {
                if (!level.isLoaded(p)) {
                    continue;
                }
                BlockEntity be = level.getBlockEntity(p);
                if (be instanceof MinedEntityBlockEntity me && rec.token.equals(me.getCapturedPlayerToken())) {
                    onTokenPlacedAsBlock(level, p, me);
                    return true;
                }
                if (be != null && blockEntityContainsToken(be, rec.token)) {
                    rec.hostKind = HostKind.CONTAINER_BLOCK;
                    rec.dimension = level.dimension();
                    rec.itemEntityUuid = null;
                    rec.carrierUuid = null;
                    rec.carrierRef = new WeakReference<>(null);
                    rec.carrierName = "";
                    rec.blockPos = p.immutable();
                    rec.anchorX = p.getX() + 0.5;
                    rec.anchorY = p.getY() + 0.2;
                    rec.anchorZ = p.getZ() + 0.5;
                    return true;
                }
            }
        }
        return false;
    }

    private static void removeHostTokenArtifacts(MinecraftServer server, CaptivityRecord rec) {
        // 1. Remove matching placed block or container slot if tracked
        ServerLevel hostLevel = server.getLevel(rec.dimension);
        if (hostLevel != null && rec.blockPos != null && hostLevel.isLoaded(rec.blockPos)) {
            BlockEntity be = hostLevel.getBlockEntity(rec.blockPos);
            if (be instanceof MinedEntityBlockEntity me && rec.token.equals(me.getCapturedPlayerToken())) {
                me.setCapturedPlayerToken(null);
                hostLevel.removeBlock(rec.blockPos, false);
            } else if (be != null) {
                removeTokenFromBlockEntity(be, rec.token);
            }
        }

        // 2. Remove matching ItemEntity
        if (hostLevel != null) {
            if (rec.itemEntityUuid != null) {
                Entity e = hostLevel.getEntity(rec.itemEntityUuid);
                if (e instanceof ItemEntity ie && rec.token.equals(extractToken(ie.getItem()))) {
                    ie.discard();
                }
            }
            AABB box = new AABB(rec.anchorX, rec.anchorY, rec.anchorZ, rec.anchorX, rec.anchorY, rec.anchorZ).inflate(10.0);
            for (ItemEntity ie : hostLevel.getEntitiesOfClass(ItemEntity.class, box, Entity::isAlive)) {
                if (rec.token.equals(extractToken(ie.getItem()))) {
                    ie.discard();
                }
            }
        }

        // 3. Remove matching stack from online players + carrierRef
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            removeTokenFromPlayerInventory(p, rec.token);
        }
        ServerPlayer cachedCarrier = rec.carrierRef.get();
        if (cachedCarrier != null) {
            removeTokenFromPlayerInventory(cachedCarrier, rec.token);
        }
    }

    private static boolean playerHoldsToken(ServerPlayer player, UUID token) {
        if (token.equals(extractToken(player.containerMenu.getCarried()))) {
            return true;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (token.equals(extractToken(player.getInventory().getItem(i)))) {
                return true;
            }
        }
        return false;
    }

    private static void removeTokenFromPlayerInventory(ServerPlayer player, UUID token) {
        if (token.equals(extractToken(player.containerMenu.getCarried()))) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
        }
        boolean changed = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (token.equals(extractToken(st))) {
                player.getInventory().setItem(i, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (changed) {
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
        }
    }

    private static boolean blockEntityContainsToken(BlockEntity be, UUID token) {
        if (be instanceof Container cont) {
            for (int i = 0; i < cont.getContainerSize(); i++) {
                if (token.equals(extractToken(cont.getItem(i)))) {
                    return true;
                }
            }
        }
        var capOpt = be.getCapability(ForgeCapabilities.ITEM_HANDLER);
        if (capOpt.isPresent()) {
            IItemHandler handler = capOpt.orElseThrow(IllegalStateException::new);
            for (int i = 0; i < handler.getSlots(); i++) {
                if (token.equals(extractToken(handler.getStackInSlot(i)))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void removeTokenFromBlockEntity(BlockEntity be, UUID token) {
        if (be instanceof Container cont) {
            for (int i = 0; i < cont.getContainerSize(); i++) {
                if (token.equals(extractToken(cont.getItem(i)))) {
                    cont.setItem(i, ItemStack.EMPTY);
                    be.setChanged();
                }
            }
        }
        var capOpt = be.getCapability(ForgeCapabilities.ITEM_HANDLER);
        if (capOpt.isPresent()) {
            IItemHandler handler = capOpt.orElseThrow(IllegalStateException::new);
            for (int i = 0; i < handler.getSlots(); i++) {
                if (token.equals(extractToken(handler.getStackInSlot(i)))) {
                    handler.extractItem(i, Integer.MAX_VALUE, false);
                    be.setChanged();
                }
            }
        }
    }

    @Nullable
    private static ServerPlayer resolveVictim(@Nullable MinecraftServer server, @Nullable CaptivityRecord rec) {
        if (rec == null) {
            return null;
        }
        if (server != null) {
            ServerPlayer online = server.getPlayerList().getPlayer(rec.playerUuid);
            if (online != null) {
                rec.victimRef = new WeakReference<>(online);
                return online;
            }
        }
        return rec.victimRef.get();
    }

    @Nullable
    private static ServerPlayer resolveCarrier(@Nullable MinecraftServer server, @Nullable CaptivityRecord rec) {
        if (rec == null || rec.carrierUuid == null) {
            return null;
        }
        if (server != null) {
            ServerPlayer online = server.getPlayerList().getPlayer(rec.carrierUuid);
            if (online != null) {
                rec.carrierRef = new WeakReference<>(online);
                return online;
            }
        }
        return rec.carrierRef.get();
    }

    private static void applyCaptivePhysics(ServerPlayer sp) {
        sp.setInvisible(true);
        sp.setInvulnerable(true);
        sp.setNoGravity(true);
        sp.noPhysics = true;
        sp.setDeltaMovement(Vec3.ZERO);
        sp.fallDistance = 0.0f;
    }

    private static void restoreNormalPhysics(ServerPlayer sp) {
        sp.setInvisible(false);
        sp.setNoGravity(false);
        sp.noPhysics = false;
        sp.setInvulnerable(sp.isCreative() || sp.isSpectator());
        sp.setDeltaMovement(Vec3.ZERO);
        sp.fallDistance = 0.0f;
    }

    private static void teleportKeepLook(ServerPlayer sp, ServerLevel dest, double x, double y, double z, boolean forceClientSync) {
        if (sp.serverLevel() != dest) {
            sp.teleportTo(dest, x, y, z, sp.getYRot(), sp.getXRot());
            return;
        }
        double distSq = sp.distanceToSqr(x, y, z);
        sp.setPos(x, y, z);
        if (sp.connection != null && !(sp instanceof FakePlayer) && (forceClientSync || distSq > 0.0025)) {
            sp.connection.teleport(x, y, z, 0.0f, 0.0f, KEEP_ROTATION);
        }
    }

    // =========================================================================
    // EVENT HOOKS
    // =========================================================================

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            tickAll(event.getServer());
        }
    }

    @SubscribeEvent
    public static void onItemJoinWorld(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel sl) || !(event.getEntity() instanceof ItemEntity ie)) {
            return;
        }
        UUID token = extractToken(ie.getItem());
        if (token != null && TOKEN_TO_PLAYER.containsKey(token)) {
            onTokenJoinedAsItemEntity(sl, ie, token);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityItemPickup(EntityItemPickupEvent event) {
        Player picker = event.getEntity();
        if (isPlayerBlockified(picker)) {
            event.setCanceled(true);
            return;
        }
        if (picker instanceof ServerPlayer sp) {
            UUID token = extractToken(event.getItem().getItem());
            if (token != null && TOKEN_TO_PLAYER.containsKey(token)) {
                onTokenPickedUpByPlayer(token, sp);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (isPlayerBlockified(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (isPlayerBlockified(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (isPlayerBlockified(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (isPlayerBlockified(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (isPlayerBlockified(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttackEntity(AttackEntityEvent event) {
        if (isPlayerBlockified(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onItemToss(ItemTossEvent event) {
        if (isPlayerBlockified(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingAttackEvent event) {
        if (event.getEntity() instanceof Player p && isPlayerBlockified(p)
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof Player p && isPlayerBlockified(p)
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (event.getNewTarget() instanceof Player p && isPlayerBlockified(p)) {
            event.setNewTarget(null);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer sp
                && ACTIVE_BY_PLAYER.containsKey(sp.getUUID())) {
            releasePlayer(sp.getServer(), sp.getUUID(), sp.serverLevel(), sp.getX(), sp.getY(), sp.getZ(), true, null);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        MinecraftServer server = sp.getServer();
        UUID uid = sp.getUUID();

        // 1. If the captive player themselves logs out, release cleanly
        if (ACTIVE_BY_PLAYER.containsKey(uid)) {
            releasePlayer(server, uid, sp.serverLevel(), sp.getX(), sp.getY(), sp.getZ(), true, null);
        }

        // 2. If a carrier logs out holding captive players, release those captives safely at carrier coords
        List<CaptivityRecord> carried = new ArrayList<>();
        for (CaptivityRecord rec : ACTIVE_BY_PLAYER.values()) {
            if (uid.equals(rec.carrierUuid) || playerHoldsToken(sp, rec.token)) {
                carried.add(rec);
            }
        }
        for (CaptivityRecord rec : carried) {
            removeTokenFromPlayerInventory(sp, rec.token);
            releasePlayer(
                    server, rec.playerUuid, sp.serverLevel(),
                    sp.getX(), sp.getY() + 0.15, sp.getZ(),
                    false,
                    Component.literal("✦ 携带你的玩家已下线，你从方块形态恢复了自由！")
                            .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
            );
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        if (!ACTIVE_BY_PLAYER.containsKey(sp.getUUID())) {
            SeveredCapabilityProvider.get(sp).ifPresent(cap -> {
                if (cap.getSeveredKeys().remove(KEY_MINED_AS_BLOCK)) {
                    cap.removeBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_HARDNESS);
                    cap.setEntityMineProgress(0.0f);
                    SeveredCapabilityProvider.syncToPersistentData(sp, cap);
                    ConceptKnifeDispatcher.syncSever(sp);
                    restoreNormalPhysics(sp);
                }
            });
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE_BY_PLAYER.clear();
        TOKEN_TO_PLAYER.clear();
    }
}
