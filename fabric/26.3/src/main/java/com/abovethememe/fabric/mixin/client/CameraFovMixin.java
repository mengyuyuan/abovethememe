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

@Mixin(net.minecraft.client.Camera.class)
abstract class CameraFovMixin {
    @ModifyReturnValue(method="calculateFov",at=@At("RETURN"))
    private float oob$view(float fov) {
        return (float)Platform.EVENT_BUS.fire(new ViewportEvent.ComputeFov(fov)).getFOV();
    }
}
