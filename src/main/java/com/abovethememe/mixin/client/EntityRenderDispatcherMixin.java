package com.abovethememe.mixin.client;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.client.vfx.AuthorCalligraphyRenderer;
import com.abovethememe.client.render.PlayerAndLivingScaleHooks;
import com.abovethememe.client.slice.EntitySliceRenderHandler;
import com.abovethememe.core.conceptknife.EntityConceptRulesHandler;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.entity.ImpostorEntity;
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

    // Hide a moving subject before the dispatcher draws its shadow, flames or
    // custom renderer. An ordinary photograph retains the whole original frame.
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void abovethememe$exposeScenery(Entity entity, double x, double y, double z,
            float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (com.abovethememe.photo.Viewer.backdrop() && (entity instanceof LivingEntity ||
                com.abovethememe.photo.Viewer.movingSubject(entity))
                || com.abovethememe.photo.Viewer.hideCarriage(entity)) ci.cancel();
    }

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
        if (entity instanceof net.minecraft.world.entity.item.ItemEntity dropped
                && com.abovethememe.client.BorrowedItemView.draw(dropped,partialTicks,poseStack,bufferSource,packedLight)) return;
        if (EntitySliceRenderHandler.tryInterceptNonLivingRenderer(
                instance, entity, entityYaw, partialTicks, poseStack, bufferSource, packedLight)) {
            return;
        }
        if (entity instanceof LivingEntity living) {
            var fold=com.abovethememe.client.dayun.SurfaceMesh.open(living,partialTicks,poseStack);
            if (fold!=null) {
                try (fold) {
                    original.call(instance,entity,entityYaw,partialTicks,poseStack,fold.wrap(bufferSource),packedLight);
                }
                return;
            }
            boolean custom = !(instance instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?>);
            if (custom || AuthorCalligraphyRenderer.hasBanishRifts()) {
                poseStack.pushPose();
                try {
                    AuthorCalligraphyRenderer.applyBanishPull(living, poseStack, partialTicks);
                    if (custom) PlayerAndLivingScaleHooks.applyCustomLivingScale(living, poseStack, partialTicks, true);
                    original.call(instance, entity, entityYaw, partialTicks, poseStack, bufferSource, packedLight);
                } finally {
                    poseStack.popPose();
                }
                return;
            }
        }
        original.call(instance, entity, entityYaw, partialTicks, poseStack, bufferSource, packedLight);
    }

    @WrapOperation(method="render",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderShadow(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/Entity;FFLnet/minecraft/world/level/LevelReader;F)V"))
    private void abovethememe$bendShadow(PoseStack stack, MultiBufferSource out, Entity entity, float weight,
            float partial, LevelReader level, float radius, Operation<Void> original) {
        var offset=com.abovethememe.photo.Shutter.shadow(entity,partial);
        if (offset==null) {
            original.call(stack,out,entity,weight,partial,level,radius);
            return;
        }
        stack.pushPose();
        try {
            stack.translate(offset.x,0,offset.z);
            original.call(stack,out,entity,weight,partial,level,radius);
        } finally { stack.popPose(); }
    }

    @ModifyVariable(method = "renderShadow", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private static float abovethememe$scaleShadowRadius(float radius, PoseStack poseStack, MultiBufferSource bufferSource,
                                                        Entity entity, float weight, float partialTicks, LevelReader level) {
        if (entity instanceof ImpostorEntity imp && !imp.isExposed() && !imp.isPlayerDisguise()) {
            String k = imp.getDisguiseKind();
            if (k.contains("sheep") || k.contains("cow") || k.contains("iron_golem")) {
                return 0.7f;
            }
            if (k.contains("wolf") || k.contains("cat") || k.contains("pig")) {
                return 0.4f;
            }
            return 0.5f;
        }
        if (entity instanceof LivingEntity living) {
            if (Flat2dCapabilityProvider.get(living).map(IFlat2dCapability::is2d).orElse(false)) {
                return Math.min(radius, 0.08f);
            }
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
        if (entity instanceof DayunFlatEntity) {
            ci.cancel();
            return;
        }
        if (entity instanceof ImpostorEntity imp) {
            if (imp.isExposed() || imp.getMutationProgress() > 0.35f) {
                ci.cancel();
            }
            return;
        }
        if (entity instanceof LivingEntity living) {
            if (EntitySliceRenderHandler.shouldHideShadowForLiquid(living)
                    || MimicryCapabilityProvider.get(living).map(c -> c.isExposed() || c.isFullyTransformed()).orElse(false)) {
                ci.cancel();
            }
        }
    }
}
