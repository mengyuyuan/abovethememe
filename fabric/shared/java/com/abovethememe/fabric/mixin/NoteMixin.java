package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.Entity;

@Mixin(NoteBlock.class)
abstract class NoteMixin {
    @Inject(method="playNote",at=@At("HEAD"),cancellable=true)
    private void oob$note(Entity player,BlockState state,Level level,BlockPos pos,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new NoteBlockEvent.Play(level,pos))) ci.cancel();
    }
}
