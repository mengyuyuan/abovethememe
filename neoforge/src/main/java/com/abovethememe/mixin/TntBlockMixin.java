package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockMechanicManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TntBlock.class)
public abstract class TntBlockMixin {

    private static void emitDudSmoke(Level level, BlockPos pos) {
        if (level instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 8, 0.25, 0.2, 0.25, 0.02);
            sl.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.7f, 1.3f);
        }
    }

    @Inject(method = "onPlace", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severTntOnPlace(BlockState state, Level level, BlockPos pos,
                                              BlockState oldState, boolean isMoving, CallbackInfo ci) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_EXPLOSIVE)
                && level.hasNeighborSignal(pos)) {
            emitDudSmoke(level, pos);
            ci.cancel();
        }
    }

    @Inject(method = "neighborChanged", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severTntNeighborChanged(BlockState state, Level level, BlockPos pos,
                                                      Block block, BlockPos fromPos, boolean isMoving, CallbackInfo ci) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_EXPLOSIVE)
                && level.hasNeighborSignal(pos)) {
            emitDudSmoke(level, pos);
            ci.cancel();
        }
    }

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severTntUseIgnite(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                Player player, InteractionHand hand, BlockHitResult hit,
                                                CallbackInfoReturnable<net.minecraft.world.ItemInteractionResult> cir) {
        ItemStack held = player.getItemInHand(hand);
        if ((held.is(Items.FLINT_AND_STEEL) || held.is(Items.FIRE_CHARGE))
                && BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_EXPLOSIVE)) {
            emitDudSmoke(level, pos);
            cir.setReturnValue(net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide));
        }
    }

    @Inject(method = "onProjectileHit", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severTntProjectileHit(Level level, BlockState state, BlockHitResult hit,
                                                    Projectile projectile, CallbackInfo ci) {
        BlockPos pos = hit.getBlockPos();
        if (projectile.isOnFire() && BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_EXPLOSIVE)) {
            emitDudSmoke(level, pos);
            ci.cancel();
        }
    }

    @Inject(
            method = "onCaughtFire(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private void abovethememe$severTntIgnite(BlockState state, Level world, BlockPos pos,
                                             @Nullable Direction face, @Nullable LivingEntity igniter, CallbackInfo ci) {
        if (BlockMechanicManager.hasFlag(world, pos, BlockMechanicManager.BLOCK_EXPLOSIVE)) {
            emitDudSmoke(world, pos);
            ci.cancel();
        }
    }

    @Inject(method = "wasExploded", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severTntChainExplosion(Level level, BlockPos pos, Explosion explosion, CallbackInfo ci) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_EXPLOSIVE)) {
            ci.cancel();
        }
    }
}
