package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.MachineAutomation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.BooleanSupplier;

@Mixin(HopperBlockEntity.class)
public abstract class MachineHopperMixin {
    @Inject(method = "getContainerAt(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;DDD)Lnet/minecraft/world/Container;",
            at = @At("HEAD"), cancellable = true)
    private static void abovethememe$container(Level level, BlockPos pos, BlockState state, double x, double y, double z,
                                              CallbackInfoReturnable<Container> cir) {

        if (MachineAutomation.closed(level,pos)) cir.setReturnValue(null);
        else if (MachineAutomation.port(level,pos) instanceof Container container) cir.setReturnValue(container);
    }

    // Entity collisions can also invoke tryMoveItems between block entity ticks.
    @Inject(method = "tryMoveItems", at = @At("HEAD"), cancellable = true)
    private static void abovethememe$stopPickup(Level level, BlockPos pos, BlockState state, HopperBlockEntity be,
                                               BooleanSupplier collect, CallbackInfoReturnable<Boolean> cir) {
        if (MachineAutomation.disabled(be)) cir.setReturnValue(false);
    }
}
