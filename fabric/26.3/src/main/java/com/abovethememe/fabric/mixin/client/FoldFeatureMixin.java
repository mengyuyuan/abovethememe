package com.abovethememe.fabric.mixin.client;

import com.abovethememe.client.slice.ClippingMultiBufferSource;
import com.abovethememe.fabric.client.render.Actors;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 26.3 uploads the player model after the dispatcher returns. Use the matching submitted frame. */
@Mixin(ModelFeatureRenderer.class)
public abstract class FoldFeatureMixin {
    @WrapOperation(method="prepareModel",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void above$surface(Model<?> model,PoseStack pose,VertexConsumer out,int light,int overlay,int tint,
                               Operation<Void> original,@Local(argsOnly=true) ModelFeatureRenderer.Submit<?> submit) {
        if (submit.state() instanceof EntityRenderState state) {
            var fold=state.getData(Actors.FOLD);
            if (fold!=null) out=ClippingMultiBufferSource.fold(out,submit.renderType(),fold);
        }
        original.call(model,pose,out,light,overlay,tint);
    }
}
