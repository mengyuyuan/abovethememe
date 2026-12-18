package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.client.multiplayer.ClientPacketListener;

@Mixin(ClientPacketListener.class)
abstract class RejoinMixin {
    @Inject(method="handleRespawn",at=@At("TAIL"))
    private void oob$clone(CallbackInfo ci) {
        Platform.EVENT_BUS.post(new ClientPlayerNetworkEvent.Clone());
    }
}
