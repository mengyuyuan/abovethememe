package com.abovethememe.mixin.client;

import com.abovethememe.client.gui.PaperPalm;
import com.abovethememe.client.vfx.AuthorCalligraphyRenderer;
import com.abovethememe.item.AuthorBrushItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Entity equipment renders before the world-space nib, including on a remote client. */
@Mixin(ItemInHandLayer.class)
public abstract class CalligraphyHandMixin {
    @Inject(method="render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",at=@At("HEAD"))
    private void above$paperLayer(PoseStack pose,MultiBufferSource buffers,int light,LivingEntity actor,
                                  float stride,float amount,float partial,float age,float yaw,float pitch,CallbackInfo ci) {
        if (actor instanceof Player holder && PaperPalm.active(holder) &&
                ((ItemInHandLayer<?,?>)(Object)this).getParentModel() instanceof net.minecraft.client.model.HumanoidModel<?> model)
            PaperPalm.render(model,holder,pose,buffers);
    }

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void abovethememe$writingHand(LivingEntity entity, ItemStack stack, ItemDisplayContext display,
                                         HumanoidArm arm, PoseStack pose, MultiBufferSource buffers,
                                         int light, CallbackInfo ci) {
        if (entity instanceof Player user && PaperPalm.replaced(user,stack,arm)) {
            ci.cancel();
            return;
        }
        if (stack.getItem() instanceof com.abovethememe.photo.CameraItem &&
                ((ItemInHandLayer<?,?>)(Object)this).getParentModel() instanceof net.minecraft.client.model.HumanoidModel<?> model &&
                com.abovethememe.photo.Shutter.lens(model,entity,stack,arm,pose,buffers,light)) {
            ci.cancel();
            return;
        }
        if (entity instanceof Player holder && arm==holder.getMainArm() &&
                stack.getItem() instanceof com.abovethememe.photo.PhotoPaper &&
                com.abovethememe.photo.PhotoPane.presenting(holder)) {
            ci.cancel();
            return;
        }
        if (entity instanceof Player player && stack.getItem() instanceof AuthorBrushItem
                && AuthorCalligraphyRenderer.replacesHeldModel(player, arm)) ci.cancel();
    }
}
