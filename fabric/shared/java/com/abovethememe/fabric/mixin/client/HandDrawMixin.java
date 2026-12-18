package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

@Mixin(ItemInHandRenderer.class)
abstract class HandDrawMixin {
    @Inject(method="renderArmWithItem",at=@At("HEAD"),cancellable=true)
    private void oob$hand(AbstractClientPlayer player,float partial,float pitch,InteractionHand hand,float swing,
            ItemStack stack,float equip,PoseStack pose,MultiBufferSource out,int light,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new RenderHandEvent(pose,out,light,hand,stack,swing,equip))) ci.cancel();
    }
}
