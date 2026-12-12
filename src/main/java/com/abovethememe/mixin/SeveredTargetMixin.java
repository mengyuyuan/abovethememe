package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.GraftedRedstone;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TargetBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TargetBlock.class)
public abstract class SeveredTargetMixin {
    @Inject(method = "onProjectileHit", at = @At("HEAD"), cancellable = true)
    private void abovethememe$disableScore(Level level, BlockState state, BlockHitResult hit, Projectile shot, CallbackInfo ci) {
        if (GraftedRedstone.cut(level, hit.getBlockPos())) ci.cancel();
    }
}
