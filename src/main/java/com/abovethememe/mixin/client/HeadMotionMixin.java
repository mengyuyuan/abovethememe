package com.abovethememe.mixin.client;

import com.abovethememe.core.conceptknife.PistonMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.PistonHeadRenderer;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PistonHeadRenderer.class)
public abstract class HeadMotionMixin {
    @Inject(method="render(Lnet/minecraft/world/level/block/piston/PistonMovingBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",at=@At("HEAD"),cancellable=true)
    private void above$instant(PistonMovingBlockEntity piston,float partial,PoseStack pose,
                               MultiBufferSource buffer,int light,int overlay,CallbackInfo ci) {
        if (!PistonMotion.instant(piston)) return;
        // Only the source jumps to its final position. The load still moves normally.
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(piston.getMovedState(),pose,buffer,light,overlay);
        ci.cancel();
    }
}
