package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.ContactBehavior;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HoneyBlock.class)
public abstract class HoneyBlockMixin {

    @Inject(method = "fallOn", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severHoneyFall(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance, CallbackInfo ci) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_STICKY)) {
            entity.causeFallDamage(fallDistance, 1.0F, level.damageSources().fall());
            ci.cancel();
        }
    }

    @Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severHoneySlide(BlockState state, Level level, BlockPos pos, Entity entity, CallbackInfo ci) {
        if (!ContactBehavior.inCallback(level,pos,state,entity)
                && BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_STICKY)) {
            ci.cancel();
        }
    }
}
