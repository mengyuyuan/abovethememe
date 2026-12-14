package com.abovethememe.network;

import com.abovethememe.port.*;

import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.api.distmarker.Dist;

import java.util.UUID;
import java.util.function.Supplier;

/** Tracking clients see only a shell at the lips. No partner identity is sent. */
public record EggMouthPacket(int entityId, UUID uuid, boolean held) {
    public static void encode(EggMouthPacket p,FriendlyByteBuf out) {
        out.writeVarInt(p.entityId);
        out.writeUUID(p.uuid);
        out.writeBoolean(p.held);
    }

    public static EggMouthPacket decode(FriendlyByteBuf in) {
        return new EggMouthPacket(in.readVarInt(),in.readUUID(),in.readBoolean());
    }

    public static void handle(EggMouthPacket p, Supplier<Channel.Context> ctx) {
        ctx.get().enqueueWork(() -> Port.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.abovethememe.client.egg.EggMouth.accept(p)));

    }
}
