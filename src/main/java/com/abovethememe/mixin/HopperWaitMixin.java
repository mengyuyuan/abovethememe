package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.MachineWait;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.BooleanSupplier;

@Mixin(HopperBlockEntity.class)
public abstract class HopperWaitMixin implements MachineWait.Hopper {
    @Shadow private int cooldownTime;
    @Override public int above$delay() { return cooldownTime; }
    @Override public void above$delay(int ticks) { cooldownTime=ticks; }

    @Inject(method="pushItemsTick",at=@At("HEAD"),cancellable=true)
    private static void above$elapsed(Level level, BlockPos pos, BlockState state, HopperBlockEntity be, CallbackInfo ci) {
        if (com.abovethememe.core.bitter.MachineCare.paused(be)) {
            ci.cancel();
            return;
        }
        MachineWait.advance(be,level.getGameTime());
    }

    @Inject(method="tryMoveItems",at=@At("HEAD"),cancellable=true)
    private static void above$gate(Level level, BlockPos pos, BlockState state, HopperBlockEntity be,
                                   BooleanSupplier collect, CallbackInfoReturnable<Boolean> cir) {
        if (com.abovethememe.core.bitter.MachineCare.paused(be)
                || state.getValue(HopperBlock.ENABLED) && MachineWait.waiting(be,level.getGameTime()))
            cir.setReturnValue(false);
    }

    // At this point the only local boolean is the result of ejectItems. Skip
    // the subsequent pull only when that push succeeded on a modified hopper.
    @ModifyExpressionValue(method="tryMoveItems",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/block/entity/HopperBlockEntity;inventoryFull()Z"))
    private static boolean above$oneMove(boolean full, @Local(argsOnly=true) HopperBlockEntity be,
                                         @Local(ordinal=0) boolean pushed) {
        return pushed && MachineWait.pushed(be) || full;
    }

    @Inject(method="tryMoveItems",at=@At("RETURN"))
    private static void above$transferred(Level level, BlockPos pos, BlockState state, HopperBlockEntity be,
                                           BooleanSupplier collect, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) MachineWait.moved(be,level.getGameTime());
    }
}
