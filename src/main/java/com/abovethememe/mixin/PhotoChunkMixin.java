package com.abovethememe.mixin;

import com.abovethememe.photo.FrameHistory;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
abstract class PhotoChunkMixin {
    // Historical writes keep the engine's light, heightmap and block entity bookkeeping.
    // Only the two gameplay callbacks for this exact cell are skipped.
    @WrapOperation(method="setBlockState",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/block/state/BlockState;onRemove(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"))
    private void above$photoRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving,Operation<Void> run) {
        if (!FrameHistory.projecting(level,pos)) run.call(state,level,pos,next,moving);
    }

    @WrapOperation(method="setBlockState",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/block/state/BlockState;onPlace(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"))
    private void above$photoPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving,Operation<Void> run) {
        if (!FrameHistory.projecting(level,pos)) run.call(state,level,pos,old,moving);
    }

    @Inject(method="setBlockEntity",at=@At("RETURN"))
    private void above$photoContents(net.minecraft.world.level.block.entity.BlockEntity be,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        FrameHistory.remember(be);
    }

    @Inject(method="setBlockState",at=@At("HEAD"))
    private void above$rememberChange(BlockPos pos, BlockState state, boolean moved, CallbackInfoReturnable<BlockState> ci) {
        FrameHistory.change((LevelChunk)(Object)this,pos,state);
    }
}
