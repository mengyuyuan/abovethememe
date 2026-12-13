package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;

import javax.annotation.Nullable;

/** Bridges the two hopper lookup paths without changing a chunk's inventory,
 * block entity map, save data, or the physical host's block state. */
public final class MachineAutomation {
    private MachineAutomation() {}

    private static boolean machine(@Nullable BlockEntity be) {
        // A record player has a dedicated music rule. Its single disc slot
        // does not make its playback ticker part of a transplanted UI.
        if (be == null || be instanceof JukeboxBlockEntity) return false;
        if (be instanceof net.minecraft.world.Container || be instanceof net.minecraft.world.MenuProvider) return true;
        var key = net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType());
        return key != null && !"minecraft".equals(key.getNamespace());
    }

    private static @Nullable BlockEntity physical(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        return level.getChunkAt(pos).getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK);
    }

    /** A virtual machine and a real container can share a coordinate. Only the
     * actual chunk instance loses its ticker and its inventory capability. */
    public static boolean disabled(@Nullable BlockEntity be) {
        if (be == null || !(be.getLevel() instanceof ServerLevel level)
                || !BlockMechanicManager.hasFlag(level,be.getBlockPos(),BlockMechanicManager.BLOCK_UI)
                || !machine(be)) return false;
        if (!level.getServer().isSameThread()) return true;
        return physical(level,be.getBlockPos()) == be;
    }

    public static boolean closed(Level level, BlockPos pos) {
        return level instanceof ServerLevel sl && sl.getServer().isSameThread()
                && BlockMechanicManager.hasFlag(sl,pos,BlockMechanicManager.BLOCK_UI)
                && machine(physical(sl,pos));
    }

    /** Only a plain carrier provides an additional external inventory. Keep
     * native block entities and special sided providers such as composters. */
    public static @Nullable BlockEntity port(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel sl) || !BlockUiGraftManager.hasAnyVirtualBe()
                || !sl.getServer().isSameThread()) return null;
        // Most queries miss. Avoid a second chunk/state lookup on every hopper
        // in the dimension just because one machine is mounted elsewhere.
        var be = BlockUiGraftManager.peekVirtual(sl,pos);
        if (be == null || be.isRemoved() || be.getLevel()!=sl || !be.getBlockPos().equals(pos)
                || !sl.isLoaded(pos)) return null;
        BlockState actual = sl.getBlockState(pos);
        if (actual.isAir() || actual.hasBlockEntity() || actual.getBlock() instanceof WorldlyContainerHolder)
            return null;
        return be;
    }

    /** The recorded output face belongs to the source hopper. Its lock belongs
     * to the current circuit, including a wire already powered on installation. */
    @SuppressWarnings("deprecation")
    public static BlockState prepare(ServerLevel level, BlockPos pos, BlockState source, BlockEntity be) {
        if (!(be instanceof HopperBlockEntity) || !source.hasProperty(HopperBlock.ENABLED)
                || !source.hasProperty(HopperBlock.FACING)) return source;
        var next = source.setValue(HopperBlock.ENABLED,!level.hasNeighborSignal(pos));
        if (be.getBlockState()!=next) be.setBlockState(next);
        if (next != source && BlockUiGraftManager.peekVirtual(level,pos)==be) {
            var rec = BlockUiGraftManager.getServerGraft(level,pos);
            if (rec != null) {
                rec.sourceBlockStateTag = NbtUtils.writeBlockState(next);
                BlockUiGraftManager.machineChanged(level,pos,rec,be);
            }
        }
        return next;
    }

    /** Notify pipes holding old LazyOptionals. The second half of a double
     * chest may also have cached an InvWrapper over the combined 54 slots. */
    public static void changed(ServerLevel level, BlockPos pos) {
        if (!level.getServer().isSameThread() || !level.isLoaded(pos)) return;
        var be = physical(level,pos);
        if (!machine(be)) { level.invalidateCapabilities(pos); return; }
        // Only vanilla containers are wrapped by MachineInventoryMixin. A modded provider
        // may permanently lose a custom LazyOptional if invalidated without its own rebuild hook.
        if (be instanceof net.minecraft.world.Container) refresh(be);
        var state = be.getBlockState();
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            var neighbor = pos.relative(ChestBlock.getConnectedDirection(state));
            var other = physical(level,neighbor);
            if (machine(other) && other.getBlockState().is(state.getBlock())) refresh(other);
        }
        level.updateNeighborsAt(pos,state.getBlock());
    }

    private static void refresh(BlockEntity be) {
        if (be.isRemoved()) return;
        be.invalidateCapabilities();
    }
}
