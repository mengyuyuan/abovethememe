package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.BlockView;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(net.minecraft.client.renderer.block.ModelBlockRenderer.class)
abstract class FaceViewMixin {
    @Inject(method="shouldRenderFace",at=@At("HEAD"),cancellable=true)
    private void above$face(net.minecraft.client.renderer.block.BlockAndTintGetter level,BlockState state,
            net.minecraft.core.Direction face,BlockPos neighbor,CallbackInfoReturnable<Boolean> cir) {
        int adjacent=BlockView.opacity(level,neighbor);
        if (adjacent==BlockView.CLEAR) {
            cir.setReturnValue(true);
            return;
        }
        if (adjacent==BlockView.OPAQUE) {
            cir.setReturnValue(state.getFaceOcclusionShape(face).isEmpty());
            return;
        }
        if (BlockView.opacity(level,neighbor.relative(face.getOpposite()))==BlockView.CLEAR
                && !state.skipRendering(level.getBlockState(neighbor),face)) cir.setReturnValue(true);
    }
}
