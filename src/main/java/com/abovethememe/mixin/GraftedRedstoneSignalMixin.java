package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.GraftedRedstone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class GraftedRedstoneSignalMixin {
    @Inject(method = "getSignal", at = @At("RETURN"), cancellable = true)
    private void abovethememe$weak(BlockGetter level, BlockPos pos, Direction face, CallbackInfoReturnable<Integer> cir) {
        int signal = GraftedRedstone.signal(level, pos, face, false, cir.getReturnValueI());
        if (signal != cir.getReturnValueI()) cir.setReturnValue(signal);
    }

    @Inject(method = "getDirectSignal", at = @At("RETURN"), cancellable = true)
    private void abovethememe$strong(BlockGetter level, BlockPos pos, Direction face, CallbackInfoReturnable<Integer> cir) {
        int signal = GraftedRedstone.signal(level, pos, face, true, cir.getReturnValueI());
        if (signal != cir.getReturnValueI()) cir.setReturnValue(signal);
    }

    @Inject(method = "updateShape", at = @At("HEAD"))
    private void abovethememe$observerInput(Direction side, BlockState neighborState, LevelAccessor world,
                                           BlockPos pos, BlockPos neighbor, CallbackInfoReturnable<BlockState> cir) {
        GraftedRedstone.observed(world, pos, side);
    }

    @Inject(method = "onProjectileHit", at = @At("HEAD"))
    private void abovethememe$targetInput(Level world, BlockState state, BlockHitResult hit, Projectile shot, CallbackInfo ci) {
        GraftedRedstone.hit(world, state, hit, shot);
    }
}
