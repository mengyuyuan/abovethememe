package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.SeatTransfer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class SeatTransferMixin {
    // Both loaders allow stopRiding to be vetoed independently. Do not let
    // startRiding append the same passenger to a second vehicle in this case.
    @Inject(method="startRiding(Lnet/minecraft/world/entity/Entity;Z)Z",cancellable=true,
            at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/Entity;stopRiding()V",shift=At.Shift.AFTER))
    private void above$checkDeparture(Entity next,boolean force,CallbackInfoReturnable<Boolean> cir) {
        Entity rider=(Entity)(Object)this;
        if (rider.isPassenger() && SeatTransfer.switching(rider)) cir.setReturnValue(false);
    }
}
