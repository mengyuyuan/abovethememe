package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RedStoneWireBlock.class)
public abstract class RedStoneWireBlockMixin {

    @WrapOperation(
            method = "getConnectingSide(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)Lnet/minecraft/world/level/block/state/properties/RedstoneSide;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/state/BlockState;canRedstoneConnectTo(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z",
                    remap = false
            ),
            require = 0
    )
    private boolean abovethememe$overrideRedstoneConnection(BlockState state, BlockGetter level, BlockPos pos, Direction direction,
                                                            Operation<Boolean> original) {
        if (BlockMechanicManager.hasGraftFlag(level, pos, BlockMechanicManager.GRAFT_REDSTONE)
                || BlockMechanicManager.isDynamicRedstonePos(level, pos)) {
            return true;
        }
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_SPECIAL) && state.isSignalSource()) {
            return false;
        }
        return original.call(state, level, pos, direction);
    }
}
