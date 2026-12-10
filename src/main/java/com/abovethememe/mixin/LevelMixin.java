package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;

@Mixin(Level.class)
public abstract class LevelMixin {

    @Inject(method = "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$preventFlowCloneDestroyDrops(BlockPos pos, boolean dropBlock, @Nullable Entity entity,
                                                           int recursionLeft, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerLevel sl
                && com.abovethememe.core.conceptknife.BlockMechanicManager.hasFlag(sl, pos,
                com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_FLOW_CLONE)) {
            com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask(sl, pos);
            sl.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getBlockEntity", at = @At("RETURN"), cancellable = true)
    private void abovethememe$resolveVirtualBlockEntity(BlockPos pos, CallbackInfoReturnable<BlockEntity> cir) {
        if (cir.getReturnValue() == null) {
            BlockEntity portable = BlockUiGraftManager.getTickingPortableBe();
            if (portable != null && portable.getBlockPos().equals(pos)) {
                cir.setReturnValue(portable);
                return;
            }
            if (BlockUiGraftManager.hasAnyVirtualBe()) {
                Level self = (Level) (Object) this;
                if (self instanceof ServerLevel sl && !sl.getServer().isSameThread()) {
                    return;
                }
                BlockEntity vbe = BlockUiGraftManager.getVirtualBlockEntity(self, pos);
                if (vbe != null) {
                    cir.setReturnValue(vbe);
                }
            }
        }
    }

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("HEAD"), cancellable = true)
    private void abovethememe$guardVirtualTickSetBlock(BlockPos pos, BlockState newState, int flags, int recursionLeft,
                                                       CallbackInfoReturnable<Boolean> cir) {
        BlockPos ticking = BlockUiGraftManager.getTickingVirtualPos();
        if (ticking != null && ticking.equals(pos) && (Object) this instanceof ServerLevel sl) {
            BlockUiGraftManager.handleVirtualTickSetBlock(sl, pos, newState);
            cir.setReturnValue(false);
        }
    }
}
