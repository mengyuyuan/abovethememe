package com.abovethememe.fabric.mixin.client;

import com.abovethememe.photo.PhotoSky;
import com.abovethememe.photo.Viewer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.renderer.WeatherEffectRenderer.class)
abstract class StudioWeatherMixin {
    @Inject(method="extractRenderState",at=@At("HEAD"),cancellable=true)
    private void above$recordedRain(CallbackInfo ci) {
        if (PhotoSky.active() || Viewer.backdrop()) ci.cancel();
    }
}
