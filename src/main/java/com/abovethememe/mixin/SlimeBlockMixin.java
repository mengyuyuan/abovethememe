package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.ContactBehavior;
import com.abovethememe.core.conceptknife.BlockPhysicsTraitHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SlimeBlock.class)
public abstract class SlimeBlockMixin {

    @Inject(method = "fallOn", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severSlimeFallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance, CallbackInfo ci) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_BOUNCE)) {
            entity.causeFallDamage(fallDistance, 1.0F, level.damageSources().fall());
            ci.cancel();
        }
    }

    @Inject(method = "updateEntityAfterFallOn", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severSlimeBounce(BlockGetter level, Entity entity, CallbackInfo ci) {
        BlockPos below = entity.getOnPosLegacy();
        BlockPos sup = entity.getOnPos();
        if (BlockMechanicManager.hasFlag(level, below, BlockMechanicManager.BLOCK_BOUNCE)
                || BlockMechanicManager.hasFlag(level, sup, BlockMechanicManager.BLOCK_BOUNCE)
                || BlockMechanicManager.hasFlag(level, entity.blockPosition().below(), BlockMechanicManager.BLOCK_BOUNCE)) {
            if (!BlockPhysicsTraitHandler.handleCustomEntityBounceAfterFallOn(level, entity)) {
                entity.setDeltaMovement(entity.getDeltaMovement().multiply(1.0D, 0.0D, 1.0D));
            }
            ci.cancel();
        }
    }

    @Inject(method = "stepOn", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severSlimeStepSlow(Level level, BlockPos pos, BlockState state, Entity entity, CallbackInfo ci) {
        if (!ContactBehavior.inCallback(level,pos,state,entity)
                && BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_BOUNCE)) {
            ci.cancel();
        }
    }
}
