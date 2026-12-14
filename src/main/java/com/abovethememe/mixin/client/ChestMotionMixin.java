package com.abovethememe.mixin.client;

import com.abovethememe.core.conceptknife.PistonMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChestRenderer.class)
public abstract class ChestMotionMixin {
    @Inject(method="render(Lnet/minecraft/world/level/block/entity/BlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",at=@At("TAIL"))
    private void above$head(BlockEntity chest,float partial,PoseStack pose,MultiBufferSource buffer,
                            int light,int overlay,CallbackInfo ci) {
        float distance=PistonMotion.travel(chest,partial);
        if (distance<=0 || !chest.getBlockState().hasProperty(ChestBlock.FACING)) return;
        var facing=chest.getBlockState().getValue(ChestBlock.FACING);
        var head=Blocks.PISTON_HEAD.defaultBlockState().setValue(PistonHeadBlock.FACING,facing)
                .setValue(PistonHeadBlock.SHORT,distance<.5f);
        pose.pushPose();
        pose.translate(facing.getStepX()*distance,0,facing.getStepZ()*distance);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(head,pose,buffer,light,overlay);
        pose.popPose();
    }
}
