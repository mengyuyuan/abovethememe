package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.client.render.GuiMeshes;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.ArrayDeque;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A GUI extraction event is too early to read a framebuffer. Split only a draw range which
 * contains a requested boundary. No read or post effect runs inside an active render pass. */
@Mixin(GuiRenderer.class)
abstract class GuiPassMixin {
    @Shadow @Final private List<?> draws;
    @Shadow private RenderPipeline previousPipeline;
    @Unique private final ArrayDeque<GuiMeshes.Step> above$steps=new ArrayDeque<>();

    @Inject(method="prepare",at=@At("HEAD"))
    private void above$reset(CallbackInfo ci) { above$steps.clear(); }

    @Inject(method="addElementToMesh",at=@At("HEAD"),cancellable=true)
    private void above$marker(GuiElementRenderState state,CallbackInfo ci) {
        if (!(state instanceof GuiMeshes.Marker marker)) return;
        previousPipeline=null;
        above$steps.addLast(new GuiMeshes.Step(draws.size(),marker.task()));
        ci.cancel();
    }

    @WrapMethod(method="executeDrawRange")
    private void above$draw(Supplier<String> label, RenderTarget target, GpuBufferSlice transforms,
                            int first,int last, Operation<Void> next) {
        while (!above$steps.isEmpty() && above$steps.getFirst().index()<=last) {
            var cut=above$steps.removeFirst();
            if (first<cut.index()) next.call(label,target,transforms,first,cut.index());
            cut.task().run();
            first=Math.max(first,cut.index());
        }
        if (first<last) next.call(label,target,transforms,first,last);
    }

    @Inject(method="draw",at=@At("RETURN"))
    private void above$emptyFrame(CallbackInfo ci) {
        while (!above$steps.isEmpty()) above$steps.removeFirst().task().run();
    }
}
