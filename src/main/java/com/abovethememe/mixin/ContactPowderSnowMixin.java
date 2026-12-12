package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ContactBehavior;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Borrow the native snow friction and freezing without ever melting the carrier. */
@Mixin(PowderSnowBlock.class)
public abstract class ContactPowderSnowMixin {
    @WrapOperation(method = "entityInside", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getFeetBlockState()Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState abovethememe$borrowedFeet(Entity visitor, Operation<BlockState> original) {
        return ContactBehavior.borrowedSnow(visitor) ? Blocks.POWDER_SNOW.defaultBlockState() : original.call(visitor);
    }

    @WrapOperation(method = "entityInside", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;destroyBlock(Lnet/minecraft/core/BlockPos;Z)Z"))
    private boolean abovethememe$keepCarrier(Level level, BlockPos pos, boolean drops, Operation<Boolean> original) {
        return !ContactBehavior.protectSnowCarrier(level,pos) && original.call(level,pos,drops);
    }
}
