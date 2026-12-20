package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.fabric.Events.TickEvent;
import com.abovethememe.fabric.GameVersion;
import net.minecraft.client.renderer.GameRenderer;

@Mixin(GameRenderer.class)
abstract class ViewMixin {
    @ModifyReturnValue(method="getFov",at=@At("RETURN"))
    private double oob$view(double fov) {
        return Platform.EVENT_BUS.fire(new ViewportEvent.ComputeFov(fov)).getFOV();
    }

    @Inject(method="render",at=@At("HEAD"))
    private void oob$begin(CallbackInfo ci) {
        Platform.EVENT_BUS.post(new TickEvent.RenderTickEvent(TickEvent.Phase.START));
    }

    @Inject(method="render",at=@At("RETURN"))
    private void oob$end(CallbackInfo ci) {
        if(!GameVersion.MODERN) Platform.EVENT_BUS.post(new TickEvent.RenderTickEvent(TickEvent.Phase.END));
    }
}
