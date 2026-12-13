package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * An interactive block and a mounted machine may share a position. Only code running a machine
 * callback can see that machine in place of its host. Reads at neighbours remain real world reads.
 */
public final class VirtualMachineScope {
    private VirtualMachineScope() {}
    record Frame(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity machine) {}

    public static boolean override(ServerLevel level, BlockPos pos) {
        var frame = BlockUiGraftManager.TICKING_PORTABLE_BE.get();
        return frame != null && frame.level == level && frame.pos.equals(pos);
    }

    @Nullable public static BlockState state(ServerLevel level, BlockPos pos) {
        var frame = BlockUiGraftManager.TICKING_PORTABLE_BE.get();
        if (frame == null || frame.level != level || !frame.pos.equals(pos)) return null;
        return frame.machine == null ? frame.state : frame.machine.getBlockState();
    }

    public static boolean setState(ServerLevel level, BlockPos pos, BlockState state) {
        var frame = BlockUiGraftManager.TICKING_PORTABLE_BE.get();
        if (frame == null || frame.level != level || !frame.pos.equals(pos) || frame.machine == null
                || frame.state.getBlock() != state.getBlock() || frame.machine.getBlockState() == state) return false;
        frame.machine.setBlockState(state);
        return true;
    }

    public static <T> T call(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity machine,
                             Supplier<T> callback) {
        if (!level.getServer().isSameThread()) throw new IllegalStateException("Machine callback off server thread");
        var local = BlockUiGraftManager.TICKING_PORTABLE_BE;
        var before = local.get();
        local.set(new Frame(level,pos.immutable(),state,machine));
        try {
            return callback.get();
        } finally {
            if (before == null) local.remove();
            else local.set(before);
            if (machine != null && machine.getBlockState() != state
                    && BlockUiGraftManager.peekVirtual(level,pos) == machine) {
                var rec = BlockUiGraftManager.getServerGraft(level,pos);
                if (rec != null) {
                    rec.sourceBlockStateTag = NbtUtils.writeBlockState(machine.getBlockState());
                    BlockUiGraftManager.machineChanged(level,pos,rec,machine);
                    if (!rec.machineData.getBoolean(BlockUiGraftManager.MUTED)
                            && (BlockAmbience.supports(state) || BlockAmbience.supports(machine.getBlockState()))) {
                        BlockUiGraftManager.syncGraftToDimension(level,pos,rec,machine);
                    }
                }
            }
        }
    }

    /** Block items have no BE id until placed. Let their registered block construct the matching
     * type and refuse a mismatched saved payload instead of attaching it to a different machine. */
    @Nullable public static BlockEntity create(ServerLevel level, BlockPos pos, BlockState state, @Nullable CompoundTag raw) {
        if (!(state.getBlock() instanceof EntityBlock block)) return null;
        try {
            var machine = block.newBlockEntity(pos.immutable(),state);
            if (machine == null || !machine.getType().isValid(state)) return null;
            var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(machine.getType());
            if (id == null) return null;
            if (raw != null && !raw.isEmpty()) {
                String declared = raw.getString("id");
                if (!declared.isEmpty() && !id.toString().equals(declared)) return null;
                var copy = raw.copy();
                copy.putString("id",id.toString());
                copy.putInt("x",pos.getX());
                copy.putInt("y",pos.getY());
                copy.putInt("z",pos.getZ());
                Port.load(machine, copy);
                PortableMachineTicker.restore(machine,copy);
            }
            machine.setLevel(level);
            return machine;
        } catch (RuntimeException | LinkageError ex) {
            AboveTheMemeMod.LOGGER.warn("Unable to load mounted machine {} at {}: {}",state,pos,ex.toString());
            return null;
        }
    }
}
