package com.abovethememe.network;

import com.abovethememe.core.dayun.FoldBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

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
    public static void handle(FoldBridgePacket message,Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(()-> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->
                com.abovethememe.client.dayun.FoldBridgeRenderer.accept(message)));
        ctx.get().setPacketHandled(true);
    }

    /** The client reports only a click. The server owns both raycasts and the eight-tick alignment. */
    public record Mark() {
        public static void encode(Mark message,FriendlyByteBuf buf) {}
        public static Mark decode(FriendlyByteBuf buf) { return new Mark(); }
        public static void handle(Mark message,Supplier<NetworkEvent.Context> ctx) {
            var sender=ctx.get().getSender();
            if (sender!=null) ctx.get().enqueueWork(()->FoldBridge.mark(sender));
            ctx.get().setPacketHandled(true);
        }
    }
}
