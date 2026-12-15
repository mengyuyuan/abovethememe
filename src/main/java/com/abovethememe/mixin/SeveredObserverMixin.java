package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.GraftedRedstone;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ObserverBlock.class)
public abstract class SeveredObserverMixin {
    @Inject(method = "startSignal", at = @At("HEAD"), cancellable = true)
    private void abovethememe$disableObservation(LevelAccessor level, BlockPos pos, CallbackInfo ci) {
        if (GraftedRedstone.cut(level, pos) || level instanceof ServerLevel server
                && com.abovethememe.core.conceptknife.CircuitParts.observerCut(server,pos)) ci.cancel();
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void abovethememe$dropPendingPulse(BlockState state, ServerLevel level, BlockPos pos,
                                            RandomSource random, CallbackInfo ci) {
        if (GraftedRedstone.cut(level, pos)) ci.cancel();
    }
}
