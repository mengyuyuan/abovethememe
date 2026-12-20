package com.abovethememe.core.authorbrush;

import com.abovethememe.world.AuthorManuscriptWorldData;
import com.abovethememe.world.AuthorManuscriptWorldData.BlockAnnotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/** A permanent annotation belongs to the location. Only the block state and stock are copied. */
final class AuthorRestock {
    private AuthorRestock() {}

    static ListTag snapshot(ServerLevel level, BlockPos pos) {
        ListTag stock = new ListTag();
        capture(stock, level.getBlockEntity(pos), false);
        var other = partner(level, pos, level.getBlockState(pos));
        if (other != null) capture(stock, other, true);
        return stock;
    }

    private static BlockEntity partner(ServerLevel level, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
        var other = pos.relative(ChestBlock.getConnectedDirection(state));
        if (!level.isLoaded(other)) return null;
        var neighbor = level.getBlockState(other);
        if (!neighbor.is(state.getBlock()) || neighbor.getValue(ChestBlock.TYPE) != state.getValue(ChestBlock.TYPE).getOpposite()
                || !other.relative(ChestBlock.getConnectedDirection(neighbor)).equals(pos)) return null;
        return level.getBlockEntity(other);
    }

    private static void capture(ListTag stock, BlockEntity be, boolean other) {
        if (be == null) return;
        Container inv = be instanceof Container c ? c : null;
        var handler = inv == null ? QuillPort.slots(be, null) : null;
        int count = inv != null ? inv.getContainerSize() : handler == null ? 0 : handler.getSlots();
        for (int i = 0; i < count; i++) {
            var item = inv != null ? inv.getItem(i) : handler.getStackInSlot(i);
            if (item.isEmpty()) continue;
            CompoundTag entry = QuillPort.saveStock(item);
            entry.putInt("Slot", i);
            entry.putInt("StockCount", item.getCount());
            if (other) entry.putLong("Partner", be.getBlockPos().asLong());
            stock.add(entry);
        }
    }

    // Older worlds remember the items but not the block. Upgrade before the first break.
    static void remember(ServerLevel level, AuthorManuscriptWorldData data, BlockAnnotation ann) {
        BlockState state = level.getBlockState(ann.pos());
        if (state.isAir()) return;
        ListTag stock = ann.containerTemplate();
        if (stock == null || stock.isEmpty()) stock = snapshot(level, ann.pos());
        data.putBlockAnnotation(new BlockAnnotation(ann.dim(), ann.pos(), ann.mode(), ann.scriptOrLabel(),
                ann.ownerUuid(), stock, NbtUtils.writeBlockState(state)));
    }

    static void tick(ServerLevel level, AuthorManuscriptWorldData data, BlockAnnotation ann) {
        var pos = ann.pos();
        var saved = ann.refillState();
        if (saved == null) {
            remember(level, data, ann);
            return;
        }
        var state = level.getBlockState(pos);
        if (state.isAir() || state.getBlock() instanceof LiquidBlock) {
            var original = NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), saved);
            if (original.isAir() || original == state || !original.canSurvive(level, pos)) return;
            if (!state.isAir() && !state.getFluidState().is(original.getFluidState().getType())) return;
            if (!level.setBlock(pos, original, 3)) return;
            state = level.getBlockState(pos);
            level.sendParticles(ParticleTypes.SQUID_INK, pos.getX()+0.5, pos.getY()+0.65, pos.getZ()+0.5,
                    5, 0.22, 0.22, 0.22, 0.01);
        }
        // Leave a replacement block and its inventory alone.
        if (!state.hasBlockEntity() || !saved.getString("Name").equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString())) return;
        var be = level.getBlockEntity(pos);
        if (be == null) return;
        var stock = ann.containerTemplate();
        if (stock == null || stock.isEmpty()) {
            // An empty chest learns its first load without making the author write again.
            var first = snapshot(level, pos);
            if (!first.isEmpty()) data.putBlockAnnotation(new BlockAnnotation(ann.dim(), pos, ann.mode(),
                    ann.scriptOrLabel(), ann.ownerUuid(), first, saved));
            return;
        }
        replenish(level, be, stock, false);
        var other = partner(level, pos, state);
        if (other != null) replenish(level, other, stock, true);
    }

    private static void replenish(ServerLevel level, BlockEntity be, ListTag stock, boolean other) {
        Container inv = be instanceof Container c ? c : null;
        var handler = inv == null ? QuillPort.slots(be, null) : null;
        int count = inv != null ? inv.getContainerSize() : handler == null ? 0 : handler.getSlots();
        boolean changed = false;
        for (int i = 0; i < stock.size(); i++) {
            var entry = stock.getCompound(i);
            if (entry.contains("Partner") != other || other && entry.getLong("Partner") != be.getBlockPos().asLong()) continue;
            int slot = entry.getInt("Slot");
            if (slot < 0 || slot >= count) continue;
            var current = inv != null ? inv.getItem(slot) : handler.getStackInSlot(slot);
            if (entry.contains("StockCount") && current.getCount() >= entry.getInt("StockCount")) continue;
            var saved = QuillPort.loadStock(entry);
            if (saved.isEmpty() || current.getCount() >= saved.getCount()) continue;
            if (!current.isEmpty() && !QuillPort.identical(current, saved.copyWithCount(current.getCount()))) continue;
            if (inv != null) {
                inv.setItem(slot, saved);
                changed = true;
            } else {
                changed |= QuillPort.restock(handler, slot, saved, current.getCount());
            }
        }
        if (changed) {
            be.setChanged();
            level.updateNeighbourForOutputSignal(be.getBlockPos(), be.getBlockState().getBlock());
        }
    }
}
