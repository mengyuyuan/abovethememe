package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.GraftedRedstone;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DaylightDetectorBlock.class)
public abstract class SeveredDaylightMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void abovethememe$disableInversion(BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (GraftedRedstone.cut(level, pos)) cir.setReturnValue(InteractionResult.FAIL);
    }

    @Inject(method = "updateSignalStrength", at = @At("HEAD"), cancellable = true)
    private static void abovethememe$disableMeasurement(BlockState state, Level level, BlockPos pos, CallbackInfo ci) {
        if (GraftedRedstone.cut(level, pos)) ci.cancel();
    }
}
