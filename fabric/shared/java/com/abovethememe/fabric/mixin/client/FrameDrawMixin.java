package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.world.entity.decoration.ItemFrame;

@Mixin(ItemFrameRenderer.class)
abstract class FrameDrawMixin {
    // The inner pose for the wooden frame is popped, the stack still contains
    // the pose for the actual item. A film draws relative to the full frame.
    @Inject(method="render(Lnet/minecraft/world/entity/decoration/ItemFrame;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V",ordinal=1),cancellable=true)
    private void oob$frame(ItemFrame frame,float yaw,float tick,PoseStack pose,MultiBufferSource out,int light,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new RenderItemInFrameEvent(pose,out,light,frame))) {
            pose.popPose();
            ci.cancel();
        }
    }
}
