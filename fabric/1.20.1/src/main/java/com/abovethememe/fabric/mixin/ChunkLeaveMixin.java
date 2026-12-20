package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

@Mixin(ServerPlayer.class)
abstract class ChunkLeaveMixin {
    @Inject(method="untrackChunk",at=@At("TAIL"))
    private void oob$unwatch(ChunkPos pos,CallbackInfo ci) {
        Platform.EVENT_BUS.post(new ChunkWatchEvent.UnWatch((ServerPlayer)(Object)this,pos));
    }
}
