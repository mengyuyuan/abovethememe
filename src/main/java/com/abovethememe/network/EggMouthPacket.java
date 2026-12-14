package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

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

    public static void handle(EggMouthPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.abovethememe.client.egg.EggMouth.accept(p)));
        ctx.get().setPacketHandled(true);
    }
}
