package com.abovethememe.mixin.client;

import com.abovethememe.photo.PhotoWindow;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientChunkCache.class)
abstract class PhotoChunkViewMixin {
    @ModifyReturnValue(method="getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/LevelChunk;",
            at=@At("RETURN"))
    private LevelChunk above$photoView(LevelChunk local,int x,int z,ChunkStatus status,boolean required) {
        var column=PhotoWindow.get((ClientChunkCache)(Object)this,x,z);
        return column==null?local:column;
    }
    @Inject(method="replaceWithPacketData",at=@At("HEAD"),cancellable=true)
    private void above$photoColumn(int x,int z,FriendlyByteBuf buffer,CompoundTag data,
            Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> blocks,CallbackInfoReturnable<LevelChunk> info) {
        var column=PhotoWindow.accept((ClientChunkCache)(Object)this,x,z,buffer,data,blocks);
        if (column!=null) info.setReturnValue(column);
    }
}
