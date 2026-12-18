package com.abovethememe.network;

import com.abovethememe.yulong.Xiaoshi;
import com.abovethememe.client.yulong.XiaoshiClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.nbt.CompoundTag;
import java.util.function.Supplier;
import net.minecraftforge.network.NetworkEvent;

public final class XiaoshiPacket {
    private XiaoshiPacket() {}

    // Clients can page the briefing, request a fix or hide guidance. Mission evidence is server-only.
    public record Call(int action) {
        public static void write(Call p, FriendlyByteBuf b) { b.writeByte(p.action); }
        public static Call read(FriendlyByteBuf b) { return new Call(b.readUnsignedByte()); }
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
        if (player != null) c.enqueueWork(() -> Xiaoshi.call(player, call.action()));
        c.setPacketHandled(true);
    }

    public static void receive(Reply reply, Supplier<NetworkEvent.Context> ctx) {
        var c = ctx.get();
        if (c.getDirection() == net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT)
            c.enqueueWork(() -> XiaoshiClient.receive(reply.data()));
        c.setPacketHandled(true);
    }
}
