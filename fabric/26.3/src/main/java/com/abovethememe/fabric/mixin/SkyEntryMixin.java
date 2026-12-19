package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.BlockView;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(net.minecraft.world.level.lighting.ChunkSkyLightSources.class)
abstract class SkyEntryMixin {
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method={"update","findLowestSourceBelow"},
        at=@At(value="INVOKE",target="Lnet/minecraft/world/level/BlockGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState above$sky(net.minecraft.world.level.BlockGetter world,BlockPos pos,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<BlockState> read) {
        return BlockView.light(world,pos,read.call(world,pos));
    }
}
