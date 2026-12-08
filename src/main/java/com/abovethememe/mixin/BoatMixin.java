package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockPhysicsTraitHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import javax.annotation.Nullable;

@Mixin(Boat.class)
public abstract class BoatMixin {

    @WrapOperation(
            method = "getGroundFriction",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFriction(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;)F", remap = false),
            require = 0
    )
    private float abovethememe$wrapBoatFriction(BlockState state, LevelReader level, BlockPos pos,
                                                @Nullable Entity entity, Operation<Float> original) {
        return BlockPhysicsTraitHandler.getEffectiveBlockFriction(state, level, pos, entity, original.call(state, level, pos, entity));
    }
}
