package com.abovethememe.yulong;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

abstract class StationUse extends Block {
    StationUse(Properties properties) { super(properties); }

    protected abstract InteractionResult operate(BlockState state, Level level, BlockPos pos, Player player,
                                                   InteractionHand hand, BlockHitResult hit);

    @Override public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                           BlockHitResult hit) {
        return operate(state,level,pos,player,InteractionHand.MAIN_HAND,hit);
    }
}
