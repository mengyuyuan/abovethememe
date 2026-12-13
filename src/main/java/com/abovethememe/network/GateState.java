package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import java.util.UUID;

public record GateState(int entityId, UUID player, int kind) {
    public static void encode(GateState state, FriendlyByteBuf out) {
        out.writeVarInt(state.entityId);
        out.writeUUID(state.player);
        out.writeByte(state.kind);
    }

    public static GateState decode(FriendlyByteBuf in) {
        return new GateState(in.readVarInt(),in.readUUID(),in.readUnsignedByte());
    }

    public static void handle(GateState p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.abovethememe.client.slice.GateRenderer.receive(p)));
        ctx.get().setPacketHandled(true);
    }
}
