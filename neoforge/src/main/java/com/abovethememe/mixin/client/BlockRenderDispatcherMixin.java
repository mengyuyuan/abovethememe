package com.abovethememe.mixin.client;

import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hides the static cube mesh for blocks granted liquid flow so GraftedBlockWorldRenderer can draw
 * live sloped, rippling, animated flowing water/lava currents made of that block's material.
 */
@Mixin(BlockRenderDispatcher.class)
public abstract class BlockRenderDispatcherMixin {

    @Inject(
            method = "renderBatched(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void abovethememe$skipStaticCubeForFlowing7(BlockState state, BlockPos pos, BlockAndTintGetter level,
                                                        PoseStack poseStack, VertexConsumer consumer,
                                                        boolean checkSides, RandomSource random, CallbackInfo ci) {
        if (shouldHideStaticMesh(level, pos)) {
            ci.cancel();
        }
    }

    @Inject(
            method = "renderBatched(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;Lnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private void abovethememe$skipStaticCubeForFlowing9(BlockState state, BlockPos pos, BlockAndTintGetter level,
                                                        PoseStack poseStack, VertexConsumer consumer,
                                                        boolean checkSides, RandomSource random,
                                                        ModelData modelData, RenderType renderType, CallbackInfo ci) {
        if (shouldHideStaticMesh(level, pos)) {
            ci.cancel();
        }
    }

    private static boolean shouldHideStaticMesh(BlockAndTintGetter level, BlockPos pos) {
        var painted=com.abovethememe.core.conceptknife.BlockSurfaces.CLIENT;
        var view=painted.isEmpty() ? null : painted.get(pos.asLong());
        if (view!=null && view.matches(level.getBlockState(pos))) return true;
        return BlockMechanicManager.hasFlag(level, pos,
                BlockMechanicManager.BLOCK_OPACITY | BlockMechanicManager.BLOCK_TRANSPARENCY)
                || BlockMechanicManager.hasGraftFlag(level, pos,
                BlockMechanicManager.GRAFT_FLOW_WATER
                        | BlockMechanicManager.GRAFT_FLOW_LAVA
                        | BlockMechanicManager.GRAFT_TRANSPARENT
                        | BlockMechanicManager.GRAFT_OPAQUE);
    }
}
