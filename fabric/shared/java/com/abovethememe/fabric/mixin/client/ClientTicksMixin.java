package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ClientTicksMixin {
    @Inject(method="tickNonPassenger",at=@At("HEAD"),cancellable=true)
    private void oob$pre(Entity e,CallbackInfo ci) { if (ActorTicks.before(e)) ci.cancel(); }
    @Inject(method="tickNonPassenger",at=@At("TAIL"))
    private void oob$post(Entity e,CallbackInfo ci) { ActorTicks.after(e); }
    @Inject(method="tickPassenger",at=@At("HEAD"),cancellable=true)
    private void oob$ride(Entity mount,Entity e,CallbackInfo ci) {
        if (e.getVehicle()==mount && ActorTicks.before(e)) ci.cancel();
    }
    @Inject(method="tickPassenger",at=@At("TAIL"))
    private void oob$afterRide(Entity mount,Entity e,CallbackInfo ci) { ActorTicks.after(e); }
}
