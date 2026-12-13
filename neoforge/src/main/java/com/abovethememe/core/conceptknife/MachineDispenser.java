package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockUiGraftManager.UiGraftRecord;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.mixin.MachineDispenserAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.function.Consumer;

/**
 * Redstone and portable entry points for complete dispenser/dropper UI papers.
 * Inventory selection, Forge registration dispatch and container insertion belong to the source block.
 * A queued shot belongs to a mounted record only. Moving the paper never transfers a pending tick.
 */
public final class MachineDispenser {
    private static final String POWERED = "dispenserInput", DUE = "dispenserDue";
    private static final int DELAY = 4;
    private static final ThreadLocal<DispenserBlockEntity> CALLBACK = new ThreadLocal<>();

    private MachineDispenser() {}

    @Nullable
    private static DispenserBlock source(@Nullable CompoundTag tag) {
        if (tag == null || !JsonTraitPaperItem.KIND_BLOCK_UI.equals(tag.getString(JsonTraitPaperItem.TAG_PAPER_KIND))
                || !tag.getBoolean(JsonTraitPaperItem.TAG_UI_HAS_BE) || tag.getBoolean(JsonTraitPaperItem.TAG_UI_REMOTE_LINK))
            return null;
        ResourceLocation key = ResourceLocation.tryParse(tag.getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID));
        return key != null && net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(key).orElse(null) instanceof DispenserBlock dispenser
                && supportsState(dispenser.defaultBlockState()) ? dispenser : null;
    }

    private static boolean supportsState(BlockState state) {
        return state.getBlock() instanceof DispenserBlock && state.hasProperty(DispenserBlock.FACING)
                && state.hasProperty(DispenserBlock.TRIGGERED);
    }

    public static boolean supports(@Nullable CompoundTag paperTag) {
        return source(paperTag) != null;
    }

    private static boolean mounted(UiGraftRecord rec, @Nullable BlockEntity be) {
        return be instanceof DispenserBlockEntity && !be.isRemoved() && rec != null && !rec.remoteLink
                && rec.hasBlockEntity && supportsState(be.getBlockState())
                && be.getType().isValid(be.getBlockState());
    }

    public static void installed(ServerLevel level, BlockPos pos, UiGraftRecord rec, @Nullable BlockEntity be) {
        if (!mounted(rec, be)) return;
        // A donor cut during an active pulse must not fire on a newly mounted, already powered host.
        rec.machineData.remove(DUE);
        rec.machineData.remove(POWERED);
        sample(level, pos, rec, be);
    }

    /** Capture even an edge that falls again within the same tick. No save lookup in the idle path. */
    public static void neighborChanged(ServerLevel level, BlockPos pos) {
        if (!(BlockUiGraftManager.peekVirtual(level, pos) instanceof DispenserBlockEntity be)
                || be.getLevel() != level || !level.getServer().isSameThread()) return;
        UiGraftRecord rec = BlockUiGraftManager.getServerGraft(level, pos);
        if (mounted(rec, be)) sample(level, pos, rec, be);
    }

    private static void sample(ServerLevel level, BlockPos pos, UiGraftRecord rec, BlockEntity be) {
        if (!level.hasChunksAt(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) return;
        boolean powered = level.hasNeighborSignal(pos) || level.hasNeighborSignal(pos.above());
        CompoundTag data = rec.machineData;
        if (data.contains(POWERED, Tag.TAG_BYTE)) {
            if (powered == data.getBoolean(POWERED)) return;
            // Match the vanilla scheduler: a short pulse is retained, duplicate pending ticks coalesce.
            if (powered && !data.contains(DUE, Tag.TAG_LONG)) data.putLong(DUE, level.getGameTime() + DELAY);
        }
        data.putBoolean(POWERED, powered);
        BlockState state = be.getBlockState().setValue(DispenserBlock.TRIGGERED, powered);
        be.setBlockState(state);
        rec.sourceBlockStateTag = NbtUtils.writeBlockState(state);
        BlockUiGraftManager.machineChanged(level, pos, rec, be);
    }

    public static void tick(ServerLevel level, BlockPos pos, UiGraftRecord rec, @Nullable BlockEntity be) {
        if (!mounted(rec, be)) return;
        CompoundTag data = rec.machineData;
        if (!data.contains(POWERED, Tag.TAG_BYTE)) sample(level, pos, rec, be);
        if (!data.contains(DUE, Tag.TAG_LONG)) return;
        long wait = data.getLong(DUE) - level.getGameTime();
        if (wait > 0 && wait <= DELAY) return;
        if (wait > DELAY) {
            // Clock rolled back across a restored save. Do not create an immediate extra shot.
            data.putLong(DUE, level.getGameTime() + DELAY);
            BlockUiGraftManager.machineChanged(level, pos, rec, be);
            return;
        }
        if (be.getLevel() != level || !level.shouldTickBlocksAt(ChunkPos.asLong(pos))
                || BlockUiGraftManager.peekVirtual(level, pos) != be || level.getBlockState(pos).isAir()
                || !level.isLoaded(pos.relative(be.getBlockState().getValue(DispenserBlock.FACING)))) return;
        data.remove(DUE);
        try {
            dispense(level, pos, (DispenserBlockEntity) be);
        } finally {
            if (BlockUiGraftManager.peekVirtual(level, pos) == be && !be.isRemoved())
                BlockUiGraftManager.machineChanged(level, pos, rec, be);
        }
    }

    public static boolean inCallback(ServerLevel level, BlockPos pos) {
        var be = CALLBACK.get();
        return be != null && be.getLevel() == level && be.getBlockPos().equals(pos);
    }

    private static boolean dispense(ServerLevel level, BlockPos pos, DispenserBlockEntity be) {
        if (CALLBACK.get() != null) return false;
        BlockState state = be.getBlockState();
        CALLBACK.set(be);
        try {
            return VirtualMachineScope.call(level, pos, state, be, () -> {
                if (level.getBlockEntity(pos) != be || level.getBlockState(pos) != state) return false;
                ((MachineDispenserAccess) state.getBlock()).abovethememe$dispenseFrom(level,state,pos);
                return true;
            });
        } catch (RuntimeException | LinkageError incompatible) {
            // A mod behavior may have partly consumed its slot. Never replay the callback on failure.
            AboveTheMemeMod.LOGGER.warn("Virtual dispenser at {} failed to dispense {}", pos, state, incompatible);
            return false;
        } finally {
            CALLBACK.remove();
        }
    }

    /**
     * Activate a single, closed portable inventory at the user's eye block, oriented to the nearest
     * cardinal axis of their view. Caller owns the slot/session checks and the authoritative writeback.
     */
    public static boolean firePortable(ServerPlayer player, CompoundTag paperTag, Consumer<CompoundTag> saveBe) {
        DispenserBlock block = source(paperTag);
        if (block == null || !player.isAlive() || player.isSpectator() || !player.mayBuild()
                || player.containerMenu != player.inventoryMenu || CALLBACK.get() != null) return false;
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle();
        Direction facing = Direction.getNearest(look.x, look.y, look.z);
        BlockPos pos = BlockPos.containing(player.getEyePosition()), front = pos.relative(facing);
        if (!level.isLoaded(pos) || !level.isLoaded(front) || level.isOutsideBuildHeight(front)
                || !level.getWorldBorder().isWithinBounds(front) || level.getBlockEntity(pos) != null
                || !level.mayInteract(player, pos) || !level.mayInteract(player, front)
                || !player.mayUseItemAt(front, facing.getOpposite(), player.getMainHandItem())) return false;
        CompoundTag sourceState = paperTag.getCompound(JsonTraitPaperItem.TAG_UI_STATE_NBT);
        BlockState state = sourceState.isEmpty() ? block.defaultBlockState()
                : NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), sourceState);
        if (!state.is(block)) return false;
        state = state.setValue(DispenserBlock.FACING, facing).setValue(DispenserBlock.TRIGGERED, true);
        CompoundTag stored = paperTag.getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT);
        if (!(VirtualMachineScope.create(level, pos, state, stored) instanceof DispenserBlockEntity be)) return false;
        try {
            if (!stored.contains("LootTable") && be.isEmpty()) {
                ConceptSight.tell(player, Component.literal("容器已空，请先打开机器界面装填物品"), true);
                return false;
            }
            CompoundTag before = be.saveWithFullMetadata(com.abovethememe.port.Port.registries());
            boolean fired = dispense(level, pos, be);
            CompoundTag after = be.saveWithFullMetadata(com.abovethememe.port.Port.registries());
            if (before.equals(after)) {
                // A mod may reuse an item without mutating it. Such callbacks still need the skill cooldown.
                if (fired) player.getPersistentData().putLong(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN,
                        Math.max(level.getGameTime() + 20, player.getPersistentData().getLong(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN)));
                ConceptSight.tell(player, Component.literal("机器库存未变，请检查前方空间或容器"), true);
                return false;
            }
            saveBe.accept(after);
            return fired;
        } finally {
            be.setRemoved();
        }
    }
}
