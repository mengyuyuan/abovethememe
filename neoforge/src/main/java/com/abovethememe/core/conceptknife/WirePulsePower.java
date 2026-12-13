package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** A moving input into vanilla dust. Each dimension owns its own transient pulse map. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class WirePulsePower extends SavedData {
    private static final String FILE = AboveTheMemeMod.MOD_ID + "_wire_refresh";
    private final Map<UUID, BlockPos> positions = new HashMap<>();
    private final Map<BlockPos, Set<UUID>> pulses = new HashMap<>();
    private final Set<BlockPos> refresh = new HashSet<>();

    private WirePulsePower() {}

    public static boolean canPower(ServerLevel level, BlockPos pos) {
        return WirePath.intact(level, pos);
    }

    private static WirePulsePower data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(WirePulsePower::new, (tag, provider) -> WirePulsePower.load(tag)), FILE);
    }

    /** Called by the wire's target strength calculation only. Direction and decay stay vanilla. */
    public static boolean supplies(ServerLevel level, BlockPos pos) {
        return data(level).pulses.containsKey(pos) && canPower(level, pos);
    }

    /** Passing null releases this rider's contribution, even on a wire shared by several riders. */
    public static void set(ServerLevel level, UUID pulseId, @Nullable BlockPos pos) {
        WirePulsePower grid = data(level);
        BlockPos old = grid.positions.get(pulseId);
        BlockPos next = pos != null && canPower(level, pos) ? pos.immutable() : null;
        if (Objects.equals(old, next)) return;

        boolean lost = false;
        boolean gained = false;
        if (old != null) {
            grid.positions.remove(pulseId);
            Set<UUID> owners = grid.pulses.get(old);
            owners.remove(pulseId);
            if (owners.isEmpty()) {
                grid.pulses.remove(old);
                lost = true;
            }
        }
        if (next != null) {
            grid.positions.put(pulseId, next);
            Set<UUID> owners = grid.pulses.computeIfAbsent(next, p -> new HashSet<>());
            gained = owners.isEmpty();
            owners.add(pulseId);
        }
        if (lost || gained) grid.setDirty();
        // Publish the complete move before callbacks. Power the new end first so a move
        // within one circuit never sends a spurious off edge through the whole line.
        if (gained) grid.recalculate(level, next);
        if (lost) grid.recalculate(level, old);
    }

    private void recalculate(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            if (refresh.add(pos)) setDirty();
            return;
        }
        if (refresh.remove(pos)) setDirty();
        if (level.getBlockState(pos).is(Blocks.REDSTONE_WIRE))
            level.neighborChanged(pos, Blocks.REDSTONE_WIRE, pos.below());
    }

    /** Called by onRemove before vanilla updates the disconnected neighbors. */
    public static void removed(ServerLevel level, BlockPos pos) {
        WirePulsePower grid = data(level);
        Set<UUID> owners = grid.pulses.remove(pos);
        if (owners == null) return;
        for (UUID owner : owners) grid.positions.remove(owner);
        grid.setDirty();
    }

    @SubscribeEvent
    public static void chunkUnloaded(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        WirePulsePower grid = data(level);
        if (grid.pulses.isEmpty()) return;
        long chunk = event.getChunk().getPos().toLong();
        for (BlockPos pos : List.copyOf(grid.pulses.keySet())) {
            if (ChunkPos.asLong(pos) != chunk) continue;
            grid.refresh.add(pos);
            removed(level, pos);
        }
    }

    @SubscribeEvent
    public static void repairLoadedWires(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        WirePulsePower grid = data(level);
        if (grid.refresh.isEmpty()) return;
        for (BlockPos pos : List.copyOf(grid.refresh)) {
            if (level.isLoaded(pos)) grid.recalculate(level, pos);
        }
    }

    // Dust stores POWER in the chunk. A save mid-ride records only where to request
    // a fresh vanilla calculation after loading. Never restore an absent rider as a source.
    @Override
    public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        Set<BlockPos> wires = new HashSet<>(refresh);
        wires.addAll(pulses.keySet());
        tag.putLongArray("Refresh", wires.stream().mapToLong(BlockPos::asLong).toArray());
        return tag;
    }

    private static WirePulsePower load(CompoundTag tag) {
        WirePulsePower grid = new WirePulsePower();
        for (long packed : tag.getLongArray("Refresh")) grid.refresh.add(BlockPos.of(packed));
        return grid;
    }
}
