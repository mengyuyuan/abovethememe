package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.ChunkPos;

@Mixin(PlayerChunkSender.class)
abstract class ChunkViewMixin {
    @Inject(method="sendChunk",at=@At("TAIL"))
    private static void oob$watch(ServerGamePacketListenerImpl client,ServerLevel level,LevelChunk chunk,CallbackInfo ci) {
        Platform.EVENT_BUS.post(new ChunkWatchEvent.Watch(client.player,chunk));
    }

    @Inject(method="dropChunk",at=@At("TAIL"))
    private void oob$leave(ServerPlayer player,ChunkPos pos,CallbackInfo ci) {
        Platform.EVENT_BUS.post(new ChunkWatchEvent.UnWatch(player,pos));
    }
}
