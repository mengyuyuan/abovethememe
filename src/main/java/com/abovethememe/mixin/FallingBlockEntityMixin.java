package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockPhysicsTraitHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FallingBlockEntity.class)
public abstract class FallingBlockEntityMixin {

    @WrapOperation(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z")
    )
    private boolean abovethememe$migrateGraftOnLand(Level level, BlockPos pos, BlockState state, int flags,
                                                     Operation<Boolean> original) {
        boolean placed = original.call(level, pos, state, flags);
        if (placed && !level.isClientSide && level instanceof ServerLevel sl) {
            FallingBlockEntity self = (FallingBlockEntity) (Object) this;
            if (self.getPersistentData().getBoolean(BlockPhysicsTraitHandler.TAG_GRAFTED_GRAVITY)) {
                BlockPhysicsTraitHandler.onGraftedFallingBlockPlaced(sl, self, pos);
            }
        }
        return placed;
    }
}
