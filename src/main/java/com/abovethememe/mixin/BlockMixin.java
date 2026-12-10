package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BlockPhysicsTraitHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Bypasses Block.OCCLUSION_CACHE whenever either the block or its neighbor has severed/grafted opacity,
 * transparency, or flowing-liquid flags so X-ray void holes and chunk overdraw never leak globally.
 */
@Mixin(Block.class)
public abstract class BlockMixin {

    private static final int VIS_TRANSPARENT_MASK = BlockMechanicManager.BLOCK_OPACITY;
    private static final int VIS_TRANSPARENT_GRAFT = BlockMechanicManager.GRAFT_TRANSPARENT
            | BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA;
    private static final int VIS_OPAQUE_MASK = BlockMechanicManager.BLOCK_TRANSPARENCY;
    private static final int VIS_OPAQUE_GRAFT = BlockMechanicManager.GRAFT_OPAQUE;

    @Inject(
            method = "shouldRenderFace(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void abovethememe$bypassOcclusionCacheForModifiedBlocks(BlockState state, BlockGetter level,
                                                                           BlockPos pos, Direction face, BlockPos adjPos,
                                                                           CallbackInfoReturnable<Boolean> cir) {
        int posMask = BlockMechanicManager.getMask(level, pos);
        int posGraft = BlockMechanicManager.getGraftMask(level, pos);
        int adjMask = BlockMechanicManager.getMask(level, adjPos);
        int adjGraft = BlockMechanicManager.getGraftMask(level, adjPos);
        boolean posVis = (posMask & (VIS_TRANSPARENT_MASK | VIS_OPAQUE_MASK)) != 0
                || (posGraft & (VIS_TRANSPARENT_GRAFT | VIS_OPAQUE_GRAFT)) != 0;
        boolean adjVis = (adjMask & (VIS_TRANSPARENT_MASK | VIS_OPAQUE_MASK)) != 0
                || (adjGraft & (VIS_TRANSPARENT_GRAFT | VIS_OPAQUE_GRAFT)) != 0;
        if (!posVis && !adjVis) {
            return;
        }
        boolean adjTransparent = (adjMask & VIS_TRANSPARENT_MASK) != 0
                || (adjGraft & VIS_TRANSPARENT_GRAFT) != 0;
        if (adjTransparent) {
            cir.setReturnValue(true);
            return;
        }
        BlockState adjState = level.getBlockState(adjPos);
        boolean adjOpaque = (adjMask & VIS_OPAQUE_MASK) != 0
                || (adjGraft & VIS_OPAQUE_GRAFT) != 0;
        if (adjOpaque) {
            VoxelShape selfShape = state.getFaceOcclusionShape(level, pos, face);
            if (selfShape.isEmpty()) {
                cir.setReturnValue(true);
                return;
            }
            boolean render = Shapes.joinIsNotEmpty(selfShape, Shapes.block(), BooleanOp.ONLY_FIRST);
            cir.setReturnValue(render);
            return;
        }
        if (state.skipRendering(adjState, face)) {
            cir.setReturnValue(false);
            return;
        }
        if (adjState.canOcclude()) {
            VoxelShape s0 = state.getFaceOcclusionShape(level, pos, face);
            if (s0.isEmpty()) {
                cir.setReturnValue(true);
                return;
            }
            VoxelShape s1 = adjState.getFaceOcclusionShape(level, adjPos, face.getOpposite());
            cir.setReturnValue(Shapes.joinIsNotEmpty(s0, s1, BooleanOp.ONLY_FIRST));
            return;
        }
        cir.setReturnValue(true);
    }

    @Inject(
            method = "updateEntityAfterFallOn(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void abovethememe$customSlimeBounceAfterFallOn(BlockGetter level, Entity entity, CallbackInfo ci) {
        if ((Object) this instanceof net.minecraft.world.level.block.SlimeBlock) {
            return;
        }
        if (BlockPhysicsTraitHandler.handleCustomEntityBounceAfterFallOn(level, entity)) {
            ci.cancel();
        }
    }
}
