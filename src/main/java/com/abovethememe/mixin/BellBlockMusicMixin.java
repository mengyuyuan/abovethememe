package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockInstrumentPower;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The same vanilla entrance handles hand strikes, projectile strikes and redstone. */
@Mixin(BellBlock.class)
public abstract class BellBlockMusicMixin {
    @Inject(method="onProjectileHit",at=@At("HEAD"),cancellable=true)
    private void above$directedHit(Level level,net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.phys.BlockHitResult hit,net.minecraft.world.entity.projectile.Projectile shot,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (com.abovethememe.core.authorbrush.InkBells.strike(shot,hit.getBlockPos())) ci.cancel();
    }

    @Inject(method = "attemptToRing(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$noBell(Entity actor, Level level, BlockPos pos, Direction direction,
                                     CallbackInfoReturnable<Boolean> cir) {
        if (BlockInstrumentPower.detached(level, pos, (BellBlock)(Object)this) == null
                && BlockInstrumentPower.severedInstrument(level, pos)) cir.setReturnValue(false);
    }

    @Inject(method = "attemptToRing(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z",
            at = @At("RETURN"))
    private void abovethememe$hearBell(Entity actor, Level level, BlockPos pos, Direction direction,
                                       CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && level instanceof net.minecraft.server.level.ServerLevel sl)
            com.abovethememe.core.authorbrush.DawnBook.heard(sl,pos);
    }

    @WrapOperation(method = "attemptToRing(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"))
    private BlockEntity abovethememe$borrowBell(Level level, BlockPos pos, Operation<BlockEntity> original) {
        var detached = BlockInstrumentPower.detached(level, pos, (BellBlock)(Object)this);
        return detached != null ? detached : original.call(level, pos);
    }
}
