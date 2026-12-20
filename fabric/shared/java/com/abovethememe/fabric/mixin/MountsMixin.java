package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.entity.Entity;

@Mixin(Entity.class)
abstract class MountsMixin {
    @Inject(method="startRiding(Lnet/minecraft/world/entity/Entity;Z)Z",at=@At("RETURN"))
    private void oob$mount(Entity vehicle,boolean force,CallbackInfoReturnable<Boolean> cir) {
        if(cir.getReturnValueZ()) Platform.EVENT_BUS.post(new EntityMountEvent((Entity)(Object)this));
    }

    @Inject(method="removeVehicle",at=@At("TAIL"))
    private void oob$dismount(CallbackInfo ci) {
        Platform.EVENT_BUS.post(new EntityMountEvent((Entity)(Object)this));
    }
}
