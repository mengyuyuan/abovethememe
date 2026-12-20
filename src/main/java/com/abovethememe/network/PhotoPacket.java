package com.abovethememe.network;

import com.abovethememe.photo.PhotoActions;
import com.abovethememe.photo.Viewer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.nbt.CompoundTag;
import java.util.function.Supplier;
import net.minecraftforge.network.NetworkEvent;

public record PhotoPacket(String op, CompoundTag data) {
    public static void write(PhotoPacket p, FriendlyByteBuf b) {
        b.writeUtf(p.op, 24);
        b.writeNbt(p.data);
    }
    public static PhotoPacket read(FriendlyByteBuf b) {
        String op = b.readUtf(24);
        CompoundTag tag = b.readNbt();
        return new PhotoPacket(op, tag == null ? new CompoundTag() : tag);
    }
    public static void handle(PhotoPacket p, Supplier<NetworkEvent.Context> ctx) {
        var c = ctx.get();
        var sender = c.getSender();
        if (sender != null) c.enqueueWork(() -> PhotoActions.request(sender, p.op, p.data));
        else if (c.getDirection() == net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT)
            c.enqueueWork(() -> ClientHandler.receive(p));
        c.setPacketHandled(true);
    }

    private static final class ClientHandler {
        static void receive(PhotoPacket p) {
            Viewer.receive(p.op, p.data);
        }
    }
}
