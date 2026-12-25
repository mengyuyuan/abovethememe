package com.abovethememe.photo;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** A mod block between placement and restoration of its owner. */
final class SnapshotFixture extends ChestBlockEntity {
    boolean unavailable;

    SnapshotFixture(BlockPos at) {
        super(at, Blocks.CHEST.defaultBlockState());
    }

    @Override protected void saveAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        if (unavailable) throw new IllegalStateException("Test owner not ready");
        super.saveAdditional(tag, registries);
    }
}
