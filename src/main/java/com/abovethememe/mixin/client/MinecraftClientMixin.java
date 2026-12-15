package com.abovethememe.mixin.client;

import com.abovethememe.client.desktop.WindowTransparencyHelper;
import com.abovethememe.client.shader.DesktopTearPass;
import com.abovethememe.client.shader.OceanSubmergePostPass;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {
    @org.spongepowered.asm.mixin.Shadow private void startUseItem() { throw new AssertionError(); }

    @Inject(method="startUseItem",at=@At("HEAD"),cancellable=true)
    private void above$touchOrTap(CallbackInfo ci) {
        if (com.abovethememe.photo.FingerGesture.defer(this::startUseItem)) ci.cancel();
    }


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
        if (OceanSubmergePostPass.isActive()) {
            OceanSubmergePostPass.render(target, width, height);
            return;
        }
        original.call(target, width, height);
        DesktopTearPass.ensureOpaqueWindowAlpha(width, height);
    }

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void abovethememe$suppressOceanLoadingScreen(Screen guiScreen, CallbackInfo ci) {
        if (abovethememe$isLoadingScreen(guiScreen) && OceanSubmergePostPass.shouldSuppressLoadingScreen()) {
            ci.cancel();
        }
    }

    @Inject(method = "forceSetScreen", at = @At("HEAD"), cancellable = true, require = 0)
    private void abovethememe$suppressOceanForceLoadingScreen(Screen guiScreen, CallbackInfo ci) {
        if (abovethememe$isLoadingScreen(guiScreen) && OceanSubmergePostPass.shouldSuppressLoadingScreen()) {
            ci.cancel();
        }
    }

    private static boolean abovethememe$isLoadingScreen(Screen screen) {
        return screen instanceof ReceivingLevelScreen
                || screen instanceof ProgressScreen
                || screen instanceof GenericDirtMessageScreen;
    }
}
