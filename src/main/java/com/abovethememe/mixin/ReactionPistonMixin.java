package com.abovethememe.mixin;

import com.abovethememe.block.MinedEntityBlock;
import com.abovethememe.core.conceptknife.MovingBody;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PistonBaseBlock.class)
public abstract class ReactionPistonMixin {
    // An ordinary resolver rejects block entities before Forge fires its piston pre-event.
    // Only queue an event here. No world edits until vanilla rechecked power and Forge accepted it.
    @Inject(method = "checkIfExtend", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/piston/PistonStructureResolver;resolve()Z"), cancellable = true)
    private void abovethememe$queueBody(Level world, BlockPos base, BlockState state, CallbackInfo ci) {
        if (!(world instanceof ServerLevel level)) return;
        Direction dir = state.getValue(PistonBaseBlock.FACING);
        BlockPos front = base.relative(dir);
        if (level.getBlockState(front).getBlock() instanceof MinedEntityBlock && MovingBody.canPush(level, front, dir)) {
            level.blockEvent(base, state.getBlock(), PistonBaseBlock.TRIGGER_EXTEND, dir.get3DDataValue());
            ci.cancel();
        }
    }

    @Inject(method = "moveBlocks", at = @At("HEAD"), cancellable = true)
    private void abovethememe$pushBody(Level world, BlockPos base, Direction dir, boolean extending,
                                       CallbackInfoReturnable<Boolean> cir) {
        if (extending && world instanceof ServerLevel level) {
            BlockPos front = base.relative(dir);
            if (level.getBlockState(front).getBlock() instanceof MinedEntityBlock
                    && !MovingBody.move(level, front, dir, true)) cir.setReturnValue(false);
        }
    }

    @Inject(method = "triggerEvent", at = @At("RETURN"))
    private void abovethememe$pullBody(BlockState state, Level world, BlockPos base, int action, int data,
                                       CallbackInfoReturnable<Boolean> cir) {
        if (world instanceof ServerLevel level && action == PistonBaseBlock.TRIGGER_CONTRACT
                && state.is(Blocks.STICKY_PISTON) && cir.getReturnValue()) {
            Direction dir = state.getValue(PistonBaseBlock.FACING);
            BlockPos from = base.relative(dir, 2);
            if (level.getBlockState(from).getBlock() instanceof MinedEntityBlock)
                MovingBody.move(level, from, dir.getOpposite(), true);
        }
    }
}
