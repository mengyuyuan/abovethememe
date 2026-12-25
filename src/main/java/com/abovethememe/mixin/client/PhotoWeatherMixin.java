package com.abovethememe.mixin.client;

import com.abovethememe.photo.PhotoSky;
import com.abovethememe.photo.Viewer;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Sodium replaces renderClouds at priority 1000 but still reads the renderer clock.
@Mixin(value = LevelRenderer.class, priority = 1100)
abstract class PhotoWeatherMixin {
    @Shadow private int ticks;

    @Inject(method="renderSnowAndRain",at=@At("HEAD"),cancellable=true)
    private void above$weather(CallbackInfo ci) {
        if (PhotoSky.active() || Viewer.backdrop()) ci.cancel();
    }
    @Inject(method="tickRain",at=@At("HEAD"),cancellable=true)
    private void above$rainSound(CallbackInfo ci) {
        if (PhotoSky.active()) ci.cancel();
    }

    @Redirect(method="renderClouds",at=@At(value="FIELD",target="Lnet/minecraft/client/renderer/LevelRenderer;ticks:I"),require=0)
    private int above$cloudTime(LevelRenderer renderer) {
        return PhotoSky.active()?(int)PhotoSky.clouds():ticks;
    }
    @ModifyVariable(method="renderClouds",at=@At("HEAD"),argsOnly=true,ordinal=0,require=0)
    private float above$cloudPartial(float partial) {
        return PhotoSky.active()?(float)(PhotoSky.clouds()%1):partial;
    }
}
