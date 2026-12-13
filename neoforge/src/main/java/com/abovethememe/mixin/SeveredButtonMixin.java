package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.GraftedRedstone;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ButtonBlock.class)
public abstract class SeveredButtonMixin {
    @Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severedButtonUse(BlockState state, Level level, BlockPos pos, Player player,
                                              BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (GraftedRedstone.cut(level, pos)) cir.setReturnValue(InteractionResult.FAIL);
    }

    @Inject(method = "checkPressed", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severedButtonPress(BlockState state, Level level, BlockPos pos, CallbackInfo ci) {
        if (GraftedRedstone.cut(level, pos)) ci.cancel();
    }
    @Inject(method = "press", at = @At("HEAD"), cancellable = true)
    private void abovethememe$press(BlockState state,Level level,BlockPos pos,Player source,CallbackInfo ci) {
        if (GraftedRedstone.cut(level,pos)) ci.cancel();
    }
}
