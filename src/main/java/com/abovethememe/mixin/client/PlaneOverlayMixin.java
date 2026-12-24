package com.abovethememe.mixin.client;

import com.abovethememe.client.dayun.Flat2dView;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The proxy's eyes can be inside stone while the detached camera sees its face. */
@Mixin(ScreenEffectRenderer.class)
public abstract class PlaneOverlayMixin {
    @Inject(method="renderTex",at=@At("HEAD"),cancellable=true)
    private static void above$hideSolidOverlay(CallbackInfo ci) {
        if (Flat2dView.rendering()) ci.cancel();
    }
}
