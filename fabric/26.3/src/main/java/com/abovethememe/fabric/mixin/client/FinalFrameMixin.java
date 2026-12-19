package com.abovethememe.fabric.mixin.client;

import com.abovethememe.client.bitter.MelancholyVision;
import com.abovethememe.client.desktop.WindowTransparencyHelper;
import com.abovethememe.client.shader.DesktopTearPass;
import com.abovethememe.client.shader.OceanSubmergePostPass;
import com.abovethememe.fabric.client.render.Frames;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class FinalFrameMixin {
    @Shadow @Final private GuiRenderer guiRenderer;
    @Unique private TextureTarget above$source;
    @Unique private void above$release() {
        if (above$source!=null) above$source.destroyBuffers();
        above$source=null;
    }

    @Inject(method="close",at=@At("HEAD"))
    private void above$close(CallbackInfo ci) { above$release(); }

    @Inject(method="extract",at=@At("TAIL"))
    private void above$bitter(CallbackInfo ci) {
        var grade=MelancholyVision.effect();
        if (grade!=null) ((GameRenderer)(Object)this).gameRenderState().requestedPostEffects.add(grade);
    }

    // Run after vanilla HUD rendering, before presenting the window surface on either backend.
    @Inject(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/render/GuiRenderer;endFrame()V"))
    private void above$present(CallbackInfo ci) {
        var main=((GameRenderer)(Object)this).mainRenderTarget();
        int w=main.width,h=main.height;
        boolean tear=DesktopTearPass.isActive();
        boolean rift=DesktopTearPass.consumeDesktopRiftVisible() && WindowTransparencyHelper.isTransparentFramebufferSupported();
        if (!tear && !rift && !OceanSubmergePostPass.isActive()) {
            above$release();
            DesktopTearPass.ensureOpaqueWindowAlpha(w,h);
            return;
        }
        if (above$source==null || above$source.width!=w || above$source.height!=h) {
            above$release();
            above$source=Frames.target("OOB transition",w,h,false);
        }
        above$source.copyColorFrom(main);
        var projection=new org.joml.Matrix4f().setOrtho(0,w,h,0,1000,-1000,Frames.zeroToOne());
        Frames.project(main,projection,()->{
            if (tear) DesktopTearPass.render(above$source,w,h);
            else if (rift) DesktopTearPass.blitPreservingRiftAlpha(above$source,w,h);
            else OceanSubmergePostPass.render(above$source,w,h);
        });
        if (tear) guiRenderer.render();
    }
}
