package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;
import com.abovethememe.core.egg.EggBond;

/** The client can never specify a remote camera, world, receiving player or arbitrary coordinates. */
public record EggAction(int session, int action, int target, String text) {
    public static final int VIEW = 1, TAP = 2, SAY = 3, RELEASE = 4, SHARE_UI = 5,
            BEGIN = 6, GIVE = 7, TRACE = 8, CANCEL = 9, SEVER = 10, RECEIVED = 11, SET_WATCH_ONLY = 12, TOGGLE_PRESET = 13;
    public static void encode(EggAction p, FriendlyByteBuf out) {
        out.writeInt(p.session);
        out.writeByte(p.action);
        out.writeInt(p.target);
        out.writeUtf(p.text, 96);
    }

    public static EggAction decode(FriendlyByteBuf in) {
        return new EggAction(in.readInt(), in.readUnsignedByte(), in.readInt(), in.readUtf(96));
    }

    public static void handle(EggAction p, Supplier<NetworkEvent.Context> ctx) {
        var player = ctx.get().getSender();
        if (player != null) ctx.get().enqueueWork(() -> EggBond.act(player, p));
        ctx.get().setPacketHandled(true);
    }
}
