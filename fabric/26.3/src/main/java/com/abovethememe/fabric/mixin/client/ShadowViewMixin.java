package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.client.render.Actors;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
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
import com.abovethememe.fabric.client.render.MultiBufferSource;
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

@Mixin(EntityRenderer.class)
abstract class ShadowViewMixin {
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="extractShadow",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/renderer/entity/EntityRenderer;getShadowRadius(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)F"))
    private float above$shadow(float radius,EntityRenderState state) {
        var entity=Actors.owner(state);
        if (entity instanceof DayunFlatEntity) return 0;
        if (entity instanceof ImpostorEntity mask && (mask.isExposed() || mask.getMutationProgress()>0.35f)) return 0;
        if (entity instanceof LivingEntity living && (EntitySliceRenderHandler.shouldHideShadowForLiquid(living)
                || MimicryCapabilityProvider.get(living).map(c->c.isExposed() || c.isFullyTransformed()).orElse(false))) return 0;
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
}
