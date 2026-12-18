package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.HumanoidArm;

@Mixin(PlayerRenderer.class)
abstract class PlayerDrawMixin {
    @Inject(method="render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at=@At("HEAD"),cancellable=true)
    private void oob$player(AbstractClientPlayer player,float yaw,float tick,PoseStack pose,MultiBufferSource out,int light,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new RenderPlayerEvent.Pre(player,(PlayerRenderer)(Object)this,tick,pose,out,light))) ci.cancel();
    }

    @Inject(method="renderRightHand",at=@At("HEAD"),cancellable=true)
    private void oob$right(PoseStack pose,MultiBufferSource out,int light,AbstractClientPlayer player,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new RenderArmEvent(pose,out,light,player,HumanoidArm.RIGHT))) ci.cancel();
    }

    @Inject(method="renderLeftHand",at=@At("HEAD"),cancellable=true)
    private void oob$left(PoseStack pose,MultiBufferSource out,int light,AbstractClientPlayer player,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new RenderArmEvent(pose,out,light,player,HumanoidArm.LEFT))) ci.cancel();
    }
}
