package com.abovethememe.mixin.client;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.client.render.PlayerAndLivingScaleHooks;
import com.abovethememe.client.slice.EntitySliceRenderHandler;
import com.abovethememe.core.conceptknife.EntityConceptRulesHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses vanilla dark oval ground shadows underneath melted liquid creatures
 * so luminous lava pools and translucent crystal water pools sit cleanly on the floor.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {

    @WrapOperation(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
            )
    )
    private <E extends Entity> void abovethememe$interceptCustomEntityRenderer(
            EntityRenderer<E> instance, E entity, float entityYaw, float partialTicks,
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, Operation<Void> original) {
        if (EntitySliceRenderHandler.tryInterceptNonLivingRenderer(
                instance, entity, entityYaw, partialTicks, poseStack, bufferSource, packedLight)) {
            return;
        }
        if (entity instanceof LivingEntity living && !(instance instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?>)) {
            poseStack.pushPose();
            try {
                PlayerAndLivingScaleHooks.applyCustomLivingScale(living, poseStack, partialTicks);
                original.call(instance, entity, entityYaw, partialTicks, poseStack, bufferSource, packedLight);
            } finally {
                poseStack.popPose();
            }
            return;
        }
        original.call(instance, entity, entityYaw, partialTicks, poseStack, bufferSource, packedLight);
    }

    @ModifyVariable(method = "renderShadow", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private static float abovethememe$scaleShadowRadius(float radius, PoseStack poseStack, MultiBufferSource bufferSource,
                                                        Entity entity, float weight, float partialTicks, LevelReader level) {
        if (entity instanceof LivingEntity living) {
            float raw = SeveredCapabilityProvider.get(living)
                    .map(ISeveredCapability::getCustomScaleFactor)
                    .orElse(1.0f);
            if (raw > 0.0f && Float.isFinite(raw) && Math.abs(raw - 1.0f) > 0.01f) {
                float s = Mth.clamp(raw, EntityConceptRulesHandler.MIN_SCALE, EntityConceptRulesHandler.MAX_SCALE);
                return Mth.clamp(radius * s, 0.05f, 12.0f);
            }
        }
        return radius;
    }

    @Inject(method = "renderShadow", at = @At("HEAD"), cancellable = true)
    private static void abovethememe$hideLiquidShadow(PoseStack poseStack, MultiBufferSource bufferSource,
                                                       Entity entity, float weight, float partialTicks,
                                                       LevelReader level, float radius, CallbackInfo ci) {
        if (entity instanceof LivingEntity living && EntitySliceRenderHandler.shouldHideShadowForLiquid(living)) {
            ci.cancel();
        }
    }
}
