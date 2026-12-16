package com.abovethememe.mixin;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.BlockFallTransfer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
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

    @WrapMethod(method = "fall")
    private static FallingBlockEntity abovethememe$carryAbilities(Level level, BlockPos pos, BlockState state,
                                                                  Operation<FallingBlockEntity> original) {
        if (!(level instanceof ServerLevel sl)) return original.call(level, pos, state);
        return BlockFallTransfer.fall(sl,pos,state,() -> original.call(level,pos,state));
    }

    @WrapOperation(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z")
    )
    private boolean abovethememe$migrateGraftOnLand(Level level, BlockPos pos, BlockState state, int flags,
                                                     Operation<Boolean> original) {
        boolean placed = original.call(level, pos, state, flags);
        if (placed && !level.isClientSide && level instanceof ServerLevel sl) {
            BlockFallTransfer.landed(sl,(FallingBlockEntity) (Object) this,pos);
            com.abovethememe.photo.PhotoCues.landed((FallingBlockEntity)(Object)this,pos);
        }
        return placed;
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;spawnAtLocation(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/entity/item/ItemEntity;"))
    private ItemEntity abovethememe$dropCargo(FallingBlockEntity falling, ItemLike item, Operation<ItemEntity> original) {
        if (falling.level() instanceof ServerLevel level) {
            var stack = new ItemStack(item);
            BlockFallTransfer.drop(level,falling,falling.blockPosition(),stack);
            if (StackData.hasTag(stack)) return falling.spawnAtLocation(stack);
        }
        return original.call(falling,item);
    }
}
