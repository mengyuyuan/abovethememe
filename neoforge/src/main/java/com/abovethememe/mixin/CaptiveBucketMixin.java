package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.FluidBody;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.wrappers.FluidBucketWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Do not let a standard Forge tank drain the container that carries a living entity. */
@Mixin(value=FluidBucketWrapper.class,remap=false)
public abstract class CaptiveBucketMixin {
    @Shadow protected ItemStack container;

    @Inject(method="getFluid",at=@At("HEAD"),cancellable=true)
    private void abovethememe$protectPassenger(CallbackInfoReturnable<FluidStack> cir) {
        if (FluidBody.occupied(container)) cir.setReturnValue(FluidStack.EMPTY);
    }

    @Inject(method="fill",at=@At("HEAD"),cancellable=true)
    private void abovethememe$blockRefill(FluidStack resource,
            net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction action,
            CallbackInfoReturnable<Integer> cir) {
        if (FluidBody.occupied(container)) cir.setReturnValue(0);
    }
}
