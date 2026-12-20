package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.core.conceptknife.FluidBody;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.minecraft.world.item.ItemStack;

/** An occupied bucket may be released through gameplay, never drained by an external tank. */
@Mixin(targets="net.fabricmc.fabric.impl.lookup.item.ItemApiLookupImpl",remap=false)
abstract class OccupiedFluidMixin {
    @Inject(method="find",at=@At("HEAD"),cancellable=true)
    private void oob$passenger(ItemStack stack, Object context, CallbackInfoReturnable<Object> cir) {
        if ((Object)this==FluidStorage.ITEM && FluidBody.occupied(stack)) cir.setReturnValue(null);
    }
}
