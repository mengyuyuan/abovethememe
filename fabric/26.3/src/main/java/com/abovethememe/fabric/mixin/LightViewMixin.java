package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.BlockView;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(net.minecraft.world.level.lighting.LightEngine.class)
abstract class LightViewMixin {
    @org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final
    protected net.minecraft.world.level.chunk.LightChunkGetter chunkSource;

    @Inject(method="getState",at=@At("RETURN"),cancellable=true)
    private void above$light(BlockPos pos,CallbackInfoReturnable<BlockState> cir) {
        BlockState actual=cir.getReturnValue();
        BlockState view=BlockView.light(chunkSource.getLevel(),pos,actual);
        if (actual!=view) cir.setReturnValue(view);
    }
}
