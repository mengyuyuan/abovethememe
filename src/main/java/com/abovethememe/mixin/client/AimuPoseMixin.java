package com.abovethememe.mixin.client;

import com.abovethememe.client.aimu.AimuPose;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Unique;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class AimuPoseMixin {
    @Unique private AimuPose.Snapshot abovethememe$activePose;

    // The shared model is also rendered off-screen by the camera. A cancelled or failed
    // layer can skip popPose; unwind the skeleton on every exit, including nested renders.
    @WrapMethod(method="render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private void abovethememe$scopedPose(LivingEntity entity, float yaw, float partial, PoseStack stack,
                                         MultiBufferSource buffers, int light, Operation<Void> original) {
        if (!(entity instanceof AbstractClientPlayer)) {
            original.call(entity, yaw, partial, stack, buffers, light);
            return;
        }
        var outer = abovethememe$activePose;
        abovethememe$activePose = null;
        try {
            original.call(entity, yaw, partial, stack, buffers, light);
        } finally {
            var saved = abovethememe$activePose;
            abovethememe$activePose = outer;
            if (saved != null) saved.restore();
        }
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", shift = At.Shift.AFTER))
    private void abovethememe$pose(LivingEntity entity, float yaw, float partial, PoseStack stack,
                                    MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer player
                && ((LivingEntityRenderer<?, ?>)(Object)this).getModel() instanceof PlayerModel<?> model) {
            abovethememe$activePose = AimuPose.animate(player, model, stack, partial);
            // Both transformations use the same vanilla skeleton. Save and restore it only once.
            if (com.abovethememe.core.longji.SpineBody.giant(player)) {
                if (abovethememe$activePose == null) abovethememe$activePose = new AimuPose.Snapshot(model);
                com.abovethememe.client.longji.SpineMuscle.stance(player, model, partial);
            } else if (com.abovethememe.core.longji.SpineBody.visible(player)) {
                double force=com.abovethememe.client.longji.SpineMuscle.wind(player,partial);
                if(force>.001) {
                    if (abovethememe$activePose == null) abovethememe$activePose = new AimuPose.Snapshot(model);
                    com.abovethememe.client.longji.SpineMuscle.jab(player,model,force);
                }
            }
            if(player.getVehicle() instanceof com.abovethememe.entity.DragonCarriage cart) {
                if (abovethememe$activePose == null) abovethememe$activePose = new AimuPose.Snapshot(model);
                com.abovethememe.client.longji.SpineMuscle.drive(player,model,cart,partial);
            }
            if (com.abovethememe.client.dayun.Flat2dPose.active(player)) {
                if (abovethememe$activePose == null) abovethememe$activePose = new AimuPose.Snapshot(model);
                com.abovethememe.client.dayun.Flat2dPose.animate(player,model,partial);
            }
        }
    }
}
