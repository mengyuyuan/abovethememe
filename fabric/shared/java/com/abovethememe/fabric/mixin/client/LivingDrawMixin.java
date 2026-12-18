package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;

@Mixin(LivingEntityRenderer.class)
abstract class LivingDrawMixin {
    @Inject(method="render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at=@At("HEAD"),cancellable=true)
    private void oob$before(LivingEntity actor,float yaw,float time,PoseStack pose,MultiBufferSource out,int light,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new RenderLivingEvent.Pre(actor,(LivingEntityRenderer<?,?>)(Object)this,time,pose,out,light))) ci.cancel();
    }

    @Inject(method="render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at=@At("RETURN"))
    private void oob$after(LivingEntity actor,float yaw,float time,PoseStack pose,MultiBufferSource out,int light,CallbackInfo ci) {
        Platform.EVENT_BUS.post(new RenderLivingEvent.Post(actor,(LivingEntityRenderer<?,?>)(Object)this,time,pose,out,light));
    }
}
