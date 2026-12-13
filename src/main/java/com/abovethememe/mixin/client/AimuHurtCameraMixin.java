package com.abovethememe.mixin.client;

import com.abovethememe.client.aimu.AimuClient;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replace the first-person damage tilt only. Leave death, vanilla hearts and actual damage alone. */
@Mixin(GameRenderer.class)
public abstract class AimuHurtCameraMixin {
    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void abovethememe$calmImpact(PoseStack pose, float partial, CallbackInfo ci) {
        if (AimuClient.invertedView()) ci.cancel();
    }
}
