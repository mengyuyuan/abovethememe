package com.abovethememe.mixin.client;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.client.slice.EntitySliceRenderHandler;
import com.abovethememe.client.vfx.AuthorCalligraphyRenderer;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies physical liquid puddle flattening & custom concept scale inside LivingEntityRenderer.scale()
 * so NameTags stay upright and PoseStack push/pop frames never leak.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity> {

    @Inject(method = "scale", at = @At("TAIL"))
    private void abovethememe$applyLiquefactionScale(T living, PoseStack poseStack, float partialTick, CallbackInfo ci) {
        if (AuthorCalligraphyRenderer.applyBanishSpaghettifyTransform(living, poseStack)) {
            return;
        }
        int liquidForm = EntitySliceRenderHandler.resolveLiquidFormForRender(living);
        if (liquidForm != LivingLiquefactionHandler.LIQUID_NONE) {
            EntitySliceRenderHandler.applyLiquidSquashTransform(living, liquidForm, partialTick, poseStack);
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
        if (cap != null) {
            float raw = cap.getCustomScaleFactor();
            float s = Float.isFinite(raw) && raw > 0.0f ? Mth.clamp(raw, 0.25f, 3.5f) : 1.0f;
            if (Math.abs(s - 1.0f) > 0.01f) {
                poseStack.scale(s, s, s);
            }
        }
    }
}
