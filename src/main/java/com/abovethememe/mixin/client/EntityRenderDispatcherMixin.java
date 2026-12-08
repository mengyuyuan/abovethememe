package com.abovethememe.mixin.client;

import com.abovethememe.client.slice.EntitySliceRenderHandler;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses vanilla dark oval ground shadows underneath melted liquid creatures
 * so luminous lava pools and translucent crystal water pools sit cleanly on the floor.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {

    @Inject(method = "renderShadow", at = @At("HEAD"), cancellable = true)
    private static void abovethememe$hideLiquidShadow(PoseStack poseStack, MultiBufferSource bufferSource,
                                                       Entity entity, float weight, float partialTicks,
                                                       LevelReader level, float radius, CallbackInfo ci) {
        if (entity instanceof LivingEntity living && EntitySliceRenderHandler.shouldHideShadowForLiquid(living)) {
            ci.cancel();
        }
    }
}
