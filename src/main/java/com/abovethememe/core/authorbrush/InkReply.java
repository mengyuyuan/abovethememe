package com.abovethememe.core.authorbrush;

import com.abovethememe.network.PacketWireUtil;
import net.minecraft.network.FriendlyByteBuf;

/** A private, correlated brush reply. Inspection only sends the values for the open subject. */
public record InkReply(int serial, boolean accepted, String message, String words) {
    public static void encode(InkReply note, FriendlyByteBuf out) {
        out.writeVarInt(note.serial);
        out.writeBoolean(note.accepted);
        out.writeUtf(PacketWireUtil.clampUtf(note.message,256),256);
        out.writeUtf(PacketWireUtil.clampUtf(note.words,24576),24576);
    }

    public static InkReply decode(FriendlyByteBuf in) {
        return new InkReply(in.readVarInt(),in.readBoolean(),in.readUtf(256),in.readUtf(24576));
    }
}