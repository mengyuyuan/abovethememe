package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.MiningException;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockBehaviour.class)
public abstract class MiningProgressMixin {
    @WrapOperation(method="getDestroyProgress",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/block/state/BlockState;getDestroySpeed(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"))
    private float above$mine(BlockState state,BlockGetter level,BlockPos pos,Operation<Float> original) {
        return MiningException.miningTime(state,level,pos,original.call(state,level,pos));
    }
}
