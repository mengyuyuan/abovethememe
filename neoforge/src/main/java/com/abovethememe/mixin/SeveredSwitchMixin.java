package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.GraftedRedstone;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LeverBlock.class)
public abstract class SeveredSwitchMixin {
    @Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severedLeverUse(BlockState state, Level level, BlockPos pos, Player player,
                                             BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (GraftedRedstone.cut(level, pos)) cir.setReturnValue(InteractionResult.FAIL);
    }

    @Inject(method = "pull", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severedLeverPull(BlockState state, Level level, BlockPos pos, Player source, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (GraftedRedstone.cut(level, pos)) ci.cancel();
    }
}
