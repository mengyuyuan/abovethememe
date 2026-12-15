package com.abovethememe.mixin.client;

import com.abovethememe.photo.FingerLayer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
abstract class PhotoHandMixin {
    @Inject(method="renderRightHand",at=@At("TAIL"))
    private void above$attachedFinger(PoseStack pose,MultiBufferSource buffers,int light,AbstractClientPlayer player,CallbackInfo ci) {
        FingerLayer.hand(pose,buffers,light,player,((PlayerRenderer)(Object)this).getModel().rightArm,0);
    }
}
