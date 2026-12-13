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
    @Override public void abovethememe$stopRecord() {
        var box=(JukeboxBlockEntity)(Object)this;
        if (box.getLevel()!=null && box.getSongPlayer().isPlaying())
            box.getSongPlayer().stop(box.getLevel(),box.getBlockState());
    }

    @Inject(method="onSongChanged",at=@At("HEAD"),cancellable=true)
    private void abovethememe$changed(CallbackInfo ci) {
        var box=(JukeboxBlockEntity)(Object)this;
        if (BlockJukeboxPower.detached(box)) { ci.cancel(); return; }
        if (!box.getSongPlayer().isPlaying() || box.getLevel()==null) return;
        if (BlockJukeboxPower.muted(box)) {
            abovethememe$stopRecord();
            ci.cancel();
        } else BlockJukeboxPower.physicalStart(box.getLevel(),box.getBlockPos());
    }

    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private static void abovethememe$restored(Level level, BlockPos pos, BlockState state,
            JukeboxBlockEntity box,CallbackInfo ci) {
        if(box.getSongPlayer().isPlaying() && BlockJukeboxPower.muted(box)) {
            ((BlockJukeboxPower.Stop)box).abovethememe$stopRecord();
            ci.cancel();
        }
    }
}
