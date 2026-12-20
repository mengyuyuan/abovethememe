package com.abovethememe.mixin.client;

import com.abovethememe.core.authorbrush.WrittenMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
abstract class WrittenScaleMixin {
    @Inject(method="scale(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;F)V",
            at=@At("TAIL"))
    private void oob$scale(AbstractClientPlayer player, PoseStack pose, float partial, CallbackInfo ci) {
        float scale = WrittenMotion.scale(player);
        if (scale != 1) pose.scale(scale, scale, scale);
    }
}
