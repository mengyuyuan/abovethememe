package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.MachineDispenser;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DispenserBlock.class)
public abstract class SeveredDispenserMixin {
    @Inject(method = "neighborChanged", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severTrigger(BlockState state, Level level, BlockPos pos, Block other,
                                          BlockPos changed, boolean moving, CallbackInfo ci) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_UI)
                || level instanceof ServerLevel server && MachineDispenser.inCallback(server, pos)) ci.cancel();
    }

    // Also catch a shot scheduled in the four ticks immediately before extraction.
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severQueuedShot(BlockState state, ServerLevel level, BlockPos pos,
                                             RandomSource random, CallbackInfo ci) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_UI)) ci.cancel();
    }
}
