package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockInstrumentPower;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Silence a severed instrument, including attacks, redstone and already queued note events. */
@Mixin(NoteBlock.class)
public abstract class NoteBlockMusicMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void abovethememe$noTune(BlockState state, Level level, BlockPos pos, Player player,
                                     InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (BlockInstrumentPower.severedInstrument(level, pos)) cir.setReturnValue(InteractionResult.PASS);
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void abovethememe$noStrike(BlockState state, Level level, BlockPos pos, Player player, CallbackInfo ci) {
        if (BlockInstrumentPower.severedInstrument(level, pos)) ci.cancel();
    }

    @Inject(method = "playNote", at = @At("HEAD"), cancellable = true)
    private void abovethememe$noNote(Entity source, BlockState state, Level level, BlockPos pos, CallbackInfo ci) {
        if (BlockInstrumentPower.muted(level, pos, state)) ci.cancel();
    }

    @Inject(method = "triggerEvent", at = @At("HEAD"), cancellable = true)
    private void abovethememe$noQueuedNote(BlockState state, Level level, BlockPos pos, int id, int data,
                                           CallbackInfoReturnable<Boolean> cir) {
        if (!BlockInstrumentPower.playing(level, pos, state) && BlockInstrumentPower.muted(level, pos, state)) {
            cir.setReturnValue(false);
        }
    }
}
