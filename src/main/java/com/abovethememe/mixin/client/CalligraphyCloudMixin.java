package com.abovethememe.mixin.client;

import com.abovethememe.client.vfx.CalligraphyElementalVfxRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clouds normally draw after the sky pass. Do not put a second ceiling in front of the spell. */
@Mixin(LevelRenderer.class)
public abstract class CalligraphyCloudMixin {
    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true, require = 0)
    private void abovethememe$replaceCloudLayer(CallbackInfo ci) {
        if (CalligraphyElementalVfxRenderer.hasCustomCeiling()) ci.cancel();
    }
}
