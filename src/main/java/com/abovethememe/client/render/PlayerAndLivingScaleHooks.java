package com.abovethememe.client.render;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.client.slice.EntitySliceRenderHandler;
import com.abovethememe.client.vfx.AuthorCalligraphyRenderer;
import com.abovethememe.client.vfx.CalligraphyEntityDissolveRenderer;
import com.abovethememe.client.vfx.CalligraphyWaterVfx;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.mojang.blaze3d.vertex.PoseStack;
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
        if (AuthorCalligraphyRenderer.applyBanishSpaghettifyTransform(living, poseStack)) {
            return;
        }
        CalligraphyEntityDissolveRenderer.applyElementalBodyTransform(living, partialTick, poseStack);
        CalligraphyWaterVfx.applyAbyssalCrushTransform(living, poseStack);
        int liquidForm = EntitySliceRenderHandler.resolveLiquidFormForRender(living);
        if (liquidForm != LivingLiquefactionHandler.LIQUID_NONE) {
            EntitySliceRenderHandler.applyLiquidSquashTransform(living, liquidForm, partialTick, poseStack);
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
        if (cap != null) {
            float raw = cap.getCustomScaleFactor();
            float s = Float.isFinite(raw) && raw > 0.0f ? Mth.clamp(raw, 0.20f, 5.0f) : 1.0f;
            if (Math.abs(s - 1.0f) > 0.01f) {
                poseStack.scale(s, s, s);
            }
        }
    }
}
