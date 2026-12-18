package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.client.player.LocalPlayer;

@Mixin(LocalPlayer.class)
abstract class MoveKeysMixin {
    @Inject(method="aiStep",at=@At(value="INVOKE",target="Lnet/minecraft/client/player/Input;tick(ZF)V",shift=At.Shift.AFTER))
    private void oob$move(CallbackInfo ci) {
        var player=(LocalPlayer)(Object)this;
        Platform.EVENT_BUS.post(new MovementInputUpdateEvent(player,player.input));
    }
}
