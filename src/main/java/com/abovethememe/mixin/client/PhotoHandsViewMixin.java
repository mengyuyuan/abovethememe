package com.abovethememe.mixin.client;

import com.abovethememe.photo.PhotoView;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.*;
import net.minecraft.client.renderer.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class PhotoHandsViewMixin {
    @Shadow protected abstract void renderArmWithItem(AbstractClientPlayer player,float partial,float pitch,
            InteractionHand hand,float swing,ItemStack item,float equipped,PoseStack stack,MultiBufferSource out,int light);

    // An empty vanilla arm and a filled map both read the viewer's own skin or world.
    // Render only known held items from the projected actor, without swapping inventory slots.
    @Inject(method="renderHandsWithItems",at=@At("HEAD"),cancellable=true)
    private void above$recordedHands(float partial,PoseStack stack,MultiBufferSource.BufferSource out,
            LocalPlayer viewer,int light,CallbackInfo ci) {
        if (!PhotoView.active() && !com.abovethememe.client.dayun.Flat2dView.rendering()) return;
        ci.cancel();
        var past=PhotoView.firstPerson();
        if (past==null) return;
        for (var hand:InteractionHand.values()) {
            var item=past.getItemInHand(hand);
            if (item.isEmpty() || item.getItem() instanceof MapItem) continue;
            renderArmWithItem(past,PhotoView.handTime(past),past.getXRot(),hand,
                    hand==InteractionHand.MAIN_HAND?past.attackAnim:0,item,0,stack,out,light);
        }
        out.endBatch();
    }
}
