package com.abovethememe.mixin.client;

import com.abovethememe.client.aimu.AimuPose;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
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
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", shift = At.Shift.AFTER))
    private void abovethememe$pose(LivingEntity entity, float yaw, float partial, PoseStack stack,
                                    MultiBufferSource buffers, int light, CallbackInfo ci,
                                    @Share("aimuPose") LocalRef<AimuPose.Snapshot> saved) {
        if (entity instanceof AbstractClientPlayer player
                && ((LivingEntityRenderer<?, ?>)(Object)this).getModel() instanceof PlayerModel<?> model) {
            var pose = AimuPose.animate(player, model, stack, partial);
            // Both transformations use the same vanilla skeleton. Save and restore it only once.
            if (com.abovethememe.core.longji.SpineBody.giant(player)) {
                if (pose == null) pose = new AimuPose.Snapshot(model);
                com.abovethememe.client.longji.SpineMuscle.stance(player, model, partial);
            } else if (com.abovethememe.core.longji.SpineBody.visible(player)) {
                double force=com.abovethememe.client.longji.SpineMuscle.wind(player,partial);
                if(force>.001) {
                    if(pose==null) pose=new AimuPose.Snapshot(model);
                    com.abovethememe.client.longji.SpineMuscle.jab(player,model,force);
                }
            }
            if(player.getVehicle() instanceof com.abovethememe.entity.DragonCarriage cart) {
                if(pose==null) pose=new AimuPose.Snapshot(model);
                com.abovethememe.client.longji.SpineMuscle.drive(player,model,cart,partial);
            }
            saved.set(pose);
        }
    }

    // Armor and held items have now consumed this pose. The first-person hand renderer
    // never enters this method, and the player's view and network angles never change.
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void abovethememe$unpose(CallbackInfo ci, @Share("aimuPose") LocalRef<AimuPose.Snapshot> saved) {
        if (saved.get() != null) saved.get().restore();
    }
}
