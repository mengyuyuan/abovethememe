package com.abovethememe.network;

import com.abovethememe.port.*;

import com.abovethememe.client.ClientHooks;
import com.abovethememe.core.conceptknife.SharedDesktopRoomManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;

import java.util.function.Supplier;

public class DesktopSnapshotChunkPacket {
    public static final int MAX_CHUNK_BYTES = 16384;
    public static final int MAX_CHUNKS = 16;

    private final int frameId;
    private final int chunkIndex;
    private final int totalChunks;
    private final byte[] data;

    public DesktopSnapshotChunkPacket(int frameId, int chunkIndex, int totalChunks, byte[] data) {
        this.frameId = frameId;
        this.chunkIndex = chunkIndex;
        this.totalChunks = totalChunks;
        this.data = data == null ? new byte[0] : data;
    }

    public int frameId() { return frameId; }
    public int chunkIndex() { return chunkIndex; }
    public int totalChunks() { return totalChunks; }
    public byte[] data() { return data; }

    public static void encode(DesktopSnapshotChunkPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.frameId);
        buf.writeVarInt(msg.chunkIndex);
        buf.writeVarInt(msg.totalChunks);
        byte[] clamped = msg.data.length <= MAX_CHUNK_BYTES
                ? msg.data
                : java.util.Arrays.copyOf(msg.data, MAX_CHUNK_BYTES);
        buf.writeByteArray(clamped);
    }

    public static DesktopSnapshotChunkPacket decode(FriendlyByteBuf buf) {
        return new DesktopSnapshotChunkPacket(
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readByteArray(MAX_CHUNK_BYTES)
        );
    }

    public static void handle(DesktopSnapshotChunkPacket msg, Supplier<Channel.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            if (ctx.get().getDirection() == Channel.PLAY_TO_SERVER) {
                ServerPlayer sender = ctx.get().getSender();
                if (sender != null) {
                    SharedDesktopRoomManager.relaySnapshotChunk(sender, msg);
                }
            } else {
                Port.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                        ClientHooks.receiveRemoteDesktopSnapshotChunk(msg)
                );
            }
        });

    }
}
