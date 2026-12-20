package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import com.mojang.blaze3d.systems.RenderSystem;

@Mixin(FogRenderer.class)
abstract class MistMixin {
    @Shadow private static float fogRed;
    @Shadow private static float fogGreen;
    @Shadow private static float fogBlue;

    @Inject(method="setupColor",at=@At("RETURN"))
    private static void oob$color(CallbackInfo ci) {
        var color=Platform.EVENT_BUS.fire(new ViewportEvent.ComputeFogColor(fogRed,fogGreen,fogBlue));
        fogRed=color.getRed();
        fogGreen=color.getGreen();
        fogBlue=color.getBlue();
        RenderSystem.clearColor(fogRed,fogGreen,fogBlue,0);
    }

    @Inject(method="setupFog",at=@At("TAIL"))
    private static void oob$range(Camera camera,FogRenderer.FogMode mode,float distance,boolean foggy,float tick,CallbackInfo ci) {
        var event=Platform.EVENT_BUS.fire(new ViewportEvent.RenderFog(camera,RenderSystem.getShaderFogStart(),RenderSystem.getShaderFogEnd()));
        if(event.isCanceled()) {
            RenderSystem.setShaderFogStart(event.near);
            RenderSystem.setShaderFogEnd(event.far);
        }
    }
}
