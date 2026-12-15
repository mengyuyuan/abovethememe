package com.abovethememe.mixin.client;

import com.abovethememe.client.render.ActorSurface;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerRenderer.class)
public abstract class HandSurfaceMixin {
    @ModifyExpressionValue(method="renderHand",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/player/AbstractClientPlayer;getSkinTextureLocation()Lnet/minecraft/resources/ResourceLocation;"))
    private ResourceLocation above$armSurface(ResourceLocation original,PoseStack pose,
                                             MultiBufferSource buffers,int light,AbstractClientPlayer player) {
        return ActorSurface.texture(player,original);
    }
}
