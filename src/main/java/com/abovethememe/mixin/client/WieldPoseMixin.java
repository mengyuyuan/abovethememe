package com.abovethememe.mixin.client;

import com.abovethememe.client.render.UsePose;
import com.abovethememe.core.conceptknife.ItemLooks;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class WieldPoseMixin {
    // Apply the reach in camera space, before the arm is rotated into model space.
    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="renderArmWithItem")
    private void above$reach(AbstractClientPlayer player,float partial,float pitch,InteractionHand hand,
                             float swing,ItemStack stack,float equip,PoseStack pose,MultiBufferSource buffers,
                             int light,com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> next) {
        if(hand==InteractionHand.MAIN_HAND && stack.isEmpty() &&
                com.abovethememe.core.longji.SpineBody.visible(player) &&
                !com.abovethememe.core.longji.SpineBody.giant(player)) {
            swing=com.abovethememe.client.longji.SpineMuscle.hold(player,swing,partial);
            // Keep the recovery visible even as vanilla lowers the empty hand to re-equip it.
            equip*=1-.94f*com.abovethememe.client.longji.SpineMuscle.wind(player,partial);
        }
        boolean lifted=hand==InteractionHand.MAIN_HAND && stack.isEmpty() &&
                com.abovethememe.photo.FingerLayer.lift(pose,player,partial);
        try {
            next.call(player,partial,pitch,hand,swing,stack,equip,pose,buffers,light);
        } finally {
            if (lifted) pose.popPose();
        }
    }

    @Inject(method="renderArmWithItem",at=@At("HEAD"),cancellable=true)
    private void above$usePose(AbstractClientPlayer player,float partial,float pitch,InteractionHand hand,
                               float swing,ItemStack stack,float equip,PoseStack pose,MultiBufferSource buffers,
                               int light,CallbackInfo ci) {
        if (stack.isEmpty() || !player.isUsingItem() || hand!=player.getUsedItemHand() || player.isScoping()) return;
        var kind=ItemLooks.pose(stack,player);
        if (kind==null) return;
        boolean right=UsePose.right(player);
        pose.pushPose();
        try {
            UsePose.hand(pose,player,kind,partial,equip);
            ((ItemInHandRenderer)(Object)this).renderItem(player,stack,right ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                    : ItemDisplayContext.FIRST_PERSON_LEFT_HAND,!right,pose,buffers,light);
        } finally { pose.popPose(); }
        ci.cancel();
    }
}
