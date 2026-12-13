package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import com.abovethememe.port.Channel;
import java.util.function.Supplier;
import net.neoforged.api.distmarker.Dist;
import com.abovethememe.port.Port;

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

    public static void handle(GateState p, Supplier<Channel.Context> ctx) {
        ctx.get().enqueueWork(() -> Port.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.abovethememe.client.slice.GateRenderer.receive(p)));
    }
}
