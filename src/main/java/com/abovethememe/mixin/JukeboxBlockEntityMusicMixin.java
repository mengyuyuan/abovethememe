package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockJukeboxPower;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(JukeboxBlockEntity.class)
public abstract class JukeboxBlockEntityMusicMixin implements BlockJukeboxPower.Stop {
    @Shadow private boolean isPlaying;
    @Shadow private void stopPlaying() { throw new AssertionError(); }

    @Override public void abovethememe$stopRecord() {
        if (isPlaying) stopPlaying();
    }

    @Inject(method = "startPlaying", at = @At("HEAD"), cancellable = true)
    private void abovethememe$checkRecord(CallbackInfo ci) {
        var box = (JukeboxBlockEntity) (Object) this;
        if (BlockJukeboxPower.detached(box) || box.getLevel() == null) return;
        if (BlockJukeboxPower.muted(box)) {
            // Insertion has already stored the real disc. It remains accessible to hands and hoppers.
            if (isPlaying) stopPlaying();
            else box.setChanged();
            ci.cancel();
        } else {
            BlockJukeboxPower.physicalStart(box.getLevel(), box.getBlockPos());
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void abovethememe$checkRestoredRecord(Level level, BlockPos pos, BlockState state, CallbackInfo ci) {
        if (isPlaying && BlockJukeboxPower.muted((JukeboxBlockEntity) (Object) this)) {
            stopPlaying();
            ci.cancel();
        }
    }

    @Inject(method = "stopPlaying", at = @At("HEAD"), cancellable = true)
    private void abovethememe$quietEject(CallbackInfo ci) {
        var box = (JukeboxBlockEntity) (Object) this;
        if (!isPlaying && BlockJukeboxPower.muted(box)) {
            // Do not send a second stop for ejection. A new graft can be playing at this position.
            box.setChanged();
            ci.cancel();
        }
    }

    @WrapOperation(method = {"startPlaying", "stopPlaying"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;updateNeighborsAt(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;)V"))
    private void abovethememe$physicalUpdatesOnly(Level level, BlockPos pos, Block block, Operation<Void> original) {
        if (!BlockJukeboxPower.detached((JukeboxBlockEntity) (Object) this)) original.call(level, pos, block);
    }
}
