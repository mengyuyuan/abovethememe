package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;
import com.abovethememe.core.egg.EggBond;
import com.abovethememe.core.egg.EggPhoto;

public record EggUpload(int session, int serial, boolean menu, int total, int offset, byte[] part) {
    public static void send(EggPhoto photo, int serial) {
        byte[] data = photo.bytes();
        for (int pos=0;pos<data.length;pos+=EggPhoto.CHUNK) {
            byte[] chunk = java.util.Arrays.copyOfRange(data,pos,Math.min(pos+EggPhoto.CHUNK,data.length));
            ModNetwork.sendToServer(new EggUpload(photo.session(),serial,photo.menu(),data.length,pos,chunk));
        }
    }

    public static void encode(EggUpload p, FriendlyByteBuf out) {
        out.writeInt(p.session).writeInt(p.serial).writeBoolean(p.menu).writeInt(p.total).writeInt(p.offset);
        out.writeByteArray(p.part);
    }

    public static EggUpload decode(FriendlyByteBuf in) {
        return new EggUpload(in.readInt(),in.readInt(),in.readBoolean(),in.readInt(),in.readInt(),in.readByteArray(EggPhoto.CHUNK));
    }

    public static void handle(EggUpload p, Supplier<NetworkEvent.Context> ctx) {
        var player = ctx.get().getSender();
        if (player != null) ctx.get().enqueueWork(() -> EggBond.relay(player,p));
        ctx.get().setPacketHandled(true);
    }
}
