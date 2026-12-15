package com.abovethememe.mixin;

import com.abovethememe.photo.FrameHistory;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
abstract class PhotoChunkMixin {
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
