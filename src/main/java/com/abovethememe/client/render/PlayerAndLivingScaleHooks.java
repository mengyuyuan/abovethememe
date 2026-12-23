package com.abovethememe.client.render;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.client.dayun.DayunPlane;
import com.abovethememe.client.dayun.Flat2dPose;
import com.abovethememe.client.dayun.Flat2dSurfaceTransitionTracker;
import com.abovethememe.client.slice.EntitySliceRenderHandler;
import com.abovethememe.client.vfx.CalligraphyEntityDissolveRenderer;
import com.abovethememe.client.vfx.CalligraphyWaterVfx;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * Shared scale transform hook invoked by both LivingEntityRendererMixin and PlayerRendererMixin
 * (PlayerRenderer overrides LivingEntityRenderer.scale without calling super.scale).
 */
public final class PlayerAndLivingScaleHooks {

    private PlayerAndLivingScaleHooks() {
    }

    public static void applyCustomLivingScale(LivingEntity living, PoseStack poseStack, float partialTick) {
        applyCustomLivingScale(living, poseStack, partialTick, false);
    }

    public static void applyCustomLivingScale(LivingEntity living, PoseStack poseStack, float partialTick, boolean worldSpace) {
        CalligraphyEntityDissolveRenderer.applyElementalBodyTransform(living, partialTick, poseStack);
        CalligraphyWaterVfx.applyAbyssalCrushTransform(living, poseStack);
        int liquidForm = EntitySliceRenderHandler.resolveLiquidFormForRender(living);
        if (liquidForm != LivingLiquefactionHandler.LIQUID_NONE) {
            EntitySliceRenderHandler.applyLiquidSquashTransform(living, liquidForm, partialTick, poseStack);
            return;
        }
        if (!worldSpace && living instanceof net.minecraft.client.player.AbstractClientPlayer driver
                && driver.getVehicle() instanceof com.abovethememe.entity.DayunFlatEntity truck
                && Flat2dPose.active(driver) && DayunPlane.visible()) {
            DayunPlane.seat(poseStack, driver, truck, partialTick);
            return;
        }
        if (living instanceof net.minecraft.world.entity.player.Player player
                && com.abovethememe.core.longji.SpineBody.giant(player)) {
            float giant = com.abovethememe.core.longji.SpineForm.BODY_SCALE;
            poseStack.scale(giant, giant, giant);
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
        if (cap != null) {
            float raw = cap.getCustomScaleFactor();
            float s = Float.isFinite(raw) && raw > 0.0f ? Mth.clamp(raw, 0.20f, 5.0f) : 1.0f;
            if (Math.abs(s - 1.0f) > 0.01f) {
                poseStack.scale(s, s, s);
            }
        }
        IFlat2dCapability flatCap = com.abovethememe.photo.Viewer.paperPose(living);
        if (flatCap == null) flatCap = Flat2dCapabilityProvider.get(living).orElse(null);
        if (flatCap != null && flatCap.is2d()) {
            if (flatCap.getSurfaceMode() == IFlat2dCapability.SurfaceMode.BOUND_BOOK) {
                poseStack.scale(.13f, .13f, .007f);
                return;
            }
            Flat2dSurfaceTransitionTracker.applySmooth2dTransform(living, flatCap, poseStack, partialTick, worldSpace);
            // A two-sided image reads the same on the underside. Retain the world's light level.
            if (living instanceof net.minecraft.world.entity.player.Player && flatCap.isClingingOrSplat()
                    && flatCap.getAttachedFace() == net.minecraft.core.Direction.DOWN
                    && !com.abovethememe.client.gui.TraitSeverScreen.isRenderingEntityPreview()) {
                poseStack.last().normal().scale(1, 1, -1);
            }
        }
        var mimicCap = MimicryCapabilityProvider.get(living).orElse(null);
        if (mimicCap != null && (mimicCap.isExposed() || mimicCap.getStage() >= 3
                || Math.abs(mimicCap.getUncannyTiltDeg()) > 1.0f)) {
            float tilt = mimicCap.getUncannyTiltDeg();
            if (Math.abs(tilt) > 0.5f) {
                poseStack.mulPose(Axis.ZP.rotationDegrees(tilt * 0.25f));
            } else if ((living.tickCount / 40) % 7 == 0) {
                poseStack.mulPose(Axis.ZP.rotationDegrees(4.5f));
            }
        }
    }
}
