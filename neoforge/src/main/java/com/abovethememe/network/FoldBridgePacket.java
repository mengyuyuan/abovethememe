package com.abovethememe.network;

import com.abovethememe.port.*;

import com.abovethememe.core.dayun.FoldBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.api.distmarker.Dist;

import java.util.function.Supplier;

public record FoldBridgePacket(int ownerId, BlockPos a, BlockPos b, int phase, int ticks) {
    public static void encode(FoldBridgePacket message,FriendlyByteBuf buf) {
        buf.writeVarInt(message.ownerId);
        buf.writeBlockPos(message.a);
        buf.writeBlockPos(message.b);
        buf.writeByte(message.phase);
        buf.writeShort(message.ticks);
    }
    public static FoldBridgePacket decode(FriendlyByteBuf buf) {
        return new FoldBridgePacket(buf.readVarInt(),buf.readBlockPos(),buf.readBlockPos(),
                buf.readUnsignedByte(),buf.readShort());
    }
    public static void handle(FoldBridgePacket message,Supplier<Channel.Context> ctx) {
        ctx.get().enqueueWork(()-> Port.unsafeRunWhenOn(Dist.CLIENT,()->()->
                com.abovethememe.client.dayun.FoldBridgeRenderer.accept(message)));

    }

    /** The client reports only a click. The server owns both raycasts and the eight-tick alignment. */
    public record Mark() {
        public static void encode(Mark message,FriendlyByteBuf buf) {}
        public static Mark decode(FriendlyByteBuf buf) { return new Mark(); }
        public static void handle(Mark message,Supplier<Channel.Context> ctx) {
            var sender=ctx.get().getSender();
            if (sender!=null) ctx.get().enqueueWork(()->FoldBridge.mark(sender));

        }
    }
}
