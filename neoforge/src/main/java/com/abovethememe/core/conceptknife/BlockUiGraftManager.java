package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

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
import net.minecraft.world.entity.item.FallingBlockEntity;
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
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import net.neoforged.neoforge.network.PacketDistributor;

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
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class BlockUiGraftManager {

    public static final String MUTED = "abovethememe:machine_ambient_removed";
    private static final String FALLING_MACHINE = "abovethememe:falling_machine";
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
        public CompoundTag machineData = new CompoundTag();
        public String hostId = "";
        public UUID mountId = UUID.randomUUID();
        public boolean returnable = true;
        private boolean detaching;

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
            Block b = rl != null ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(rl).orElse(null) : null;
            return (b != null && b != Blocks.AIR) ? b.defaultBlockState() : Blocks.CRAFTING_TABLE.defaultBlockState();
        }

        private boolean validSource() {
            var state = resolveUiState();
            return !state.isAir() && sourceBlockId.equals(String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock())));
        }

        CompoundTag clientState() {
            if (!machineData.getBoolean(MUTED)) return sourceBlockStateTag;
            var state = sourceBlockStateTag.copy();
            state.putBoolean(MUTED,true);
            return state;
        }

        public CompoundTag toTag() {
            CompoundTag t = new CompoundTag();
            t.put("machineData",machineData.copy());
            t.putString("hostId",hostId);
            t.putUUID("mountId",mountId);
            t.putBoolean("returnable",returnable);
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
            UiGraftRecord result = new UiGraftRecord(
                    t.getString("srcId"),
                    t.getCompound("srcState"),
                    t.getString("srcName"),
                    t.getBoolean("hasBe"),
                    t.getCompound("beNbt"),
                    t.getBoolean("remote"),
                    t.getString("rDim"),
                    t.getLong("rPos")
            );
            result.machineData = t.getCompound("machineData").copy();
            result.hostId = t.getString("hostId");
            // Older worlds did not record whether a paper was consumed. Keep existing machines recoverable.
            result.returnable = !t.contains("returnable",Tag.TAG_BYTE) || t.getBoolean("returnable");
            if (t.hasUUID("mountId")) result.mountId = t.getUUID("mountId");
            return result;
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
                                     @Nullable String portableSessionUid, @Nullable ServerPlayer mountedViewer) {
        public ProxiedMenuSession(AbstractContainerMenu menu, BlockPos anchorPos, ResourceKey<Level> dimension,
                                  boolean portable, @Nullable BlockEntity portableBe,
                                  @Nullable ItemStack portableHostStack, int portableSlot, @Nullable UUID portableEntityUuid,
                                  boolean remoteLink, @Nullable String remoteDimId, long remotePackedPos,
                                  @Nullable String portableSessionUid) {
            this(menu, anchorPos, dimension, portable, portableBe, portableHostStack, portableSlot,
                    portableEntityUuid, remoteLink, remoteDimId, remotePackedPos, portableSessionUid, null);
        }

        public ProxiedMenuSession(ServerPlayer viewer, BlockPos anchorPos, ResourceKey<Level> dimension) {
            this(viewer.containerMenu,anchorPos,dimension,false,null,null,-1,null,false,null,0L,null,viewer);
        }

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
        CompoundTag cargo = new CompoundTag();

        public static BlockUiGraftSavedData get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(BlockUiGraftSavedData::new, (tag, provider) -> BlockUiGraftSavedData.load(tag)), DATA_NAME);
        }

        public static BlockUiGraftSavedData load(CompoundTag tag) {
            BlockUiGraftSavedData data = new BlockUiGraftSavedData();
            data.cargo = tag.getCompound("machineCargo");
            ListTag list = tag.getList("uiGrafts", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag e = list.getCompound(i);
                long p = e.getLong("p");
                data.records.put(p, UiGraftRecord.fromTag(e));
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
            ListTag list = new ListTag();
            for (Map.Entry<Long, UiGraftRecord> e : records.entrySet()) {
                CompoundTag item = e.getValue().toTag();
                item.putLong("p", e.getKey());
                list.add(item);
            }
            tag.put("uiGrafts", list);
            if (!cargo.isEmpty()) tag.put("machineCargo",cargo.copy());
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
    static final ThreadLocal<VirtualMachineScope.Frame> TICKING_PORTABLE_BE = new ThreadLocal<>();

    private static int serverTickCounter = 0;

    private BlockUiGraftManager() {
    }

    public static boolean isInRemoteProxy() {
        return IN_REMOTE_PROXY.get();
    }

    @Nullable
    public static BlockPos getTickingVirtualPos() {
        var frame = TICKING_PORTABLE_BE.get();
        return frame == null ? null : frame.pos();
    }

    @Nullable
    public static BlockEntity getTickingPortableBe() {
        var frame = TICKING_PORTABLE_BE.get();
        return frame == null ? null : frame.machine();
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
        if (state.isAir() || isNonUiVanillaInteractive(state.getBlock())) {
            return false;
        }
        try {
            if (state.getMenuProvider(level, pos) != null) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        BlockEntity be = state.hasBlockEntity() ? level.getChunkAt(pos).getBlockEntity(pos) : null;
        if (be != null) {
            if (be instanceof MenuProvider || be instanceof Container
                    || Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK).isPresent()
                    || Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK).isPresent()
                    || Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK).isPresent()) {
                return true;
            }
        }
        return hasOverriddenUseMethod(state.getBlock().getClass());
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
                        Class<?>[] p = m.getParameterTypes();
                        if (name.equals("useWithoutItem") && java.util.Arrays.equals(p, new Class<?>[]{
                                BlockState.class, Level.class, BlockPos.class, Player.class, BlockHitResult.class})) return true;
                        if (name.equals("useItemOn") && java.util.Arrays.equals(p, new Class<?>[]{
                                net.minecraft.world.item.ItemStack.class, BlockState.class, Level.class,
                                BlockPos.class, Player.class, InteractionHand.class, BlockHitResult.class})) return true;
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
            BlockEntity be = rec.validSource() ? VirtualMachineScope.create(sl,pos,uiState,nbt) : null;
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

    @Nullable static BlockEntity peekVirtual(ServerLevel sl, BlockPos pos) {
        var map = SERVER_VIRTUAL_BES.get(sl.dimension());
        return map == null ? null : map.get(pos.asLong());
    }

    static void machineChanged(ServerLevel sl, BlockPos pos, UiGraftRecord rec, BlockEntity machine) {
        if (peekVirtual(sl,pos) != machine) return;
        rec.blockEntityNbt = safeSaveVirtualBe(machine, rec.blockEntityNbt);
        BlockUiGraftSavedData.get(sl).setDirty();
    }

    public static boolean isPortableOpen(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        for (var session : PROXIED_MENUS.values()) {
            if (session.portable() && (session.portableHostStack() == stack
                    || matchesSessionUid(stack,session.portableSessionUid()))) return true;
        }
        return false;
    }

    public static boolean isPortableOpen(LivingEntity holder) {
        for (var session : PROXIED_MENUS.values()) {
            if (session.portable() && holder.getUUID().equals(session.portableEntityUuid())) return true;
        }
        return false;
    }

    public static void replaced(ServerLevel level, BlockPos pos, BlockState actual) {
        var records = SERVER_RECORDS.get(level.dimension());
        if (records == null || records.isEmpty()) return;
        var rec = records.get(pos.asLong());
        if (rec == null || BlockFallTransfer.moving(level,pos)) return;
        if (actual.isAir() || !rec.hostId.isEmpty()
                && !rec.hostId.equals(String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(actual.getBlock())))) {
            detach(level,pos,rec,BlockHarvest.survival(level,pos),null);
        }
    }

    private static boolean mountedAt(ProxiedMenuSession session, ServerLevel level, BlockPos pos) {
        return !session.portable() && session.dimension().equals(level.dimension()) && session.anchorPos().equals(pos);
    }

    public static boolean isMountedOpen(ServerLevel level, BlockPos pos) {
        for (var session : PROXIED_MENUS.values()) {
            if (mountedAt(session,level,pos)) return true;
        }
        return false;
    }

    /** Preflight only. Forge can still cancel a break or refuse to remove the host after this point. */
    public static boolean canHarvest(ServerLevel level, BlockPos pos, Player player) {
        var records = SERVER_RECORDS.get(level.dimension());
        var rec = records == null ? null : records.get(pos.asLong());
        if (rec == null) return true;
        if (rec.detaching) return false;
        if (isMountedOpen(level,pos)) {
            ConceptSight.tell(player, Component.literal("有人正在使用这台机器，请先关闭界面再挖。"),true);
            return false;
        }
        if (!player.getAbilities().instabuild && rec.hasBlockEntity && !rec.remoteLink
                && captureMachine(level,pos,rec) == null) {
            ConceptSight.tell(player, Component.literal("无法保存这台机器的当前状态，已保留原方块。"),true);
            return false;
        }
        return true;
    }

    public static boolean recoverMachine(ServerLevel sl, BlockPos pos, String key, ServerPlayer receiver) {
        UiGraftRecord rec = getServerGraft(sl,pos);
        if (rec == null || !("machine:" + rec.mountId).equals(key)) return false;
        if (isMountedOpen(sl,pos)) {
            receiver.displayClientMessage(Component.literal("请先关闭这台机器的界面，再取回。"),true);
            return false;
        }
        return detach(sl,pos,rec,true,receiver);
    }

    private record MachineSnapshot(CompoundTag state, CompoundTag contents) {}

    /** Read the live inventory now. A stale periodic save could refund items removed since the last tick. */
    @Nullable private static MachineSnapshot captureMachine(ServerLevel sl, BlockPos pos, UiGraftRecord rec) {
        CompoundTag contents = rec.blockEntityNbt;
        CompoundTag state = rec.sourceBlockStateTag;
        BlockEntity machine = peekVirtual(sl,pos);
        if (machine != null) {
            try {
                // Some modded serializers query their own state through the level. The actual
                // host may already be air (harvest) or a different container (knife removal).
                contents = VirtualMachineScope.call(sl,pos,machine.getBlockState(),machine,() -> machine.saveWithFullMetadata(sl.registryAccess()));
                state = NbtUtils.writeBlockState(machine.getBlockState());
            } catch (RuntimeException | LinkageError e) {
                AboveTheMemeMod.LOGGER.warn("Cannot save mounted machine at {}",pos,e);
                return null;
            }
        }
        return new MachineSnapshot(state,contents);
    }

    private static ItemStack machinePaper(UiGraftRecord rec, @Nullable MachineSnapshot snapshot) {
        if (snapshot == null) return ItemStack.EMPTY;
        ItemStack paper = JsonTraitPaperItem.createBlockUiPaper(rec.sourceBlockId,rec.sourceDisplayName,
                snapshot.state(),rec.hasBlockEntity,snapshot.contents(),rec.remoteDimId,rec.remotePackedPos);
        if (rec.machineData.getBoolean(MUTED)) StackData.getOrCreateTag(paper).putBoolean(MUTED,true);
        StackData.getOrCreateTag(paper).putBoolean(JsonTraitPaperItem.TAG_UI_REMOTE_LINK,rec.remoteLink);
        return paper;
    }

    /** Transfer ownership to the falling entity only after the host was actually removed.
     * The machine is dormant in flight. No inventory remains addressable at the old position. */
    static void carryFalling(ServerLevel level, BlockPos origin, FallingBlockEntity falling) {
        var records = SERVER_RECORDS.get(level.dimension());
        var rec = records == null ? null : records.get(origin.asLong());
        if (rec == null || rec.detaching || level.getBlockState(origin).is(falling.getBlockState().getBlock())) return;
        if (falling.level() != level || falling.getPersistentData().contains(FALLING_MACHINE)
                || !rec.hostId.isEmpty() && !rec.hostId.equals(String.valueOf(
                        net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(falling.getBlockState().getBlock())))) {
            detach(level,origin,rec,true,null);
            return;
        }
        rec.detaching = true;
        try {
            closeMountedViewers(level,origin);
            var live = captureMachine(level,origin,rec);
            if (getServerGraft(level,origin) != rec) return;
            if (live == null) {
                // A mod failed to serialize after removal. Never move its old cached inventory.
                dropMachineContents(level,origin,peekVirtual(level,origin));
                clearGraft(level,origin);
                return;
            }
            rec.sourceBlockStateTag = live.state();
            rec.blockEntityNbt = live.contents();
            var payload = rec.toTag();
            payload.putUUID("carrier",falling.getUUID());
            payload.putString("dimension",level.dimension().location().toString());
            clearGraft(level,origin);
            falling.getPersistentData().put(FALLING_MACHINE,payload);
        } finally {
            rec.detaching = false;
        }
    }

    /** Landing and item fallback are competing terminal events. Vanilla may already have
     * discarded the entity when the item is spawned, so identify it by UUID and dimension. */
    @Nullable private static UiGraftRecord takeFalling(ServerLevel level, FallingBlockEntity falling) {
        var data = falling.getPersistentData();
        if (!data.contains(FALLING_MACHINE,Tag.TAG_COMPOUND)) return null;
        var payload = data.getCompound(FALLING_MACHINE);
        data.remove(FALLING_MACHINE);
        if (falling.level() != level || !payload.hasUUID("carrier") || !payload.hasUUID("mountId")
                || !falling.getUUID().equals(payload.getUUID("carrier")) || !payload.contains("returnable",Tag.TAG_BYTE)
                || !level.dimension().location().toString().equals(payload.getString("dimension"))) return null;
        return UiGraftRecord.fromTag(payload);
    }

    static void landFalling(ServerLevel level, FallingBlockEntity falling, BlockPos pos) {
        var rec = takeFalling(level,falling);
        if (rec == null) return;
        var host = level.getBlockState(pos);
        var records = ensureServerCacheLoaded(level);
        if (!host.isAir() && host.is(falling.getBlockState().getBlock()) && rec.validSource()
                && records.size() < 256 && !records.containsKey(pos.asLong())) {
            // A fresh placement invalidates an old knife screen. The remote target stays fixed.
            rec.hostId = String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(host.getBlock()));
            rec.mountId = UUID.randomUUID();
            if (BlockSeverSaveAndSync(level,pos,rec)) return;
        }
        refundFalling(level,pos,rec);
    }

    static void dropFalling(ServerLevel level, FallingBlockEntity falling, BlockPos pos) {
        var rec = takeFalling(level,falling);
        if (rec != null) refundFalling(level,pos,rec);
    }

    /** Never inspect a mounted machine at the landing coordinate. It can belong to another host. */
    private static void refundFalling(ServerLevel level, BlockPos pos, UiGraftRecord rec) {
        if (rec.returnable) {
            var paper = machinePaper(rec,new MachineSnapshot(rec.sourceBlockStateTag,rec.blockEntityNbt));
            PaperCargo.archive(level,paper);
            Block.popResource(level,pos,paper);
        } else spillMachine(level,pos,rec);
    }

    private static void spillMachine(ServerLevel level, BlockPos pos, UiGraftRecord rec) {
        if (rec.hasBlockEntity && !rec.remoteLink && rec.validSource()) {
            var state = rec.resolveUiState();
            var machine = VirtualMachineScope.create(level,pos,state,rec.blockEntityNbt);
            if (machine == null) return;
            try {
                VirtualMachineScope.call(level,pos,state,machine,() -> {
                    dropMachineContents(level,pos,machine);
                    return null;
                });
            } finally {
                machine.setRemoved();
            }
        }
    }

    // =========================================================================
    // 3. GRAFTING UI PAPER ONTO ANY NORMAL BLOCK & CLEARING
    // =========================================================================

    public static boolean graftUiPaperOntoBlock(ServerLevel sl, ServerPlayer sp, BlockPos pos, ItemStack paper) {
        return graftUiPaperOntoBlock(sl,sp,pos,paper,false);
    }

    static boolean graftUiPaperOntoBlock(ServerLevel sl, ServerPlayer sp, BlockPos pos, ItemStack paper, boolean recovery) {
        var returned = BlockReturn.apply(sl, pos, sp, paper, false);
        if (returned != net.minecraft.world.InteractionResult.PASS) return returned.consumesAction();
        BlockState hostState = sl.getBlockState(pos);
        if (hostState.isAir() || StackData.getTag(paper) == null || !JsonTraitPaperItem.KIND_BLOCK_UI.equals(
                StackData.getTag(paper).getString(JsonTraitPaperItem.TAG_PAPER_KIND))) return false;
        Map<Long, UiGraftRecord> rmap = ensureServerCacheLoaded(sl);
        if (rmap.size() >= 256 && !rmap.containsKey(pos.asLong())) {
            sp.displayClientMessage(Component.literal("✦ 当前维度虚拟 UI 嫁接数量已达上限 (256)！")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (rmap.containsKey(pos.asLong())) {
            sp.displayClientMessage(Component.literal("✦ 这里已有机器，请用概念刀选「取回机器」。")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }

        CompoundTag tag = StackData.getOrCreateTag(paper);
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
        rec.returnable = recovery || !sp.getAbilities().instabuild;
        if (tag.getBoolean(MUTED)) rec.machineData.putBoolean(MUTED,true);
        rec.hostId = String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(hostState.getBlock()));
        if (!rec.validSource() || !BlockSeverSaveAndSync(sl, pos, rec)) {
            sp.displayClientMessage(Component.literal("机器来源或存档不匹配，纸张已保留。").withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        return true;
    }

    private static boolean BlockSeverSaveAndSync(ServerLevel sl, BlockPos pos, UiGraftRecord rec) {
        BlockEntity vbe = rebuildServerVirtualBe(sl, pos, rec);
        if (rec.hasBlockEntity && !rec.remoteLink && vbe == null) return false;
        if (vbe != null) rec.blockEntityNbt = safeSaveVirtualBe(vbe,rec.blockEntityNbt);
        BlockUiGraftSavedData data = BlockUiGraftSavedData.get(sl);
        data.records.put(pos.asLong(), rec);
        data.setDirty();
        SERVER_RECORDS.computeIfAbsent(sl.dimension(), k -> new ConcurrentHashMap<>()).put(pos.asLong(), rec);
        MachineDispenser.installed(sl,pos,rec,vbe);
        rec.lastHudSummary = computeHudSummary(sl, rec, vbe);
        syncGraftToDimension(sl, pos, rec, vbe);
        return true;
    }

    /** Validate and rebuild a private copy first. Cancelled strokes never detach a menu or inventory. */
    @Nullable static Runnable stageMove(ServerLevel sl, BlockPos from, BlockPos to) {
        var rec=getServerGraft(sl,from);
        if (rec==null) return ()->{};
        if (rec.detaching || !rec.validSource()) return null;
        var snapshot=captureMachine(sl,from,rec);
        if (snapshot==null) return null;
        var tag=rec.toTag();
        tag.put("srcState",snapshot.state.copy());
        var contents=snapshot.contents.copy();
        if (rec.hasBlockEntity && !rec.remoteLink) {
            contents.putInt("x",to.getX());
            contents.putInt("y",to.getY());
            contents.putInt("z",to.getZ());
            tag.put("beNbt",contents);
        }
        var moved=UiGraftRecord.fromTag(tag);
        var machine=rec.hasBlockEntity && !rec.remoteLink
                ? VirtualMachineScope.create(sl,to,moved.resolveUiState(),contents) : null;
        if (rec.hasBlockEntity && !rec.remoteLink && machine==null) return null;
        return ()->{
            closeMountedViewers(sl,from);
            clearGraft(sl,from);
            var data=BlockUiGraftSavedData.get(sl);
            data.records.put(to.asLong(),moved);
            data.setDirty();
            SERVER_RECORDS.computeIfAbsent(sl.dimension(),k->new ConcurrentHashMap<>()).put(to.asLong(),moved);
            if (machine!=null)
                SERVER_VIRTUAL_BES.computeIfAbsent(sl.dimension(),k->new ConcurrentHashMap<>()).put(to.asLong(),machine);
            moved.lastHudSummary=computeHudSummary(sl,moved,machine);
            syncGraftToDimension(sl,to,moved,machine);
        };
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
        PacketDistributor.sendToPlayersInDimension(sl,ModNetwork.CHANNEL.wrap(
                new SyncBlockUiGraftPacket(pos, true, "", "", false, false, new CompoundTag(), new CompoundTag(), "",
                        sl.dimension().location().toString(), false)));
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
        if (ConceptKnifeDispatcher.isUsingConceptKnife(actor)
                || actor.getMainHandItem().getItem() instanceof JsonTraitPaperItem) {
            return;
        }
        BlockPos pos = event.getPos();
        BlockState host = event.getLevel().getBlockState(pos);
        boolean dual = host.hasBlockEntity() || hasOverriddenUseMethod(host.getBlock().getClass());
        if (dual != actor.isShiftKeyDown() || (dual && !actor.getMainHandItem().isEmpty())) return;
        if (dual && event.getFace() != Direction.UP && BlockMechanicManager.hasGraftFlag(
                event.getLevel(),pos,BlockMechanicManager.GRAFT_ABILITY)) return;
        if (event.getUseBlock() == net.neoforged.neoforge.common.util.TriState.FALSE
                || !event.getLevel().mayInteract(actor,pos)) return;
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

    // A block trait lends the wearer's ordinary menu (the same one as the G skill).
    // A cut UI core instead owns a real inventory on the item and always takes priority.
    private static final Map<String, java.util.function.Consumer<ServerPlayer>> PORTABLE_MENUS = Map.of(
            "crafting_table", EntityBlockMiningHandler::openPortableCraftingMenu,
            "anvil", EntityBlockMiningHandler::openPortableAnvilMenu,
            "chipped_anvil", EntityBlockMiningHandler::openPortableAnvilMenu,
            "damaged_anvil", EntityBlockMiningHandler::openPortableAnvilMenu,
            "stonecutter", EntityBlockMiningHandler::openPortableStonecutterMenu,
            "enchanting_table", EntityBlockMiningHandler::openPortableEnchantingMenu,
            "grindstone", EntityBlockMiningHandler::openPortableGrindstoneMenu,
            "loom", EntityBlockMiningHandler::openPortableLoomMenu,
            "ender_chest", EntityBlockMiningHandler::openPortableEnderChestMenu);

    @Nullable
    static boolean isMenuKey(String key) {
        return "chest".equals(key) || PORTABLE_MENUS.containsKey(key);
    }

    static java.util.function.Consumer<ServerPlayer> menuTrait(ItemStack stack) {
        var traits = ConceptItemGrafting.getGraftedTraitsTag(stack);
        for (int i = 0; i < traits.size(); i++) {
            String special = traits.getCompound(i).getString("specialKind");
            if ("chest".equals(special)) return sp -> EntityBlockMiningHandler.openPortableChestMenu(sp,sp);
            var open = PORTABLE_MENUS.get(special);
            if (open != null) return open;
        }
        return null;
    }

    private static boolean openWorkstation(String id, ServerPlayer viewer) {
        if (!id.startsWith("minecraft:")) return false;
        var open = PORTABLE_MENUS.get(id.substring("minecraft:".length()));
        if (open == null) return false;
        open.accept(viewer);
        return true;
    }

    public static boolean openPortableItemUi(ServerLevel sl, ServerPlayer sp, ItemStack hostStack, CompoundTag uiPaperTag) {
        if (sl == null || sp == null || uiPaperTag == null || uiPaperTag.isEmpty()) {
            return false;
        }
        if (isPortableOpen(hostStack)) return false;
        if (hostStack != null && hostStack.getCount() == 1) PortableMachineTicker.beforeOpen(sl,sp,uiPaperTag);
        String srcId = uiPaperTag.getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID);
        if (openWorkstation(srcId, sp)) return true;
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
        // Empty and older chest cores may have no saved block entity. Construct the
        // chest on this stack rather than redirecting to the user's personal storage.
        if ("minecraft:chest".equals(srcId) || "minecraft:trapped_chest".equals(srcId)
                || "minecraft:barrel".equals(srcId)) hasBe = true;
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
        BlockEntity portableBe = hasBe ? VirtualMachineScope.create(sl,anchor,uiState,beNbt) : null;
        AbstractContainerMenu beforeMenu = sp.containerMenu;
        boolean opened = rec.validSource() && (!hasBe || portableBe != null)
                && openPortable(sl,sp,anchor,uiState,portableBe,beforeMenu);
        if (opened && sp.containerMenu != sp.inventoryMenu && sp.containerMenu != beforeMenu) {
            if (portableBe != null) uiPaperTag.putBoolean(JsonTraitPaperItem.TAG_UI_HAS_BE,true);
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
        if (isPortableOpen(holder)) return false;
        PortableMachineTicker.beforeOpen(sl,holder,uiPaperTag);
        String srcId = uiPaperTag.getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID);
        if (openWorkstation(srcId, viewer)) return true;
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
        if (("minecraft:chest".equals(srcId) || "minecraft:trapped_chest".equals(srcId)) && !hasBe && beNbt.isEmpty()) {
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
        BlockEntity portableBe = hasBe ? VirtualMachineScope.create(sl,anchor,uiState,beNbt) : null;
        AbstractContainerMenu beforeMenu = viewer.containerMenu;
        boolean opened = rec.validSource() && (!hasBe || portableBe != null)
                && openPortable(sl,viewer,anchor,uiState,portableBe,beforeMenu);
        if (opened && viewer.containerMenu != viewer.inventoryMenu && viewer.containerMenu != beforeMenu) {
            PROXIED_MENUS.put(viewer.getUUID(), new ProxiedMenuSession(
                    viewer.containerMenu, anchor.immutable(), sl.dimension(), true, portableBe, null, -1, holder.getUUID()));
            return true;
        }
        return false;
    }

    private static boolean openMenuWithModCompat(ServerPlayer sp, BlockState uiState, BlockPos pos,
                                                 MenuProvider mp, AbstractContainerMenu beforeMenu) {
        ResourceLocation rl = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(uiState.getBlock());
        boolean isModded = rl != null && !"minecraft".equals(rl.getNamespace());
        if (isModded) {
            try {
                sp.openMenu(mp, pos);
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
        if (rec.detaching) return InteractionResult.FAIL;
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
                    false, true, rec.clientState(), rec.blockEntityNbt, rec.lastHudSummary,
                    sl.dimension().location().toString(), false));
        }

        if (!rec.validSource() || rec.hasBlockEntity && vbe == null) return InteractionResult.FAIL;
        return VirtualMachineScope.call(sl,pos,uiState,vbe,() -> openMounted(sl,sp,pos,hand,hit,rec,uiState,vbe));
    }

    private static boolean openPortable(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state,
                                        @Nullable BlockEntity machine, AbstractContainerMenu before) {
        return VirtualMachineScope.call(level,pos,state,machine,() -> {
            try {
                MenuProvider provider = machine instanceof MenuProvider mp ? mp : state.getMenuProvider(level,pos);
                return provider != null && openMenuWithModCompat(player,state,pos,provider,before);
            } catch (RuntimeException | LinkageError e) {
                AboveTheMemeMod.LOGGER.warn("Cannot open portable machine {}",state,e);
                return false;
            }
        });
    }

    private static InteractionResult openMounted(ServerLevel sl, ServerPlayer sp, BlockPos pos,
            InteractionHand hand, BlockHitResult hit, UiGraftRecord rec, BlockState uiState, @Nullable BlockEntity vbe) {
        AbstractContainerMenu beforeMenu = sp.containerMenu;
        boolean opened = false;

        if (vbe instanceof MenuProvider mp) {
            ResourceLocation rl = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(uiState.getBlock());
            boolean isModded = rl != null && !"minecraft".equals(rl.getNamespace());
            if (isModded) {
                try {
                    sp.openMenu(mp, pos);
                    opened = (sp.containerMenu != beforeMenu && sp.containerMenu != sp.inventoryMenu);
                } catch (RuntimeException | LinkageError failure) {
                    AboveTheMemeMod.LOGGER.warn("Cannot open mounted menu {} at {}",uiState,pos,failure);
                }
            }
            if (!opened) {
                try {
                    sp.openMenu(mp);
                    opened = (sp.containerMenu != beforeMenu && sp.containerMenu != sp.inventoryMenu);
                } catch (RuntimeException | LinkageError failure) {
                    AboveTheMemeMod.LOGGER.warn("Cannot open mounted menu {} at {}",uiState,pos,failure);
                }
            }
        }

        if (!opened) {
            MenuProvider stateMp = null;
            try {
                stateMp = uiState.getMenuProvider(sl, pos);
            } catch (RuntimeException | LinkageError failure) {
                    AboveTheMemeMod.LOGGER.warn("Cannot open mounted menu {} at {}",uiState,pos,failure);
            }
            if (stateMp != null) {
                try {
                    sp.openMenu(stateMp);
                    opened = (sp.containerMenu != beforeMenu && sp.containerMenu != sp.inventoryMenu);
                } catch (RuntimeException | LinkageError failure) {
                    AboveTheMemeMod.LOGGER.warn("Cannot open mounted menu {} at {}",uiState,pos,failure);
                }
            }
        }

        if (!opened) {
            try {
                BlockHitResult syntheticHit = hit != null ? hit : new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
                com.abovethememe.port.Port.use(uiState,sl, sp, hand, syntheticHit);
                opened = (sp.containerMenu != beforeMenu && sp.containerMenu != sp.inventoryMenu);
            } catch (Throwable t) {
                AboveTheMemeMod.LOGGER.debug("Block.use fallback exception for {}: {}", rec.sourceBlockId, t.getMessage());
            }
        }

        if (sp.containerMenu != sp.inventoryMenu && sp.containerMenu != beforeMenu) {
            PROXIED_MENUS.put(sp.getUUID(), new ProxiedMenuSession(sp, pos.immutable(), sl.dimension()));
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
            ConceptSight.tell(sp, Component.literal("✦ 远程链接维度信息无效！").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        ServerLevel targetLevel = sl.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dimRl));
        if (targetLevel == null) {
            ConceptSight.tell(sp, Component.literal("✦ 远程链接目标维度不可用！").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        BlockPos remotePos = BlockPos.of(rec.remotePackedPos);
        if (!targetLevel.isLoaded(remotePos)) {
            ConceptSight.tell(sp, Component.literal("✦ 远程链接目标所在区块未加载！").withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.FAIL;
        }
        if (!targetLevel.mayInteract(sp, remotePos)) {
            ConceptSight.tell(sp, Component.literal("✦ 你没有权限访问远程目标位置！").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        BlockState rState = targetLevel.getBlockState(remotePos);
        ResourceLocation actualId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(rState.getBlock());
        if (rState.isAir() || (rec.sourceBlockId != null && !rec.sourceBlockId.isEmpty()
                && (actualId == null || !rec.sourceBlockId.equals(actualId.toString())))) {
            ConceptSight.tell(sp, Component.literal("✦ 远程原方块已被破坏或替换，链接失效！").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }

        AbstractContainerMenu beforeMenu = sp.containerMenu;
        IN_REMOTE_PROXY.set(true);
        try {
            BlockHitResult remoteHit = new BlockHitResult(Vec3.atCenterOf(remotePos),
                    hit != null ? hit.getDirection() : Direction.UP, remotePos, false);
            try {
                com.abovethememe.port.Port.use(rState,targetLevel, sp, hand, remoteHit);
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
                PROXIED_MENUS.put(sp.getUUID(), new ProxiedMenuSession(sp, anchorPos.immutable(), sl.dimension()));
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

    /** stopOpen may read and update the block just as startOpen does, e.g. a multipart fridge. */
    public static void removeMenu(Player player, AbstractContainerMenu menu, Runnable remove) {
        ProxiedMenuSession session = PROXIED_MENUS.get(player.getUUID());
        if (session != null && session.menu() == menu && !session.remoteLink()
                && player.level() instanceof ServerLevel level && level.dimension().equals(session.dimension())) {
            BlockEntity machine = session.portable() ? session.portableBe() : peekVirtual(level,session.anchorPos());
            if (machine != null && machine.getLevel() == level) {
                VirtualMachineScope.call(level,machine.getBlockPos(),machine.getBlockState(),machine,() -> {
                    remove.run();
                    return null;
                });
                return;
            }
        }
        remove.run();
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
            StackData.getOrCreateTag(stack).putString(TAG_PORTABLE_SESSION_UID, sid);
        }
    }

    private static void stripPortableSessionUid(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !StackData.hasTag(stack)) {
            return;
        }
        CompoundTag tag = StackData.getTag(stack);
        if (tag.contains(TAG_PORTABLE_SESSION_UID)) {
            tag.remove(TAG_PORTABLE_SESSION_UID);
            if (tag.isEmpty()) {
                StackData.setTag(stack, null);
            }
        }
    }

    private static boolean matchesSessionUid(@Nullable ItemStack stack, @Nullable String sid) {
        return stack != null && !stack.isEmpty() && StackData.hasTag(stack)
                && sid != null && !sid.isEmpty()
                && sid.equals(StackData.getTag(stack).getString(TAG_PORTABLE_SESSION_UID));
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
    public static void onItemToss(net.neoforged.neoforge.event.entity.item.ItemTossEvent event) {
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
                    : (host != null && (tossed == host || ItemStack.isSameItemSameComponents(tossed, host)));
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
    public static void onServerTickVirtualBes(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if ((SERVER_VIRTUAL_BES.isEmpty() && SERVER_RECORDS.isEmpty() && PROXIED_MENUS.isEmpty())
               ) {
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
                            markOpenTick(sp.serverLevel(),sess.portableBe(),uiTag);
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
                            if (prevUi != null) markOpenTick(sp.serverLevel(),sess.portableBe(),prevUi);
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
                if (PistonTransit.moving(sl,pos)) continue;
                BlockEntity vbe = entry.getValue();
                UiGraftRecord rec = rmap.get(entry.getKey());
                // An earlier callback may have made a neighbour fall and installed a new
                // machine at the old coordinate. The tick snapshot must not follow that key.
                if (vbe == null || rec == null || rec.remoteLink || rec.detaching
                        || vbe.isRemoved() || peekVirtual(sl,pos) != vbe) {
                    continue;
                }
                BlockState uiState = MachineAutomation.prepare(sl,pos,vbe.getBlockState(),vbe);
                MachineDispenser.tick(sl,pos,rec,vbe);
                if (vbe.isRemoved() || peekVirtual(sl,pos) != vbe) continue;
                tickMachine(sl,pos,uiState,vbe);

                if (syncCycle && !vbe.isRemoved() && peekVirtual(sl,pos) == vbe) {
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
                    var rec = getServerGraft(sl,p);
                    if (rec != null) detach(sl,p,rec,false,null);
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
                        : (host != null && (st == host || ItemStack.isSameItemSameComponents(st, host)));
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
                Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, side).ifPresent(handler -> {
                    if (!capExtracted[0].isEmpty()) {
                        return;
                    }
                    for (int i = 0; i < handler.getSlots(); i++) {
                        ItemStack st = handler.getStackInSlot(i);
                        boolean matched = (sid != null && !sid.isEmpty())
                                ? matchesSessionUid(st, sid)
                                : (host != null && (st == host || ItemStack.isSameItemSameComponents(st, host)));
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

    private static void markOpenTick(ServerLevel level, BlockEntity machine, CompoundTag paper) {
        PortableMachineTicker.markTick(level,paper);
        paper.put(JsonTraitPaperItem.TAG_UI_STATE_NBT,NbtUtils.writeBlockState(machine.getBlockState()));
    }

    private static void tickPortableBlockEntity(ServerLevel sl, BlockEntity machine) {
        tickMachine(sl,machine.getBlockPos(),machine.getBlockState(),machine);
    }

    private static final java.util.Set<Class<?>> FAILED_TICKERS = ConcurrentHashMap.newKeySet();

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void tickMachine(ServerLevel level, BlockPos pos, BlockState state, BlockEntity machine) {
        try {
            BlockEntityTicker ticker = state.getTicker(level,(BlockEntityType) machine.getType());
            if (ticker != null) VirtualMachineScope.call(level,pos,state,machine,() -> {
                ticker.tick(level,pos,state,machine);
                return null;
            });
        } catch (RuntimeException | LinkageError ex) {
            if (FAILED_TICKERS.add(machine.getClass()))
                AboveTheMemeMod.LOGGER.warn("Machine ticker failed at {} for {}",pos,state,ex);
        }
    }

    /** Knife removal and actual survival harvest share one transfer. No paper is spawned before
     * the mount disappears, and a machine paper and loose contents are mutually exclusive. */
    private static boolean detach(ServerLevel sl, BlockPos pos, UiGraftRecord rec, boolean recover,
                                  @Nullable ServerPlayer receiver) {
        if (rec.detaching) return false;
        rec.detaching = true;
        try {
            // A direct replacement (explosion, command, etc.) need not have passed the preflight.
            closeMountedViewers(sl,pos);
            boolean mining = receiver == null && recover && BlockHarvest.survival(sl,pos);
            var snapshot = recover && (mining || rec.returnable) ? captureMachine(sl,pos,rec) : null;
            ItemStack paper = machinePaper(rec,snapshot);
            if (receiver != null && rec.returnable && paper.isEmpty()) {
                receiver.displayClientMessage(Component.literal("机器状态保存失败，已保留在原方块上。"),true);
                return false;
            }
            if (getServerGraft(sl,pos) != rec) return false;
            if (paper.isEmpty() && rec.hasBlockEntity && !rec.remoteLink)
                dropMachineContents(sl,pos,getVirtualBlockEntity(sl,pos));
            clearGraft(sl,pos);
            if (mining && snapshot != null && !paper.isEmpty()) {
                rec.sourceBlockStateTag = snapshot.state();
                rec.blockEntityNbt = snapshot.contents();
                BlockHarvest.machine(paper, () -> spillMachine(sl,pos,rec));
            } else if (!paper.isEmpty()) {
                PaperCargo.archive(sl,paper);
                if (!PaperCargo.storeCut(receiver, paper)) Block.popResource(sl,pos,paper);
                if (receiver != null) receiver.getInventory().setChanged();
            }
            return true;
        } finally {
            rec.detaching = false;
        }
    }

    private static void closeMountedViewers(ServerLevel sl, BlockPos pos) {
        for (Map.Entry<UUID, ProxiedMenuSession> entry : new ArrayList<>(PROXIED_MENUS.entrySet())) {
            ProxiedMenuSession sess = entry.getValue();
            if (mountedAt(sess,sl,pos) && PROXIED_MENUS.remove(entry.getKey(),sess)) {
                ServerPlayer viewer = sess.mountedViewer() != null ? sess.mountedViewer()
                        : sl.getServer().getPlayerList().getPlayer(entry.getKey());
                if (viewer != null && viewer.containerMenu == sess.menu()) {
                    viewer.closeContainer();
                }
            }
        }
    }

    private static void dropMachineContents(ServerLevel sl, BlockPos pos, @Nullable BlockEntity vbe) {
        if (vbe instanceof Container cont) {
            Containers.dropContents(sl, pos, cont);
            cont.clearContent();
        } else if (vbe != null) {
            Port.getCapability(vbe, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK).ifPresent(handler -> {
                for (int i = 0; i < handler.getSlots(); i++) {
                    ItemStack st = handler.extractItem(i, Integer.MAX_VALUE, false);
                    if (!st.isEmpty()) {
                        Containers.dropItemStack(sl, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, st);
                    }
                }
            });
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHostBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel sl && !canHarvest(sl,event.getPos(),event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    // =========================================================================
    // 6. REAL-TIME HUD SUMMARY & CLIENT SYNC
    // =========================================================================

    private static CompoundTag safeSaveVirtualBe(@Nullable BlockEntity vbe, @Nullable CompoundTag fallback) {
        if (vbe != null) {
            try {
                return Port.saveWithFullMetadata(vbe);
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
                Port.getCapability(vbe, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK).ifPresent(h -> {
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
            Port.getCapability(vbe, net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK).ifPresent(e ->
                    parts.add("⚡ " + e.getEnergyStored() + "/" + e.getMaxEnergyStored() + " FE"));
        } catch (Throwable ignored) {
        }
        try {
            Port.getCapability(vbe, net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK).ifPresent(f -> {
                if (f.getTanks() > 0 && !f.getFluidInTank(0).isEmpty()) {
                    parts.add("💧 " + f.getFluidInTank(0).getAmount() + "/" + f.getTankCapacity(0) + "mB");
                }
            });
        } catch (Throwable ignored) {
        }
        return parts.isEmpty() ? "虚拟方块实体运行中" : String.join(" · ", parts);
    }

    static void syncGraftToDimension(ServerLevel sl, BlockPos pos, UiGraftRecord rec, @Nullable BlockEntity vbe) {
        CompoundTag beTag = (rec.hasBlockEntity && !rec.remoteLink)
                ? safeSaveVirtualBe(vbe, rec.blockEntityNbt)
                : new CompoundTag();
        String hud = rec.lastHudSummary.isEmpty() ? computeHudSummary(sl, rec, vbe) : rec.lastHudSummary;
        SyncBlockUiGraftPacket pkt = new SyncBlockUiGraftPacket(pos, false, rec.sourceBlockId, rec.sourceDisplayName,
                rec.remoteLink, rec.hasBlockEntity, rec.clientState(), beTag, hud,
                sl.dimension().location().toString(), false);
        if (sl.isLoaded(pos)) {
            PacketDistributor.sendToPlayersTrackingChunk(sl,new net.minecraft.world.level.ChunkPos(pos),ModNetwork.CHANNEL.wrap(pkt));
        } else {
            PacketDistributor.sendToPlayersInDimension(sl,ModNetwork.CHANNEL.wrap( pkt));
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
    public static void onChunkWatch(net.neoforged.neoforge.event.level.ChunkWatchEvent.Watch event) {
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
                        rec.remoteLink, rec.hasBlockEntity, rec.clientState(), beTag, hud, dimId, false));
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
                    rec.remoteLink, rec.hasBlockEntity, rec.clientState(), beTag, hud, dimId, false));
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
        var old = CLIENT_VIRTUAL_BES.remove(key);
        if (old != null) old.setRemoved();
        if (hasBlockEntity && !remoteLink && clientLevel != null) {
            try {
                BlockState uiState = !sourceStateTag.isEmpty()
                        ? NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), sourceStateTag)
                        : Blocks.AIR.defaultBlockState();
                if (uiState.isAir()) {
                    ResourceLocation rl = ResourceLocation.tryParse(sourceBlockId);
                    Block b = rl != null ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(rl).orElse(null) : null;
                    uiState = b != null ? b.defaultBlockState() : Blocks.CHEST.defaultBlockState();
                }
                CompoundTag copy = beNbt.copy();
                copy.putInt("x", pos.getX());
                copy.putInt("y", pos.getY());
                copy.putInt("z", pos.getZ());
                BlockEntity be = BlockEntity.loadStatic(pos, uiState, copy, com.abovethememe.port.Port.registries());
                if (be != null) {
                    be.setLevel(clientLevel);
                    CLIENT_VIRTUAL_BES.put(key, be);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    @Nullable
    public static ClientUiGraftInfo getClientGraft(@Nullable BlockPos pos) {
        return pos != null ? CLIENT_GRAFTS.get(pos.asLong()) : null;
    }

    @Nullable public static BlockState clientMachineDisplay(BlockPos pos) {
        if (CLIENT_VIRTUAL_BES.isEmpty()) return null;
        var machine = CLIENT_VIRTUAL_BES.get(pos.asLong());
        if (machine == null) return null;
        var info = getClientGraft(pos);
        if (info == null || info.remoteLink() || info.sourceStateTag().getBoolean(MUTED)) return null;
        var state = machine.getBlockState();
        return BlockAmbience.supports(state) ? state : null;
    }

    public static Map<Long, ClientUiGraftInfo> getClientGraftsView() {
        return java.util.Collections.unmodifiableMap(CLIENT_GRAFTS);
    }

    @net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
    public static class ClientCleanup {
        @SubscribeEvent
        public static void onClientLevelUnload(net.neoforged.neoforge.event.level.LevelEvent.Unload event) {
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
