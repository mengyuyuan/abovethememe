package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import org.apache.commons.lang3.mutable.MutableObject;

@Mixin(ChunkMap.class)
abstract class ChunkViewMixin {
    @Inject(method="playerLoadedChunk",at=@At("RETURN"))
    private void oob$load(ServerPlayer player,MutableObject<?> packet,LevelChunk chunk,CallbackInfo ci) {
        Platform.EVENT_BUS.post(new ChunkWatchEvent.Watch(player,chunk));
    }
}
