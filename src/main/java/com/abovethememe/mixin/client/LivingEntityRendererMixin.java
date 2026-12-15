package com.abovethememe.mixin.client;

import com.abovethememe.client.render.PlayerAndLivingScaleHooks;
import com.abovethememe.client.render.ActorSurface;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies physical liquid puddle flattening & custom concept scale right AFTER LivingEntityRenderer.scale()
 * inside LivingEntityRenderer.render(), so subclasses that override scale() without super.scale() (e.g.
 * PlayerRenderer, Ice & Fire RenderDragonBase, Geo/Citadel renderers) still receive concept scaling
 * while NameTags stay upright and PoseStack push/pop frames never leak.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity> {
    @ModifyExpressionValue(method="getRenderType",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getTextureLocation(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/resources/ResourceLocation;"))
    private ResourceLocation above$bodySurface(ResourceLocation original,T actor) {
        return ActorSurface.texture(actor,original);
    }

    @Inject(
            method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;scale(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;F)V",
                    shift = At.Shift.AFTER
            )
    )
    private void abovethememe$applyLiquefactionScale(T living, float entityYaw, float partialTick,
                                                     PoseStack poseStack, MultiBufferSource buffer,
                                                     int packedLight, CallbackInfo ci) {
        PlayerAndLivingScaleHooks.applyCustomLivingScale(living, poseStack, partialTick);
    }
}
