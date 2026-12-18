package com.abovethememe.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** A rollback has to restore the inventory and attached data underneath the block, too. */
public record BlockSnapshot(Level getLevel, BlockPos getPos, BlockState getReplacedBlock, Runnable restoreData) {
    public static BlockSnapshot create(ResourceKey<Level> dimension,Level level,BlockPos pos) {
        var be=level.getBlockEntity(pos);
        return new BlockSnapshot(level,pos.immutable(),level.getBlockState(pos),
                be==null ? null : StackAccess.snapshot(be));
    }
    public BlockState getCurrentBlock() { return getLevel.getBlockState(getPos); }
    public boolean restore(boolean force,boolean notify) {
        if (!force && getCurrentBlock()!=getReplacedBlock) return false;
        getLevel.setBlock(getPos,getReplacedBlock,notify?3:18);
        if (restoreData!=null) restoreData.run();
        return getCurrentBlock()==getReplacedBlock;
    }
}
