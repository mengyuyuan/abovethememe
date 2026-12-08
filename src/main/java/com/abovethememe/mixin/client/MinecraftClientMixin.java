package com.abovethememe.mixin.client;

import com.abovethememe.client.desktop.WindowTransparencyHelper;
import com.abovethememe.client.shader.DesktopTearPass;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {

    @WrapOperation(
            method = "runTick",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;blitToScreen(II)V"),
            require = 0
    )
    private void abovethememe$interceptScreenBlit(RenderTarget target, int width, int height, Operation<Void> original) {
        if (DesktopTearPass.isActive()) {
            DesktopTearPass.render(target, width, height);
            return;
        }
        if (DesktopTearPass.consumeDesktopRiftVisible() && WindowTransparencyHelper.isTransparentFramebufferSupported()) {
            DesktopTearPass.blitPreservingRiftAlpha(target, width, height);
            return;
        }
        original.call(target, width, height);
        DesktopTearPass.ensureOpaqueWindowAlpha(width, height);
    }
}
