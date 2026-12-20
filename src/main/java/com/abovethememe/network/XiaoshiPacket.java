package com.abovethememe.network;

import com.abovethememe.yulong.Xiaoshi;
import com.abovethememe.yulong.FieldLog;
import com.abovethememe.client.yulong.XiaoshiClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.nbt.CompoundTag;
import java.util.function.Supplier;
import net.minecraftforge.network.NetworkEvent;

public final class XiaoshiPacket {
    private XiaoshiPacket() {}

    // Dispatch remains one byte. Archive reads/writes have an explicit bounded payload.
    public record Call(int action,String topic,String note) {
        public Call(int action) { this(action,"",""); }

        public static void write(Call p,FriendlyByteBuf b) {
            b.writeByte(p.action);
            if (FieldLog.archive(p.action))
                b.writeUtf(p.topic,40);
            if (p.action==FieldLog.WRITE || p.action==FieldLog.PIN)
                b.writeUtf(p.note,FieldLog.NOTE_LENGTH);
        }

        public static Call read(FriendlyByteBuf b) {
            int action=b.readUnsignedByte();
            if (FieldLog.archive(action)) {
                String id=b.readUtf(40);
                return new Call(action,id,action!=FieldLog.READ ?
                        b.readUtf(FieldLog.NOTE_LENGTH) : "");
            }
            return new Call(action);
        }
    }

    public record Reply(CompoundTag data) {
        public static void write(Reply p, FriendlyByteBuf b) { b.writeNbt(p.data); }
        public static Reply read(FriendlyByteBuf b) {
            var n = b.readNbt();
            return new Reply(n == null ? new CompoundTag() : n);
        }
    }

    public static void request(Call call, Supplier<NetworkEvent.Context> ctx) {
        var c = ctx.get();
        var player = c.getSender();
        if (player != null) c.enqueueWork(() -> {
            if (FieldLog.archive(call.action()))
                FieldLog.request(player,call);
            else Xiaoshi.call(player,call.action());
        });
        c.setPacketHandled(true);
    }

    public static void receive(Reply reply, Supplier<NetworkEvent.Context> ctx) {
        var c = ctx.get();
        if (c.getDirection() == net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT)
            c.enqueueWork(() -> ClientHandler.receive(reply));
        c.setPacketHandled(true);
    }

    private static final class ClientHandler {
        static void receive(Reply reply) {
            XiaoshiClient.receive(reply.data());
        }
    }
}
