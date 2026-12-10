package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SyncBlockUiGraftPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DragonEggBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.level.PistonEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Universal Block UI / Virtual BlockEntity / HUD Concept Grafting Engine.
 * Lets any vanilla or modded functional block's UI, background BlockEntity tick, and HUD
 * be severed and grafted onto any ordinary block (dirt, stone, planks, etc.) with zero mod hard dependencies.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class BlockUiGraftManager {

    private static final String DATA_NAME = "abovethememe_block_ui_graft";

    public static final class UiGraftRecord {
        public String sourceBlockId;
        public CompoundTag sourceBlockStateTag;
        public String sourceDisplayName;
        public boolean hasBlockEntity;
        public CompoundTag blockEntityNbt;
        public boolean remoteLink;
        public String remoteDimId;
        public long remotePackedPos;
        public String lastHudSummary = "";

        public UiGraftRecord(String sourceBlockId, CompoundTag sourceBlockStateTag, String sourceDisplayName,
                             boolean hasBlockEntity, CompoundTag blockEntityNbt,
                             boolean remoteLink, String remoteDimId, long remotePackedPos) {
            this.sourceBlockId = sourceBlockId == null ? "minecraft:crafting_table" : sourceBlockId;
            this.sourceBlockStateTag = sourceBlockStateTag == null ? new CompoundTag() : sourceBlockStateTag.copy();
            this.sourceDisplayName = sourceDisplayName == null ? "" : sourceDisplayName;
            this.hasBlockEntity = hasBlockEntity;
            this.blockEntityNbt = blockEntityNbt == null ? new CompoundTag() : blockEntityNbt.copy();
            this.remoteLink = remoteLink;
            this.remoteDimId = remoteDimId == null ? "" : remoteDimId;
            this.remotePackedPos = remotePackedPos;
        }

        public BlockState resolveUiState() {
            if (!sourceBlockStateTag.isEmpty()) {
                try {
                    BlockState st = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), sourceBlockStateTag);
                    if (!st.isAir()) {
                        return st;
                    }
                } catch (Throwable ignored) {
                }
            }
            ResourceLocation rl = ResourceLocation.tryParse(sourceBlockId);
            Block b = rl != null ? ForgeRegistries.BLOCKS.getValue(rl) : null;
            return (b != null && b != Blocks.AIR) ? b.defaultBlockState() : Blocks.CRAFTING_TABLE.defaultBlockState();
        }

        public CompoundTag toTag() {
            CompoundTag t = new CompoundTag();
            t.putString("srcId", sourceBlockId);
            t.put("srcState", sourceBlockStateTag.copy());
            t.putString("srcName", sourceDisplayName);
            t.putBoolean("hasBe", hasBlockEntity);
            if (hasBlockEntity && !blockEntityNbt.isEmpty()) {
                t.put("beNbt", blockEntityNbt.copy());
            }
            t.putBoolean("remote", remoteLink);
            t.putString("rDim", remoteDimId);
            t.putLong("rPos", remotePackedPos);
            return t;
        }

        public static UiGraftRecord fromTag(CompoundTag t) {
            return new UiGraftRecord(
                    t.getString("srcId"),
                    t.getCompound("srcState"),
                    t.getString("srcName"),
                    t.getBoolean("hasBe"),
                    t.getCompound("beNbt"),
                    t.getBoolean("remote"),
                    t.getString("rDim"),
                    t.getLong("rPos")
            );
        }
    }

    public record ClientUiGraftInfo(
            String sourceBlockId,
            String sourceDisplayName,
            boolean remoteLink,
            String hudSummary,
            boolean hasBlockEntity,
            CompoundTag sourceStateTag,
            CompoundTag beNbt
    ) {}

    public static final String TAG_PORTABLE_SESSION_UID = "abovethememe:portable_ui_sid";

    public record ProxiedMenuSession(AbstractContainerMenu menu, BlockPos anchorPos, ResourceKey<Level> dimension,
                                     boolean portable, @Nullable BlockEntity portableBe,
                                     @Nullable ItemStack portableHostStack, int portableSlot,
                                     @Nullable UUID portableEntityUuid,
                                     boolean remoteLink, @Nullable String remoteDimId, long remotePackedPos,
                                     @Nullable String portableSessionUid) {
        public ProxiedMenuSession(AbstractContainerMenu menu, BlockPos anchorPos, ResourceKey<Level> dimension) {
            this(menu, anchorPos, dimension, false, null, null, -1, null, false, null, 0L, null);
        }

        public ProxiedMenuSession(AbstractContainerMenu menu, BlockPos anchorPos, ResourceKey<Level> dimension,
                                  boolean portable, @Nullable BlockEntity portableBe,
                                  @Nullable ItemStack portableHostStack, int portableSlot) {
            this(menu, anchorPos, dimension, portable, portableBe, portableHostStack, portableSlot, null, false, null, 0L, null);
        }

        public ProxiedMenuSession(AbstractContainerMenu menu, BlockPos anchorPos, ResourceKey<Level> dimension,
                                  boolean portable, @Nullable BlockEntity portableBe,
                                  @Nullable ItemStack portableHostStack, int portableSlot,
                                  @Nullable UUID portableEntityUuid) {
            this(menu, anchorPos, dimension, portable, portableBe, portableHostStack, portableSlot, portableEntityUuid, false, null, 0L, null);
        }

        public ProxiedMenuSession(AbstractContainerMenu menu, BlockPos anchorPos, ResourceKey<Level> dimension,
                                  boolean portable, @Nullable BlockEntity portableBe,
                                  @Nullable ItemStack portableHostStack, int portableSlot,
                                  @Nullable UUID portableEntityUuid,
                                  boolean remoteLink, @Nullable String remoteDimId, long remotePackedPos) {
            this(menu, anchorPos, dimension, portable, portableBe, portableHostStack, portableSlot,
                    portableEntityUuid, remoteLink, remoteDimId, remotePackedPos, null);
        }
    }

    public static final class BlockUiGraftSavedData extends SavedData {
        private final Map<Long, UiGraftRecord> records = new ConcurrentHashMap<>();

        public static BlockUiGraftSavedData get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(BlockUiGraftSavedData::load, BlockUiGraftSavedData::new, DATA_NAME);
        }

        public static BlockUiGraftSavedData load(CompoundTag tag) {
            BlockUiGraftSavedData data = new BlockUiGraftSavedData();
            ListTag list = tag.getList("uiGrafts", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag e = list.getCompound(i);
                long p = e.getLong("p");
                data.records.put(p, UiGraftRecord.fromTag(e));
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (Map.Entry<Long, UiGraftRecord> e : records.entrySet()) {
                CompoundTag item = e.getValue().toTag();
                item.putLong("p", e.getKey());
                list.add(item);
            }
            tag.put("uiGrafts", list);
            return tag;
        }
    }

    private static final ConcurrentHashMap<Class<?>, Boolean> USE_OVERRIDE_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, Map<Long, UiGraftRecord>> SERVER_RECORDS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, Map<Long, BlockEntity>> SERVER_VIRTUAL_BES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, ClientUiGraftInfo> CLIENT_GRAFTS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, BlockEntity> CLIENT_VIRTUAL_BES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, ProxiedMenuSession> PROXIED_MENUS = new ConcurrentHashMap<>();

    private static final ThreadLocal<Boolean> IN_VIRTUAL_LOOKUP = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Boolean> IN_REMOTE_PROXY = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<BlockPos> TICKING_VIRTUAL_POS = new ThreadLocal<>();
    private static final ThreadLocal<BlockEntity> TICKING_PORTABLE_BE = new ThreadLocal<>();

    private static int serverTickCounter = 0;

    private BlockUiGraftManager() {
    }

    public static boolean isInRemoteProxy() {
        return IN_REMOTE_PROXY.get();
    }

    @Nullable
    public static BlockPos getTickingVirtualPos() {
        return TICKING_VIRTUAL_POS.get();
    }

    @Nullable
    public static BlockEntity getTickingPortableBe() {
        return TICKING_PORTABLE_BE.get();
    }

    public static boolean hasAnyVirtualBe() {
        return !SERVER_VIRTUAL_BES.isEmpty() || !CLIENT_VIRTUAL_BES.isEmpty();
    }

    // =========================================================================
    // 1. UNIVERSAL MOD-AGNOSTIC UI / FUNCTIONAL BLOCK DETECTION
    // =========================================================================

    public static boolean hasBlockItemFunctionalUi(Block block) {
        if (block == null || block == Blocks.AIR || isNonUiVanillaInteractive(block)) {
            return false;
        }
        return block instanceof net.minecraft.world.level.block.EntityBlock
                || hasOverriddenUseMethod(block.getClass());
    }

    public static boolean hasUiOrInteractiveFunction(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.isAir() || !state.getFluidState().isEmpty()) {
            return false;
        }
        try {
            if (state.getMenuProvider(level, pos) != null) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be != null) {
            if (be instanceof MenuProvider || be instanceof Container
                    || be.getCapability(ForgeCapabilities.ITEM_HANDLER).isPresent()
                    || be.getCapability(ForgeCapabilities.ENERGY).isPresent()
                    || be.getCapability(ForgeCapabilities.FLUID_HANDLER).isPresent()) {
                return true;
            }
        }
        Block block = state.getBlock();
        if (isNonUiVanillaInteractive(block)) {
            return false;
        }
        return hasOverriddenUseMethod(block.getClass());
    }

    private static boolean isNonUiVanillaInteractive(Block block) {
        return block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock
                || block instanceof ButtonBlock || block instanceof LeverBlock || block instanceof BedBlock
                || block instanceof CakeBlock || block instanceof CampfireBlock || block instanceof CandleBlock
                || block instanceof FlowerPotBlock || block instanceof NoteBlock || block instanceof BellBlock
                || block instanceof DragonEggBlock || block instanceof ComposterBlock || block instanceof JukeboxBlock
                || block instanceof SignBlock || block instanceof RepeaterBlock || block instanceof ComparatorBlock
                || block instanceof DaylightDetectorBlock || block instanceof RespawnAnchorBlock
                || block instanceof TntBlock || block instanceof RedstoneLampBlock;
    }

    private static boolean hasOverriddenUseMethod(Class<?> clazz) {
        return USE_OVERRIDE_CACHE.computeIfAbsent(clazz, cls -> {
            Class<?> cur = cls;
            while (cur != null && cur != BlockBehaviour.class && cur != Object.class) {
                try {
                    for (Method m : cur.getDeclaredMethods()) {
                        String name = m.getName();
                        if (("use".equals(name) || "m_6227_".equals(name)) && m.getParameterCount() == 6) {
                            Class<?>[] p = m.getParameterTypes();
                            if (p[0] == BlockState.class && p[1] == Level.class && p[2] == BlockPos.class
                                    && p[3] == Player.class && p[4] == InteractionHand.class && p[5] == BlockHitResult.class) {
                                return true;
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
                cur = cur.getSuperclass();
            }
            return false;
        });
    }

    // =========================================================================
    // 2. VIRTUAL BLOCK ENTITY ACCESS & REBUILD (DUAL-SIDE)
    // =========================================================================

    @Nullable
    public static BlockEntity getVirtualBlockEntity(@Nullable Level level, @Nullable BlockPos pos) {
        if (level == null || pos == null || IN_VIRTUAL_LOOKUP.get()) {
            return null;
        }
        long key = pos.asLong();
        IN_VIRTUAL_LOOKUP.set(true);
        try {
            if (level.isClientSide) {
                return CLIENT_VIRTUAL_BES.get(key);
            }
            if (level instanceof ServerLevel sl) {
                Map<Long, BlockEntity> vmap = SERVER_VIRTUAL_BES.get(sl.dimension());
                if (vmap != null && vmap.containsKey(key)) {
                    return vmap.get(key);
                }
                Map<Long, UiGraftRecord> rmap = ensureServerCacheLoaded(sl);
                UiGraftRecord rec = rmap.get(key);
                if (rec != null && rec.hasBlockEntity && !rec.remoteLink) {
                    return rebuildServerVirtualBe(sl, pos, rec);
                }
            }
            return null;
        } finally {
            IN_VIRTUAL_LOOKUP.set(false);
        }
    }

    private static Map<Long, UiGraftRecord> ensureServerCacheLoaded(ServerLevel sl) {
        return SERVER_RECORDS.computeIfAbsent(sl.dimension(), k -> {
            BlockUiGraftSavedData data = BlockUiGraftSavedData.get(sl);
            Map<Long, UiGraftRecord> copy = new ConcurrentHashMap<>(data.records);
            for (Map.Entry<Long, UiGraftRecord> e : copy.entrySet()) {
                UiGraftRecord rec = e.getValue();
                if (rec.hasBlockEntity && !rec.remoteLink) {
                    rebuildServerVirtualBe(sl, BlockPos.of(e.getKey()), rec);
                }
            }
            return copy;
        });
    }

    @Nullable
    private static BlockEntity rebuildServerVirtualBe(ServerLevel sl, BlockPos pos, UiGraftRecord rec) {
        if (!rec.hasBlockEntity || rec.remoteLink) {
            return null;
        }
        try {
            BlockState uiState = rec.resolveUiState();
            CompoundTag nbt = rec.blockEntityNbt.copy();
            nbt.putInt("x", pos.getX());
            nbt.putInt("y", pos.getY());
            nbt.putInt("z", pos.getZ());
            BlockEntity be = BlockEntity.loadStatic(pos, uiState, nbt);
            if (be != null) {
                be.setLevel(sl);
                SERVER_VIRTUAL_BES.computeIfAbsent(sl.dimension(), k -> new ConcurrentHashMap<>()).put(pos.asLong(), be);
                return be;
            }
        } catch (Throwable t) {
            AboveTheMemeMod.LOGGER.warn("Failed to rebuild virtual BlockEntity at {}: {}", pos, t.getMessage());
        }
        return null;
    }

    public static void handleVirtualTickSetBlock(ServerLevel sl, BlockPos pos, BlockState newState) {
        BlockEntity portable = TICKING_PORTABLE_BE.get();
        if (portable != null) {
            if (newState != null && newState.getBlock() == portable.getBlockState().getBlock()) {
                portable.setBlockState(newState);
            }
            return;
        }
        Map<Long, UiGraftRecord> rmap = SERVER_RECORDS.get(sl.dimension());
        if (rmap == null) {
            return;
        }
        UiGraftRecord rec = rmap.get(pos.asLong());
        if (rec != null && newState != null && newState.getBlock() == rec.resolveUiState().getBlock()) {
            rec.sourceBlockStateTag = NbtUtils.writeBlockState(newState);
            BlockEntity vbe = getVirtualBlockEntity(sl, pos);
            if (vbe != null) {
                vbe.setBlockState(newState);
            }
            BlockUiGraftSavedData.get(sl).setDirty();
        }
    }

    // =========================================================================
    // 3. GRAFTING UI PAPER ONTO ANY NORMAL BLOCK & CLEARING
    // =========================================================================

    public static boolean graftUiPaperOntoBlock(ServerLevel sl, ServerPlayer sp, BlockPos pos, ItemStack paper) {
        BlockState hostState = sl.getBlockState(pos);
        if (hostState.isAir() || !hostState.getFluidState().isEmpty()) {
            return false;
        }
        BlockEntity existingRealBe = sl.getBlockEntity(pos);
        if (existingRealBe != null || hostState.hasBlockEntity()) {
            sp.displayClientMessage(Component.literal("✦ 目标方块本身含有方块实体，不能遮蔽覆盖，请贴到泥土/石头等普通方块上！")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        ensureServerCacheLoaded(sl);
        Map<Long, UiGraftRecord> rmap = SERVER_RECORDS.computeIfAbsent(sl.dimension(), k -> new ConcurrentHashMap<>());
        if (rmap.size() >= 256 && !rmap.containsKey(pos.asLong())) {
            sp.displayClientMessage(Component.literal("✦ 当前维度虚拟 UI 嫁接数量已达上限 (256)！")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (rmap.containsKey(pos.asLong())) {
            sp.displayClientMessage(Component.literal("✦ 该方块已嫁接 UI 核心！先挖掉即可取下。")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }

        CompoundTag tag = paper.getOrCreateTag();
        String srcId = tag.getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID);
        String srcName = tag.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL);
        if (srcName.isEmpty()) {
            srcName = tag.getString(JsonTraitPaperItem.TAG_SOURCE_NAME);
        }
        CompoundTag stateTag = tag.getCompound(JsonTraitPaperItem.TAG_UI_STATE_NBT).copy();
        boolean hasBe = tag.getBoolean(JsonTraitPaperItem.TAG_UI_HAS_BE);
        CompoundTag beNbt = tag.getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT).copy();
        boolean remote = tag.getBoolean(JsonTraitPaperItem.TAG_UI_REMOTE_LINK);
        String rDim = tag.getString(JsonTraitPaperItem.TAG_UI_REMOTE_DIM);
        long rPos = tag.getLong(JsonTraitPaperItem.TAG_UI_REMOTE_POS);

        if (hasBe) {
            beNbt.putInt("x", pos.getX());
            beNbt.putInt("y", pos.getY());
            beNbt.putInt("z", pos.getZ());
        }

        UiGraftRecord rec = new UiGraftRecord(srcId, stateTag, srcName, hasBe, beNbt, remote, rDim, rPos);
        BlockMechanicManager.clearSpecificBlockFlag(sl, pos, BlockMechanicManager.BLOCK_UI);
        BlockSeverSaveAndSync(sl, pos, rec);
        return true;
    }

    private static void BlockSeverSaveAndSync(ServerLevel sl, BlockPos pos, UiGraftRecord rec) {
        BlockUiGraftSavedData data = BlockUiGraftSavedData.get(sl);
        data.records.put(pos.asLong(), rec);
        data.setDirty();
        SERVER_RECORDS.computeIfAbsent(sl.dimension(), k -> new ConcurrentHashMap<>()).put(pos.asLong(), rec);
        BlockEntity vbe = rebuildServerVirtualBe(sl, pos, rec);
        rec.lastHudSummary = computeHudSummary(sl, rec, vbe);
        syncGraftToDimension(sl, pos, rec, vbe);
    }

    public static void clearGraft(ServerLevel sl, BlockPos pos) {
        long key = pos.asLong();
        BlockUiGraftSavedData data = BlockUiGraftSavedData.get(sl);
        UiGraftRecord removed = data.records.remove(key);
        if (removed != null) {
            data.setDirty();
        }
        Map<Long, UiGraftRecord> rmap = SERVER_RECORDS.get(sl.dimension());
        if (rmap != null) {
            rmap.remove(key);
        }
        Map<Long, BlockEntity> vmap = SERVER_VIRTUAL_BES.get(sl.dimension());
        if (vmap != null) {
            BlockEntity removedVbe = vmap.remove(key);
            if (removedVbe != null) {
                removedVbe.setRemoved();
            }
            if (vmap.isEmpty()) {
                SERVER_VIRTUAL_BES.remove(sl.dimension());
            }
        }
        ModNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(sl::dimension),
                new SyncBlockUiGraftPacket(pos, true, "", "", false, false, new CompoundTag(), new CompoundTag(), "",
                        sl.dimension().location().toString(), false));
    }

    @Nullable
    public static UiGraftRecord getServerGraft(ServerLevel sl, BlockPos pos) {
        Map<Long, UiGraftRecord> rmap = ensureServerCacheLoaded(sl);
        return rmap.get(pos.asLong());
    }

    // =========================================================================
    // 4. OPENING PROXIED VANILLA / MOD UI ON NORMAL BLOCKS & STILL_VALID PROXY
    // =========================================================================

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickGraftedBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Player actor = event.getEntity();
        if (actor.isShiftKeyDown() || ConceptKnifeDispatcher.isUsingConceptKnife(actor)
                || actor.getMainHandItem().getItem() instanceof JsonTraitPaperItem) {
            return;
        }
        BlockPos pos = event.getPos();
        if (event.getLevel().isClientSide) {
            if (getClientGraft(pos) != null) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            }
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel sl) || !(actor instanceof ServerPlayer sp)) {
            return;
        }
        UiGraftRecord rec = getServerGraft(sl, pos);
        if (rec == null) {
            return;
        }
        event.setCanceled(true);
        InteractionResult res = openGraftedUi(sl, sp, pos, event.getHand(), event.getHitVec());
        event.setCancellationResult(res);
    }

    public static boolean openPortableItemUi(ServerLevel sl, ServerPlayer sp, ItemStack hostStack, CompoundTag uiPaperTag) {
        if (sl == null || sp == null || uiPaperTag == null || uiPaperTag.isEmpty()) {
            return false;
        }
        String srcId = uiPaperTag.getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID);
        if ("minecraft:crafting_table".equals(srcId)) {
            EntityBlockMiningHandler.openPortableCraftingMenu(sp);
            return true;
        }
        if ("minecraft:anvil".equals(srcId) || "minecraft:chipped_anvil".equals(srcId) || "minecraft:damaged_anvil".equals(srcId)) {
            EntityBlockMiningHandler.openPortableAnvilMenu(sp);
            return true;
        }
        if ("minecraft:stonecutter".equals(srcId)) {
            EntityBlockMiningHandler.openPortableStonecutterMenu(sp);
            return true;
        }
        if ("minecraft:enchanting_table".equals(srcId)) {
            EntityBlockMiningHandler.openPortableEnchantingMenu(sp);
            return true;
        }
        if ("minecraft:grindstone".equals(srcId)) {
            EntityBlockMiningHandler.openPortableGrindstoneMenu(sp);
            return true;
        }
        if ("minecraft:loom".equals(srcId)) {
            EntityBlockMiningHandler.openPortableLoomMenu(sp);
            return true;
        }
        if ("minecraft:ender_chest".equals(srcId)) {
            EntityBlockMiningHandler.openPortableEnderChestMenu(sp);
            return true;
        }
        boolean hasBe = uiPaperTag.getBoolean(JsonTraitPaperItem.TAG_UI_HAS_BE);
        CompoundTag stateTag = uiPaperTag.getCompound(JsonTraitPaperItem.TAG_UI_STATE_NBT);
        CompoundTag beNbt = uiPaperTag.getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT);
        boolean remote = uiPaperTag.getBoolean(JsonTraitPaperItem.TAG_UI_REMOTE_LINK);
        String rDim = uiPaperTag.getString(JsonTraitPaperItem.TAG_UI_REMOTE_DIM);
        long rPos = uiPaperTag.getLong(JsonTraitPaperItem.TAG_UI_REMOTE_POS);
        if (remote) {
            ProxiedMenuSession existing = PROXIED_MENUS.remove(sp.getUUID());
            if (existing != null) {
                flushRemovedMenuSession(sp, existing);
            }
            String sid = null;
            if (hostStack != null && !hostStack.isEmpty()) {
                sid = UUID.randomUUID().toString();
                stampPortableSessionUid(hostStack, sid);
            }
            UiGraftRecord remoteRec = new UiGraftRecord(
                    srcId, stateTag, uiPaperTag.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL),
                    hasBe, beNbt, true, rDim, rPos);
            InteractionResult res = openRemoteLinkedUi(
                    sl, sp, sp.blockPosition(), remoteRec, InteractionHand.MAIN_HAND, null, true, hostStack, null, sid);
            if (sid != null && (!res.consumesAction() || !PROXIED_MENUS.containsKey(sp.getUUID()))) {
                stripPortableSessionUid(hostStack);
            }
            return res.consumesAction();
        }
        if (("minecraft:chest".equals(srcId) || "minecraft:trapped_chest".equals(srcId)) && beNbt.isEmpty()) {
            EntityBlockMiningHandler.openPortableChestMenu(sp, sp);
            return true;
        }
        if (hasBe && hostStack != null && hostStack.getCount() > 1) {
            sp.displayClientMessage(Component.literal("✦ 携带容器数据的物品需拆分为单个后方可使用！")
                    .withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        ProxiedMenuSession existing = PROXIED_MENUS.remove(sp.getUUID());
        if (existing != null) {
            flushRemovedMenuSession(sp, existing);
        }

        String sid = null;
        if (hostStack != null && !hostStack.isEmpty()) {
            sid = UUID.randomUUID().toString();
            stampPortableSessionUid(hostStack, sid);
        }

        UiGraftRecord rec = new UiGraftRecord(
                srcId.isEmpty() ? "minecraft:crafting_table" : srcId,
                stateTag,
                uiPaperTag.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL),
                hasBe, beNbt, false, "", 0L);
        BlockState uiState = rec.resolveUiState();
        BlockPos anchor = sp.blockPosition();
        BlockEntity portableBe = null;
        if (hasBe) {
            try {
                CompoundTag loadTag = beNbt.copy();
                loadTag.putInt("x", anchor.getX());
                loadTag.putInt("y", anchor.getY());
                loadTag.putInt("z", anchor.getZ());
                portableBe = BlockEntity.loadStatic(anchor, uiState, loadTag);
                if (portableBe != null) {
                    portableBe.setLevel(sl);
                }
            } catch (Throwable ignored) {
            }
        }
        AbstractContainerMenu beforeMenu = sp.containerMenu;
        boolean opened = false;
        if (portableBe instanceof MenuProvider mp) {
            opened = openMenuWithModCompat(sp, uiState, anchor, mp, beforeMenu);
        }
        if (!opened) {
            try {
                MenuProvider mp = uiState.getMenuProvider(sl, anchor);
                if (mp != null) {
                    opened = openMenuWithModCompat(sp, uiState, anchor, mp, beforeMenu);
                }
            } catch (Throwable ignored) {
            }
        }
        if (opened && sp.containerMenu != sp.inventoryMenu && sp.containerMenu != beforeMenu) {
            int slotIdx = findStackInventorySlot(sp, hostStack);
            PROXIED_MENUS.put(sp.getUUID(), new ProxiedMenuSession(
                    sp.containerMenu, anchor.immutable(), sl.dimension(), true, portableBe, hostStack, slotIdx,
                    null, false, null, 0L, sid));
            return true;
        }
        stripPortableSessionUid(hostStack);
        return false;
    }

    public static boolean openPortableEntityUi(ServerLevel sl, ServerPlayer viewer, LivingEntity holder, CompoundTag uiPaperTag) {
        if (sl == null || viewer == null || holder == null || uiPaperTag == null || uiPaperTag.isEmpty()) {
            return false;
        }
        String srcId = uiPaperTag.getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID);
        if ("minecraft:crafting_table".equals(srcId)) {
            EntityBlockMiningHandler.openPortableCraftingMenu(viewer);
            return true;
        }
        if ("minecraft:anvil".equals(srcId) || "minecraft:chipped_anvil".equals(srcId) || "minecraft:damaged_anvil".equals(srcId)) {
            EntityBlockMiningHandler.openPortableAnvilMenu(viewer);
            return true;
        }
        if ("minecraft:stonecutter".equals(srcId)) {
            EntityBlockMiningHandler.openPortableStonecutterMenu(viewer);
            return true;
        }
        if ("minecraft:enchanting_table".equals(srcId)) {
            EntityBlockMiningHandler.openPortableEnchantingMenu(viewer);
            return true;
        }
        if ("minecraft:grindstone".equals(srcId)) {
            EntityBlockMiningHandler.openPortableGrindstoneMenu(viewer);
            return true;
        }
        if ("minecraft:loom".equals(srcId)) {
            EntityBlockMiningHandler.openPortableLoomMenu(viewer);
            return true;
        }
        if ("minecraft:ender_chest".equals(srcId)) {
            EntityBlockMiningHandler.openPortableEnderChestMenu(viewer);
            return true;
        }
        boolean hasBe = uiPaperTag.getBoolean(JsonTraitPaperItem.TAG_UI_HAS_BE);
        CompoundTag stateTag = uiPaperTag.getCompound(JsonTraitPaperItem.TAG_UI_STATE_NBT);
        CompoundTag beNbt = uiPaperTag.getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT);
        boolean remote = uiPaperTag.getBoolean(JsonTraitPaperItem.TAG_UI_REMOTE_LINK);
        String rDim = uiPaperTag.getString(JsonTraitPaperItem.TAG_UI_REMOTE_DIM);
        long rPos = uiPaperTag.getLong(JsonTraitPaperItem.TAG_UI_REMOTE_POS);
        if (remote) {
            ProxiedMenuSession existing = PROXIED_MENUS.remove(viewer.getUUID());
            if (existing != null) {
                flushRemovedMenuSession(viewer, existing);
            }
            UiGraftRecord remoteRec = new UiGraftRecord(
                    srcId, stateTag, uiPaperTag.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL),
                    hasBe, beNbt, true, rDim, rPos);
            InteractionResult res = openRemoteLinkedUi(
                    sl, viewer, holder.blockPosition(), remoteRec, InteractionHand.MAIN_HAND, null, true, null, holder.getUUID());
            return res.consumesAction();
        }
        if (("minecraft:chest".equals(srcId) || "minecraft:trapped_chest".equals(srcId)) && beNbt.isEmpty()) {
            EntityBlockMiningHandler.openPortableChestMenu(viewer, holder);
            return true;
        }
        ProxiedMenuSession existing = PROXIED_MENUS.remove(viewer.getUUID());
        if (existing != null) {
            flushRemovedMenuSession(viewer, existing);
        }
        UiGraftRecord rec = new UiGraftRecord(
                srcId.isEmpty() ? "minecraft:crafting_table" : srcId,
                stateTag,
                uiPaperTag.getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL),
                hasBe, beNbt, false, "", 0L);
        BlockState uiState = rec.resolveUiState();
        BlockPos anchor = holder.blockPosition();
        BlockEntity portableBe = null;
        if (hasBe) {
            try {
                CompoundTag loadTag = beNbt.copy();
                loadTag.putInt("x", anchor.getX());
                loadTag.putInt("y", anchor.getY());
                loadTag.putInt("z", anchor.getZ());
                portableBe = BlockEntity.loadStatic(anchor, uiState, loadTag);
                if (portableBe != null) {
                    portableBe.setLevel(sl);
                }
            } catch (Throwable ignored) {
            }
        }
        AbstractContainerMenu beforeMenu = viewer.containerMenu;
        boolean opened = false;
        if (portableBe instanceof MenuProvider mp) {
            opened = openMenuWithModCompat(viewer, uiState, anchor, mp, beforeMenu);
        }
        if (!opened) {
            try {
                MenuProvider mp = uiState.getMenuProvider(sl, anchor);
                if (mp != null) {
                    opened = openMenuWithModCompat(viewer, uiState, anchor, mp, beforeMenu);
                }
            } catch (Throwable ignored) {
            }
        }
        if (opened && viewer.containerMenu != viewer.inventoryMenu && viewer.containerMenu != beforeMenu) {
            PROXIED_MENUS.put(viewer.getUUID(), new ProxiedMenuSession(
                    viewer.containerMenu, anchor.immutable(), sl.dimension(), true, portableBe, null, -1, holder.getUUID()));
            return true;
        }
        return false;
    }

    private static boolean openMenuWithModCompat(ServerPlayer sp, BlockState uiState, BlockPos pos,
                                                 MenuProvider mp, AbstractContainerMenu beforeMenu) {
        ResourceLocation rl = ForgeRegistries.BLOCKS.getKey(uiState.getBlock());
        boolean isModded = rl != null && !"minecraft".equals(rl.getNamespace());
        if (isModded) {
            try {
                NetworkHooks.openScreen(sp, mp, pos);
                if (sp.containerMenu != beforeMenu && sp.containerMenu != sp.inventoryMenu) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            sp.openMenu(mp);
            return sp.containerMenu != beforeMenu && sp.containerMenu != sp.inventoryMenu;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static InteractionResult openGraftedUi(ServerLevel sl, ServerPlayer sp, BlockPos pos,
                                                  InteractionHand hand, BlockHitResult hit) {
        UiGraftRecord rec = getServerGraft(sl, pos);
        if (rec == null) {
            return InteractionResult.PASS;
        }
        if (rec.remoteLink) {
            return openRemoteLinkedUi(sl, sp, pos, rec, hand, hit);
        }

        BlockState uiState = rec.resolveUiState();
        BlockEntity vbe = rec.hasBlockEntity ? getVirtualBlockEntity(sl, pos) : null;
        if (vbe != null) {
            rec.blockEntityNbt = safeSaveVirtualBe(vbe, rec.blockEntityNbt);
            rec.lastHudSummary = computeHudSummary(sl, rec, vbe);
            ModNetwork.sendToPlayer(sp, new SyncBlockUiGraftPacket(
                    pos, false, rec.sourceBlockId, rec.sourceDisplayName,
                    false, true, rec.sourceBlockStateTag, rec.blockEntityNbt, rec.lastHudSummary,
                    sl.dimension().location().toString(), false));
        }

        AbstractContainerMenu beforeMenu = sp.containerMenu;
        boolean opened = false;

        if (vbe instanceof MenuProvider mp) {
            ResourceLocation rl = ForgeRegistries.BLOCKS.getKey(uiState.getBlock());
            boolean isModded = rl != null && !"minecraft".equals(rl.getNamespace());
            if (isModded) {
                try {
                    NetworkHooks.openScreen(sp, mp, pos);
                    opened = (sp.containerMenu != beforeMenu && sp.containerMenu != sp.inventoryMenu);
                } catch (Throwable ignored) {
                }
            }
            if (!opened) {
                try {
                    sp.openMenu(mp);
                    opened = (sp.containerMenu != beforeMenu && sp.containerMenu != sp.inventoryMenu);
                } catch (Throwable ignored) {
                }
            }
        }

        if (!opened) {
            MenuProvider stateMp = null;
            try {
                stateMp = uiState.getMenuProvider(sl, pos);
            } catch (Throwable ignored) {
            }
            if (stateMp != null) {
                try {
                    sp.openMenu(stateMp);
                    opened = (sp.containerMenu != beforeMenu && sp.containerMenu != sp.inventoryMenu);
                } catch (Throwable ignored) {
                }
            }
        }

        if (!opened) {
            try {
                BlockHitResult syntheticHit = hit != null ? hit : new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
                uiState.use(sl, sp, hand, syntheticHit);
                opened = (sp.containerMenu != beforeMenu && sp.containerMenu != sp.inventoryMenu);
            } catch (Throwable t) {
                AboveTheMemeMod.LOGGER.debug("Block.use fallback exception for {}: {}", rec.sourceBlockId, t.getMessage());
            }
        }

        if (sp.containerMenu != sp.inventoryMenu && sp.containerMenu != beforeMenu) {
            PROXIED_MENUS.put(sp.getUUID(), new ProxiedMenuSession(sp.containerMenu, pos.immutable(), sl.dimension()));
            return InteractionResult.CONSUME;
        }
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult openRemoteLinkedUi(ServerLevel sl, ServerPlayer sp, BlockPos anchorPos,
                                                      UiGraftRecord rec, InteractionHand hand, BlockHitResult hit) {
        return openRemoteLinkedUi(sl, sp, anchorPos, rec, hand, hit, false, null, null, null);
    }

    private static InteractionResult openRemoteLinkedUi(ServerLevel sl, ServerPlayer sp, BlockPos anchorPos,
                                                      UiGraftRecord rec, InteractionHand hand, BlockHitResult hit,
                                                      boolean portable, @Nullable ItemStack portableHostStack,
                                                      @Nullable UUID portableEntityUuid) {
        return openRemoteLinkedUi(sl, sp, anchorPos, rec, hand, hit, portable, portableHostStack, portableEntityUuid, null);
    }

    private static InteractionResult openRemoteLinkedUi(ServerLevel sl, ServerPlayer sp, BlockPos anchorPos,
                                                      UiGraftRecord rec, InteractionHand hand, BlockHitResult hit,
                                                      boolean portable, @Nullable ItemStack portableHostStack,
                                                      @Nullable UUID portableEntityUuid,
                                                      @Nullable String portableSessionUid) {
        ResourceLocation dimRl = ResourceLocation.tryParse(rec.remoteDimId);
        if (dimRl == null) {
            sp.displayClientMessage(Component.literal("✦ 远程链接维度信息无效！").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        ServerLevel targetLevel = sl.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dimRl));
        if (targetLevel == null) {
            sp.displayClientMessage(Component.literal("✦ 远程链接目标维度不可用！").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        BlockPos remotePos = BlockPos.of(rec.remotePackedPos);
        if (!targetLevel.isLoaded(remotePos)) {
            sp.displayClientMessage(Component.literal("✦ 远程链接目标所在区块未加载！").withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.FAIL;
        }
        if (!targetLevel.mayInteract(sp, remotePos)) {
            sp.displayClientMessage(Component.literal("✦ 你没有权限访问远程目标位置！").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        BlockState rState = targetLevel.getBlockState(remotePos);
        ResourceLocation actualId = ForgeRegistries.BLOCKS.getKey(rState.getBlock());
        if (rState.isAir() || (rec.sourceBlockId != null && !rec.sourceBlockId.isEmpty()
                && (actualId == null || !rec.sourceBlockId.equals(actualId.toString())))) {
            sp.displayClientMessage(Component.literal("✦ 远程原方块已被破坏或替换，链接失效！").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }

        AbstractContainerMenu beforeMenu = sp.containerMenu;
        IN_REMOTE_PROXY.set(true);
        try {
            BlockHitResult remoteHit = new BlockHitResult(Vec3.atCenterOf(remotePos),
                    hit != null ? hit.getDirection() : Direction.UP, remotePos, false);
            try {
                rState.use(targetLevel, sp, hand, remoteHit);
            } catch (Throwable ignored) {
            }
            if (sp.containerMenu == beforeMenu || sp.containerMenu == sp.inventoryMenu) {
                MenuProvider mp = rState.getMenuProvider(targetLevel, remotePos);
                if (mp == null && targetLevel.getBlockEntity(remotePos) instanceof MenuProvider bemp) {
                    mp = bemp;
                }
                if (mp != null) {
                    sp.openMenu(mp);
                }
            }
        } finally {
            IN_REMOTE_PROXY.set(false);
        }

        if (sp.containerMenu != sp.inventoryMenu && sp.containerMenu != beforeMenu) {
            if (portable) {
                int slotIdx = findStackInventorySlot(sp, portableHostStack);
                PROXIED_MENUS.put(sp.getUUID(), new ProxiedMenuSession(
                        sp.containerMenu, anchorPos.immutable(), sl.dimension(),
                        true, null, portableHostStack, slotIdx, portableEntityUuid,
                        true, rec.remoteDimId, rec.remotePackedPos, portableSessionUid));
            } else {
                PROXIED_MENUS.put(sp.getUUID(), new ProxiedMenuSession(sp.containerMenu, anchorPos.immutable(), sl.dimension()));
            }
            return InteractionResult.CONSUME;
        }
        return InteractionResult.SUCCESS;
    }

    public static boolean isPlayerInProxiedMenu(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        ProxiedMenuSession sess = PROXIED_MENUS.get(player.getUUID());
        return sess != null && player.containerMenu == sess.menu();
    }

    public static boolean isProxiedMenuInstance(@Nullable Player player, @Nullable AbstractContainerMenu menu) {
        if (player == null || menu == null) {
            return false;
        }
        ProxiedMenuSession sess = PROXIED_MENUS.get(player.getUUID());
        return sess != null && sess.menu() == menu;
    }

    private static int findStackInventorySlot(@Nullable Player player, @Nullable ItemStack target) {
        if (player == null || target == null || target.isEmpty()) {
            return -1;
        }
        if (target == player.getMainHandItem()) {
            return player.getInventory().selected;
        }
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i) == target) {
                return i;
            }
        }
        return -1;
    }

    private static void stampPortableSessionUid(@Nullable ItemStack stack, @Nullable String sid) {
        if (stack != null && !stack.isEmpty() && sid != null && !sid.isEmpty()) {
            stack.getOrCreateTag().putString(TAG_PORTABLE_SESSION_UID, sid);
        }
    }

    private static void stripPortableSessionUid(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return;
        }
        CompoundTag tag = stack.getTag();
        if (tag.contains(TAG_PORTABLE_SESSION_UID)) {
            tag.remove(TAG_PORTABLE_SESSION_UID);
            if (tag.isEmpty()) {
                stack.setTag(null);
            }
        }
    }

    private static boolean matchesSessionUid(@Nullable ItemStack stack, @Nullable String sid) {
        return stack != null && !stack.isEmpty() && stack.hasTag()
                && sid != null && !sid.isEmpty()
                && sid.equals(stack.getTag().getString(TAG_PORTABLE_SESSION_UID));
    }

    private static void stripPortableSessionUidFromPlayer(@Nullable Player player, @Nullable String sid) {
        if (player == null) {
            return;
        }
        boolean any = (sid == null || sid.isEmpty());
        if (player.containerMenu != null) {
            ItemStack carried = player.containerMenu.getCarried();
            if (any || matchesSessionUid(carried, sid)) {
                stripPortableSessionUid(carried);
            }
        }
        var inv = player.getInventory();
        if (inv != null) {
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (any || matchesSessionUid(st, sid)) {
                    stripPortableSessionUid(st);
                }
            }
        }
    }

    @Nullable
    private static ItemStack findPortableHostInPlayer(@Nullable Player player, @Nullable ProxiedMenuSession sess) {
        if (player == null || sess == null || !sess.portable()) {
            return null;
        }
        String sid = sess.portableSessionUid();
        ItemStack found = null;
        if (sid != null && !sid.isEmpty()) {
            if (player.containerMenu != null) {
                ItemStack carried = player.containerMenu.getCarried();
                if (matchesSessionUid(carried, sid)) {
                    found = carried;
                }
            }
            if (found == null && player.getInventory() != null) {
                var inv = player.getInventory();
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    ItemStack st = inv.getItem(i);
                    if (matchesSessionUid(st, sid)) {
                        found = st;
                        break;
                    }
                }
            }
        } else {
            ItemStack host = sess.portableHostStack();
            if (host != null && !host.isEmpty()) {
                if (player.containerMenu != null && player.containerMenu.getCarried() == host) {
                    found = host;
                } else if (findStackInventorySlot(player, host) >= 0) {
                    found = host;
                }
            }
        }
        if (found == null || found.isEmpty()) {
            return null;
        }
        if (sess.portableBe() != null && found.getCount() != 1) {
            return null;
        }
        return found;
    }

    public static boolean isProxiedAnchorValid(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        ProxiedMenuSession sess = PROXIED_MENUS.get(player.getUUID());
        if (sess == null) {
            return false;
        }
        if (player.level() instanceof ServerLevel sl) {
            if (!sl.dimension().equals(sess.dimension())) {
                return false;
            }
            if (sess.portable()) {
                boolean hostOk;
                if (sess.portableEntityUuid() != null) {
                    LivingEntity holder = resolvePortableHolder(sl, sess.portableEntityUuid());
                    hostOk = holder != null && holder.isAlive()
                            && holder.getPersistentData().contains(PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI, Tag.TAG_COMPOUND)
                            && (holder == player || (holder.level() == sl && player.distanceToSqr(holder) <= 64.0));
                } else {
                    hostOk = player.isAlive() && findPortableHostInPlayer(player, sess) != null;
                }
                if (!hostOk) {
                    return false;
                }
                if (sess.remoteLink()) {
                    return isRemoteTargetValid(sl, sess.remoteDimId(), sess.remotePackedPos());
                }
                return true;
            }
            UiGraftRecord rec = getServerGraft(sl, sess.anchorPos());
            if (sl.getBlockState(sess.anchorPos()).isAir() || rec == null) {
                return false;
            }
            if (rec.remoteLink && !isRemoteTargetValid(sl, rec.remoteDimId, rec.remotePackedPos)) {
                return false;
            }
        }
        return player.distanceToSqr(Vec3.atCenterOf(sess.anchorPos())) <= 64.0;
    }

    private static boolean isRemoteTargetValid(ServerLevel sl, @Nullable String remoteDimId, long remotePackedPos) {
        ResourceLocation dimRl = remoteDimId != null ? ResourceLocation.tryParse(remoteDimId) : null;
        ServerLevel targetLevel = dimRl != null && sl.getServer() != null
                ? sl.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dimRl))
                : sl;
        if (targetLevel == null) {
            return false;
        }
        BlockPos remotePos = BlockPos.of(remotePackedPos);
        return targetLevel.isLoaded(remotePos) && !targetLevel.getBlockState(remotePos).isAir();
    }

    @Nullable
    private static LivingEntity resolvePortableHolder(ServerLevel sl, UUID uid) {
        if (sl.getServer() != null) {
            ServerPlayer sp = sl.getServer().getPlayerList().getPlayer(uid);
            if (sp != null) {
                return sp;
            }
            for (ServerLevel lvl : sl.getServer().getAllLevels()) {
                Entity e = lvl.getEntity(uid);
                if (e instanceof LivingEntity le) {
                    return le;
                }
            }
        }
        Entity local = sl.getEntity(uid);
        return local instanceof LivingEntity le ? le : null;
    }

    private static void flushRemovedMenuSession(@Nullable Player p, @Nullable ProxiedMenuSession removed) {
        if (removed == null || p == null || p.getServer() == null) {
            return;
        }
        ServerLevel sl = p.getServer().getLevel(removed.dimension());
        if (sl == null) {
            return;
        }
        if (removed.portable()) {
            if (removed.portableEntityUuid() != null) {
                if (removed.portableBe() != null) {
                    LivingEntity holder = resolvePortableHolder(sl, removed.portableEntityUuid());
                    if (holder != null && holder.getPersistentData().contains(PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI, Tag.TAG_COMPOUND)) {
                        CompoundTag uiTag = holder.getPersistentData().getCompound(PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI);
                        CompoundTag updatedBe = safeSaveVirtualBe(removed.portableBe(), uiTag.getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT));
                        uiTag.put(JsonTraitPaperItem.TAG_UI_BE_NBT, updatedBe);
                    }
                }
                return;
            }
            if (removed.portableEntityUuid() == null) {
                ItemStack liveHost = findPortableHostInPlayer(p, removed);
                if (removed.portableBe() != null) {
                    if (liveHost != null) {
                        CompoundTag prevUi = ConceptItemGrafting.getGraftedBlockUiPaperTag(liveHost);
                        CompoundTag fallbackBe = prevUi != null ? prevUi.getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT) : null;
                        CompoundTag updatedBe = safeSaveVirtualBe(removed.portableBe(), fallbackBe);
                        ConceptItemGrafting.updateGraftedBlockUiBeNbt(liveHost, updatedBe);
                    } else {
                        recoverHostFromPortableBeIfNeeded(p, removed);
                    }
                }
                stripPortableSessionUid(liveHost);
                stripPortableSessionUidFromPlayer(p, removed.portableSessionUid());
                if (p instanceof ServerPlayer sp) {
                    sp.getInventory().setChanged();
                }
            }
            return;
        }
        UiGraftRecord rec = getServerGraft(sl, removed.anchorPos());
        if (rec != null && rec.hasBlockEntity && !rec.remoteLink) {
            BlockEntity vbe = getVirtualBlockEntity(sl, removed.anchorPos());
            if (vbe != null) {
                rec.blockEntityNbt = safeSaveVirtualBe(vbe, rec.blockEntityNbt);
                rec.lastHudSummary = computeHudSummary(sl, rec, vbe);
                BlockUiGraftSavedData.get(sl).setDirty();
                syncGraftToDimension(sl, removed.anchorPos(), rec, vbe);
            }
        }
    }

    private static void flushDimensionVirtualBes(ServerLevel sl) {
        Map<Long, BlockEntity> vmap = SERVER_VIRTUAL_BES.get(sl.dimension());
        Map<Long, UiGraftRecord> rmap = SERVER_RECORDS.get(sl.dimension());
        if (vmap == null || rmap == null || vmap.isEmpty()) {
            return;
        }
        boolean dirty = false;
        for (Map.Entry<Long, BlockEntity> entry : vmap.entrySet()) {
            UiGraftRecord rec = rmap.get(entry.getKey());
            BlockEntity vbe = entry.getValue();
            if (rec != null && vbe != null && rec.hasBlockEntity && !rec.remoteLink) {
                rec.blockEntityNbt = safeSaveVirtualBe(vbe, rec.blockEntityNbt);
                dirty = true;
            }
        }
        if (dirty) {
            BlockUiGraftSavedData.get(sl).setDirty();
        }
    }

    @SubscribeEvent
    public static void onContainerClose(PlayerContainerEvent.Close event) {
        Player p = event.getEntity();
        flushRemovedMenuSession(p, PROXIED_MENUS.remove(p.getUUID()));
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        Player p = event.getEntity();
        flushRemovedMenuSession(p, PROXIED_MENUS.remove(p.getUUID()));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onItemToss(net.minecraftforge.event.entity.item.ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer sp)) {
            return;
        }
        ProxiedMenuSession sess = PROXIED_MENUS.get(sp.getUUID());
        if (sess != null && sess.portable() && sess.portableEntityUuid() == null) {
            ItemStack tossed = event.getEntity().getItem();
            String sid = sess.portableSessionUid();
            ItemStack host = sess.portableHostStack();
            boolean match = (sid != null && !sid.isEmpty())
                    ? matchesSessionUid(tossed, sid)
                    : (host != null && (tossed == host || ItemStack.isSameItemSameTags(tossed, host)));
            if (match) {
                stripPortableSessionUid(tossed);
                stripPortableSessionUidFromPlayer(sp, sid);
                if (sess.portableBe() != null) {
                    CompoundTag prevUi = ConceptItemGrafting.getGraftedBlockUiPaperTag(tossed);
                    CompoundTag fallbackBe = prevUi != null ? prevUi.getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT) : null;
                    CompoundTag updatedBe = safeSaveVirtualBe(sess.portableBe(), fallbackBe);
                    ConceptItemGrafting.updateGraftedBlockUiBeNbt(tossed, updatedBe);
                }
                PROXIED_MENUS.remove(sp.getUUID());
                if (sp.containerMenu == sess.menu()) {
                    sp.closeContainer();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel sl) {
            ensureServerCacheLoaded(sl);
        }
    }

    @SubscribeEvent
    public static void onLevelSave(LevelEvent.Save event) {
        if (event.getLevel() instanceof ServerLevel sl) {
            flushDimensionVirtualBes(sl);
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel sl) {
            flushDimensionVirtualBes(sl);
            SERVER_RECORDS.remove(sl.dimension());
            Map<Long, BlockEntity> vmap = SERVER_VIRTUAL_BES.remove(sl.dimension());
            if (vmap != null) {
                for (BlockEntity vbe : vmap.values()) {
                    if (vbe != null) {
                        vbe.setRemoved();
                    }
                }
            }
            for (Map.Entry<UUID, ProxiedMenuSession> e : new ArrayList<>(PROXIED_MENUS.entrySet())) {
                if (sl.dimension().equals(e.getValue().dimension())) {
                    ProxiedMenuSession removed = PROXIED_MENUS.remove(e.getKey());
                    if (removed != null && sl.getServer() != null && sl.getServer().getPlayerList() != null) {
                        ServerPlayer sp = sl.getServer().getPlayerList().getPlayer(e.getKey());
                        if (sp != null) {
                            flushRemovedMenuSession(sp, removed);
                        }
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        if (event.getServer() != null && event.getServer().getPlayerList() != null) {
            for (ServerPlayer sp : event.getServer().getPlayerList().getPlayers()) {
                stripPortableSessionUidFromPlayer(sp, null);
            }
        }
        SERVER_RECORDS.clear();
        for (Map<Long, BlockEntity> vmap : SERVER_VIRTUAL_BES.values()) {
            for (BlockEntity vbe : vmap.values()) {
                if (vbe != null) {
                    vbe.setRemoved();
                }
            }
        }
        SERVER_VIRTUAL_BES.clear();
        PROXIED_MENUS.clear();
    }

    // =========================================================================
    // 5. BACKGROUND VIRTUAL BLOCK ENTITY TICK + SAVE + DROP ON BREAK
    // =========================================================================

    @SubscribeEvent
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void onServerTickVirtualBes(TickEvent.ServerTickEvent event) {
        if ((SERVER_VIRTUAL_BES.isEmpty() && SERVER_RECORDS.isEmpty() && PROXIED_MENUS.isEmpty())
                || event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!PROXIED_MENUS.isEmpty()) {
            for (Map.Entry<UUID, ProxiedMenuSession> entry : new ArrayList<>(PROXIED_MENUS.entrySet())) {
                ProxiedMenuSession sess = entry.getValue();
                if (!sess.portable() || sess.portableBe() == null) {
                    continue;
                }
                ServerPlayer sp = event.getServer().getPlayerList().getPlayer(entry.getKey());
                if (sp == null) {
                    continue;
                }
                if (sess.portableEntityUuid() != null) {
                    LivingEntity holder = resolvePortableHolder(sp.serverLevel(), sess.portableEntityUuid());
                    if (holder != null && holder.isAlive()
                            && holder.getPersistentData().contains(PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI, Tag.TAG_COMPOUND)) {
                        CompoundTag uiTag = holder.getPersistentData().getCompound(PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI);
                        if (!uiTag.getBoolean(JsonTraitPaperItem.TAG_UI_REMOTE_LINK)) {
                            tickPortableBlockEntity(sp.serverLevel(), sess.portableBe());
                            CompoundTag updatedBe = safeSaveVirtualBe(sess.portableBe(), uiTag.getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT));
                            uiTag.put(JsonTraitPaperItem.TAG_UI_BE_NBT, updatedBe);
                        }
                    } else if (sp.containerMenu == sess.menu()) {
                        sp.closeContainer();
                    }
                } else {
                    ItemStack liveHost = findPortableHostInPlayer(sp, sess);
                    if (liveHost != null) {
                        CompoundTag prevUi = ConceptItemGrafting.getGraftedBlockUiPaperTag(liveHost);
                        if (prevUi == null || !prevUi.getBoolean(JsonTraitPaperItem.TAG_UI_REMOTE_LINK)) {
                            tickPortableBlockEntity(sp.serverLevel(), sess.portableBe());
                            CompoundTag fallbackBe = prevUi != null ? prevUi.getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT) : null;
                            CompoundTag updatedBe = safeSaveVirtualBe(sess.portableBe(), fallbackBe);
                            ConceptItemGrafting.updateGraftedBlockUiBeNbt(liveHost, updatedBe);
                        }
                    } else {
                        if (recoverHostFromPortableBeIfNeeded(sp, sess)) {
                            PROXIED_MENUS.remove(entry.getKey());
                            stripPortableSessionUidFromPlayer(sp, sess.portableSessionUid());
                        }
                        if (sp.containerMenu == sess.menu()) {
                            sp.closeContainer();
                        }
                    }
                }
            }
        }
        if (SERVER_VIRTUAL_BES.isEmpty() && SERVER_RECORDS.isEmpty()) {
            return;
        }
        serverTickCounter++;
        boolean syncCycle = (serverTickCounter % 20 == 0);

        for (Map.Entry<ResourceKey<Level>, Map<Long, BlockEntity>> dimEntry : SERVER_VIRTUAL_BES.entrySet()) {
            ServerLevel sl = event.getServer().getLevel(dimEntry.getKey());
            if (sl == null) {
                continue;
            }
            Map<Long, UiGraftRecord> rmap = SERVER_RECORDS.get(dimEntry.getKey());
            if (rmap == null) {
                continue;
            }
            List<Map.Entry<Long, BlockEntity>> snapshot = new ArrayList<>(dimEntry.getValue().entrySet());
            for (Map.Entry<Long, BlockEntity> entry : snapshot) {
                BlockPos pos = BlockPos.of(entry.getKey());
                if (!sl.isLoaded(pos)) {
                    continue;
                }
                BlockEntity vbe = entry.getValue();
                UiGraftRecord rec = rmap.get(entry.getKey());
                if (vbe == null || rec == null || rec.remoteLink) {
                    continue;
                }
                BlockState uiState = rec.resolveUiState();
                TICKING_VIRTUAL_POS.set(pos);
                try {
                    BlockEntityTicker ticker = uiState.getTicker(sl, (BlockEntityType) vbe.getType());
                    if (ticker != null) {
                        ticker.tick(sl, pos, uiState, vbe);
                    }
                } catch (Throwable ignored) {
                } finally {
                    TICKING_VIRTUAL_POS.remove();
                }

                if (syncCycle) {
                    rec.blockEntityNbt = safeSaveVirtualBe(vbe, rec.blockEntityNbt);
                    BlockUiGraftSavedData.get(sl).setDirty();
                    String nextSummary = computeHudSummary(sl, rec, vbe);
                    if (!nextSummary.equals(rec.lastHudSummary)) {
                        rec.lastHudSummary = nextSummary;
                        syncGraftToDimension(sl, pos, rec, vbe);
                    }
                }
            }
        }

        if (syncCycle) {
            for (Map.Entry<ResourceKey<Level>, Map<Long, UiGraftRecord>> rDimEntry : SERVER_RECORDS.entrySet()) {
                ServerLevel sl = event.getServer().getLevel(rDimEntry.getKey());
                if (sl == null) {
                    continue;
                }
                List<BlockPos> stale = new ArrayList<>();
                for (Long key : rDimEntry.getValue().keySet()) {
                    BlockPos p = BlockPos.of(key);
                    if (sl.isLoaded(p) && sl.getBlockState(p).isAir()) {
                        stale.add(p);
                    }
                }
                for (BlockPos p : stale) {
                    dropAndClearGraft(sl, p);
                }
            }
        }
    }

    private static boolean recoverHostFromPortableBeIfNeeded(@Nullable Player player, @Nullable ProxiedMenuSession sess) {
        if (player == null || sess == null || !sess.portable() || sess.portableBe() == null
                || sess.portableEntityUuid() != null) {
            return false;
        }
        String sid = sess.portableSessionUid();
        ItemStack host = sess.portableHostStack();
        if ((sid == null || sid.isEmpty()) && (host == null || host.isEmpty())) {
            return false;
        }
        BlockEntity be = sess.portableBe();
        ItemStack extracted = ItemStack.EMPTY;
        if (be instanceof Container cont) {
            for (int i = 0; i < cont.getContainerSize(); i++) {
                ItemStack st = cont.getItem(i);
                boolean matched = (sid != null && !sid.isEmpty())
                        ? matchesSessionUid(st, sid)
                        : (host != null && (st == host || ItemStack.isSameItemSameTags(st, host)));
                if (!st.isEmpty() && matched) {
                    extracted = cont.removeItemNoUpdate(i);
                    cont.setChanged();
                    break;
                }
            }
        }
        if (extracted.isEmpty()) {
            final ItemStack[] capExtracted = {ItemStack.EMPTY};
            List<Direction> sides = new ArrayList<>();
            sides.add(null);
            java.util.Collections.addAll(sides, Direction.values());
            for (Direction side : sides) {
                be.getCapability(ForgeCapabilities.ITEM_HANDLER, side).ifPresent(handler -> {
                    if (!capExtracted[0].isEmpty()) {
                        return;
                    }
                    for (int i = 0; i < handler.getSlots(); i++) {
                        ItemStack st = handler.getStackInSlot(i);
                        boolean matched = (sid != null && !sid.isEmpty())
                                ? matchesSessionUid(st, sid)
                                : (host != null && (st == host || ItemStack.isSameItemSameTags(st, host)));
                        if (!st.isEmpty() && matched) {
                            ItemStack out = handler.extractItem(i, st.getCount(), false);
                            if (!out.isEmpty()) {
                                capExtracted[0] = out;
                                be.setChanged();
                                break;
                            }
                        }
                    }
                });
                if (!capExtracted[0].isEmpty()) {
                    extracted = capExtracted[0];
                    break;
                }
            }
        }
        if (extracted.isEmpty()) {
            return false;
        }
        stripPortableSessionUid(extracted);
        CompoundTag prevUi = ConceptItemGrafting.getGraftedBlockUiPaperTag(extracted);
        CompoundTag fallbackBe = prevUi != null ? prevUi.getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT) : null;
        CompoundTag updatedBe = safeSaveVirtualBe(be, fallbackBe);
        ConceptItemGrafting.updateGraftedBlockUiBeNbt(extracted, updatedBe);
        if (!player.getInventory().add(extracted)) {
            player.drop(extracted, false);
        }
        player.getInventory().setChanged();
        return true;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void tickPortableBlockEntity(ServerLevel sl, BlockEntity vbe) {
        if (sl == null || vbe == null) {
            return;
        }
        BlockState uiState = vbe.getBlockState();
        BlockPos pos = vbe.getBlockPos();
        TICKING_VIRTUAL_POS.set(pos);
        TICKING_PORTABLE_BE.set(vbe);
        try {
            BlockEntityTicker ticker = uiState.getTicker(sl, (BlockEntityType) vbe.getType());
            if (ticker != null) {
                ticker.tick(sl, pos, uiState, vbe);
            }
        } catch (Throwable ignored) {
        } finally {
            TICKING_PORTABLE_BE.remove();
            TICKING_VIRTUAL_POS.remove();
        }
    }

    private static void dropAndClearGraft(ServerLevel sl, BlockPos pos) {
        UiGraftRecord rec = getServerGraft(sl, pos);
        if (rec == null) {
            return;
        }
        for (Map.Entry<UUID, ProxiedMenuSession> entry : new ArrayList<>(PROXIED_MENUS.entrySet())) {
            ProxiedMenuSession sess = entry.getValue();
            if (sess.portable()) {
                continue;
            }
            if (sl.dimension().equals(sess.dimension()) && pos.equals(sess.anchorPos())) {
                PROXIED_MENUS.remove(entry.getKey());
                ServerPlayer viewer = sl.getServer().getPlayerList().getPlayer(entry.getKey());
                if (viewer != null) {
                    viewer.closeContainer();
                }
            }
        }
        if (rec.hasBlockEntity && !rec.remoteLink) {
            BlockEntity vbe = getVirtualBlockEntity(sl, pos);
            if (vbe instanceof Container cont) {
                Containers.dropContents(sl, pos, cont);
                cont.clearContent();
            } else if (vbe != null) {
                vbe.getCapability(ForgeCapabilities.ITEM_HANDLER).ifPresent(handler -> {
                    for (int i = 0; i < handler.getSlots(); i++) {
                        ItemStack st = handler.extractItem(i, Integer.MAX_VALUE, false);
                        if (!st.isEmpty()) {
                            Containers.dropItemStack(sl, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, st);
                        }
                    }
                });
            }
        }
        clearGraft(sl, pos);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHostBlockBreak(BlockEvent.BreakEvent event) {
        if (!event.isCanceled() && event.getLevel() instanceof ServerLevel sl) {
            dropAndClearGraft(sl, event.getPos());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel sl) || SERVER_RECORDS.isEmpty()) {
            return;
        }
        for (BlockPos pos : event.getAffectedBlocks()) {
            if (getServerGraft(sl, pos) != null) {
                dropAndClearGraft(sl, pos);
            }
        }
    }

    @SubscribeEvent
    public static void onPistonPre(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel sl) || SERVER_RECORDS.isEmpty()) {
            return;
        }
        var helper = event.getStructureHelper();
        if (helper != null && helper.resolve()) {
            for (BlockPos p : helper.getToPush()) {
                if (getServerGraft(sl, p) != null) {
                    event.setCanceled(true);
                    return;
                }
            }
            for (BlockPos p : helper.getToDestroy()) {
                if (getServerGraft(sl, p) != null) {
                    event.setCanceled(true);
                    return;
                }
            }
        }
    }

    // =========================================================================
    // 6. REAL-TIME HUD SUMMARY & CLIENT SYNC
    // =========================================================================

    private static CompoundTag safeSaveVirtualBe(@Nullable BlockEntity vbe, @Nullable CompoundTag fallback) {
        if (vbe != null) {
            try {
                return vbe.saveWithFullMetadata();
            } catch (Throwable ignored) {
            }
        }
        return fallback != null ? fallback.copy() : new CompoundTag();
    }

    public static String computeHudSummary(@Nullable Level level, UiGraftRecord rec, @Nullable BlockEntity vbe) {
        if (rec.remoteLink) {
            BlockPos rp = BlockPos.of(rec.remotePackedPos);
            return "远程链接原址 (" + rp.getX() + ", " + rp.getY() + ", " + rp.getZ() + ")";
        }
        if (vbe == null) {
            return "右键打开便携交互界面";
        }
        List<String> parts = new ArrayList<>();
        try {
            if (vbe instanceof Container cont) {
                int filled = 0;
                for (int i = 0; i < cont.getContainerSize(); i++) {
                    if (!cont.getItem(i).isEmpty()) {
                        filled++;
                    }
                }
                parts.add("储物 " + filled + "/" + cont.getContainerSize() + " 格");
            } else {
                vbe.getCapability(ForgeCapabilities.ITEM_HANDLER).ifPresent(h -> {
                    int filled = 0;
                    for (int i = 0; i < h.getSlots(); i++) {
                        if (!h.getStackInSlot(i).isEmpty()) {
                            filled++;
                        }
                    }
                    if (h.getSlots() > 0) {
                        parts.add("物品槽 " + filled + "/" + h.getSlots());
                    }
                });
            }
        } catch (Throwable ignored) {
        }
        CompoundTag tag = rec.blockEntityNbt;
        if (tag != null && tag.getShort("BurnTime") > 0) {
            parts.add("燃烧运行中");
        }
        try {
            vbe.getCapability(ForgeCapabilities.ENERGY).ifPresent(e ->
                    parts.add("⚡ " + e.getEnergyStored() + "/" + e.getMaxEnergyStored() + " FE"));
        } catch (Throwable ignored) {
        }
        try {
            vbe.getCapability(ForgeCapabilities.FLUID_HANDLER).ifPresent(f -> {
                if (f.getTanks() > 0 && !f.getFluidInTank(0).isEmpty()) {
                    parts.add("💧 " + f.getFluidInTank(0).getAmount() + "/" + f.getTankCapacity(0) + "mB");
                }
            });
        } catch (Throwable ignored) {
        }
        return parts.isEmpty() ? "虚拟方块实体运行中" : String.join(" · ", parts);
    }

    private static void syncGraftToDimension(ServerLevel sl, BlockPos pos, UiGraftRecord rec, @Nullable BlockEntity vbe) {
        CompoundTag beTag = (rec.hasBlockEntity && !rec.remoteLink)
                ? safeSaveVirtualBe(vbe, rec.blockEntityNbt)
                : new CompoundTag();
        String hud = rec.lastHudSummary.isEmpty() ? computeHudSummary(sl, rec, vbe) : rec.lastHudSummary;
        SyncBlockUiGraftPacket pkt = new SyncBlockUiGraftPacket(pos, false, rec.sourceBlockId, rec.sourceDisplayName,
                rec.remoteLink, rec.hasBlockEntity, rec.sourceBlockStateTag, beTag, hud,
                sl.dimension().location().toString(), false);
        if (sl.isLoaded(pos)) {
            ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> sl.getChunkAt(pos)), pkt);
        } else {
            ModNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(sl::dimension), pkt);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncAllToPlayer(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            flushRemovedMenuSession(sp, PROXIED_MENUS.remove(sp.getUUID()));
            syncAllToPlayer(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncAllToPlayer(sp);
        }
    }

    @SubscribeEvent
    public static void onChunkWatch(net.minecraftforge.event.level.ChunkWatchEvent.Watch event) {
        ServerPlayer sp = event.getPlayer();
        ServerLevel sl = event.getLevel();
        if (sp == null || sl == null) {
            return;
        }
        var cp = event.getPos();
        String dimId = sl.dimension().location().toString();
        Map<Long, UiGraftRecord> rmap = ensureServerCacheLoaded(sl);
        for (Map.Entry<Long, UiGraftRecord> e : rmap.entrySet()) {
            BlockPos pos = BlockPos.of(e.getKey());
            if ((pos.getX() >> 4) == cp.x && (pos.getZ() >> 4) == cp.z) {
                UiGraftRecord rec = e.getValue();
                BlockEntity vbe = rec.hasBlockEntity && !rec.remoteLink ? getVirtualBlockEntity(sl, pos) : null;
                CompoundTag beTag = safeSaveVirtualBe(vbe, rec.blockEntityNbt);
                String hud = rec.lastHudSummary.isEmpty() ? computeHudSummary(sl, rec, vbe) : rec.lastHudSummary;
                ModNetwork.sendToPlayer(sp, new SyncBlockUiGraftPacket(
                        pos, false, rec.sourceBlockId, rec.sourceDisplayName,
                        rec.remoteLink, rec.hasBlockEntity, rec.sourceBlockStateTag, beTag, hud, dimId, false));
            }
        }
    }

    private static void syncAllToPlayer(ServerPlayer sp) {
        ServerLevel sl = sp.serverLevel();
        String dimId = sl.dimension().location().toString();
        ModNetwork.sendToPlayer(sp, new SyncBlockUiGraftPacket(
                BlockPos.ZERO, false, "", "", false, false, new CompoundTag(), new CompoundTag(), "", dimId, true));
        Map<Long, UiGraftRecord> rmap = ensureServerCacheLoaded(sl);
        BlockPos center = sp.blockPosition();
        for (Map.Entry<Long, UiGraftRecord> e : rmap.entrySet()) {
            BlockPos pos = BlockPos.of(e.getKey());
            if (!sl.isLoaded(pos) || pos.distSqr(center) > 256.0 * 256.0) {
                continue;
            }
            UiGraftRecord rec = e.getValue();
            BlockEntity vbe = rec.hasBlockEntity && !rec.remoteLink ? getVirtualBlockEntity(sl, pos) : null;
            CompoundTag beTag = safeSaveVirtualBe(vbe, rec.blockEntityNbt);
            String hud = rec.lastHudSummary.isEmpty() ? computeHudSummary(sl, rec, vbe) : rec.lastHudSummary;
            ModNetwork.sendToPlayer(sp, new SyncBlockUiGraftPacket(
                    pos, false, rec.sourceBlockId, rec.sourceDisplayName,
                    rec.remoteLink, rec.hasBlockEntity, rec.sourceBlockStateTag, beTag, hud, dimId, false));
        }
    }

    public static void clearClientGrafts() {
        CLIENT_GRAFTS.clear();
        for (BlockEntity be : CLIENT_VIRTUAL_BES.values()) {
            if (be != null) {
                be.setRemoved();
            }
        }
        CLIENT_VIRTUAL_BES.clear();
    }

    public static void handleClientSync(@Nullable Level clientLevel, BlockPos pos, boolean remove,
                                        String sourceBlockId, String sourceDisplayName,
                                        boolean remoteLink, boolean hasBlockEntity,
                                        CompoundTag sourceStateTag, CompoundTag beNbt, String hudSummary) {
        long key = pos.asLong();
        if (remove) {
            CLIENT_GRAFTS.remove(key);
            BlockEntity prevClientBe = CLIENT_VIRTUAL_BES.remove(key);
            if (prevClientBe != null) {
                prevClientBe.setRemoved();
            }
            return;
        }
        CLIENT_GRAFTS.put(key, new ClientUiGraftInfo(
                sourceBlockId, sourceDisplayName, remoteLink, hudSummary, hasBlockEntity, sourceStateTag, beNbt));
        if (hasBlockEntity && !remoteLink && clientLevel != null) {
            try {
                BlockState uiState = !sourceStateTag.isEmpty()
                        ? NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), sourceStateTag)
                        : Blocks.AIR.defaultBlockState();
                if (uiState.isAir()) {
                    ResourceLocation rl = ResourceLocation.tryParse(sourceBlockId);
                    Block b = rl != null ? ForgeRegistries.BLOCKS.getValue(rl) : null;
                    uiState = b != null ? b.defaultBlockState() : Blocks.CHEST.defaultBlockState();
                }
                CompoundTag copy = beNbt.copy();
                copy.putInt("x", pos.getX());
                copy.putInt("y", pos.getY());
                copy.putInt("z", pos.getZ());
                BlockEntity be = BlockEntity.loadStatic(pos, uiState, copy);
                if (be != null) {
                    be.setLevel(clientLevel);
                    CLIENT_VIRTUAL_BES.put(key, be);
                }
            } catch (Throwable ignored) {
            }
        } else if (!hasBlockEntity || remoteLink) {
            CLIENT_VIRTUAL_BES.remove(key);
        }
    }

    @Nullable
    public static ClientUiGraftInfo getClientGraft(@Nullable BlockPos pos) {
        return pos != null ? CLIENT_GRAFTS.get(pos.asLong()) : null;
    }

    public static Map<Long, ClientUiGraftInfo> getClientGraftsView() {
        return java.util.Collections.unmodifiableMap(CLIENT_GRAFTS);
    }

    @Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
    public static class ClientCleanup {
        @SubscribeEvent
        public static void onClientLevelUnload(net.minecraftforge.event.level.LevelEvent.Unload event) {
            if (event.getLevel() instanceof Level lvl && lvl.isClientSide) {
                CLIENT_GRAFTS.clear();
                CLIENT_VIRTUAL_BES.clear();
            }
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            CLIENT_GRAFTS.clear();
            CLIENT_VIRTUAL_BES.clear();
        }
    }
}
