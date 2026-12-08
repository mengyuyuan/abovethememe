package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockMechanicManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.LavaFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LavaFluid.class)
public abstract class LavaFluidMixin {

    @Inject(method = "spreadTo(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/material/FluidState;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void abovethememe$protectFrozenLavaTarget(LevelAccessor level, BlockPos pos, BlockState blockState, Direction direction, FluidState fluidState, CallbackInfo ci) {
        if (level instanceof Level lv && BlockMechanicManager.hasFlag(lv, pos, BlockMechanicManager.BLOCK_FLOW)) {
            ci.cancel();
        }
    }

    @Inject(method = "randomTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/util/RandomSource;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void abovethememe$stopLavaFireIgnition(Level level, BlockPos pos, FluidState state, RandomSource random, CallbackInfo ci) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_BURN | BlockMechanicManager.BLOCK_FLOW)) {
            ci.cancel();
        }
    }
}
