package com.abovethememe.network;

import com.abovethememe.port.*;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import java.util.function.Supplier;

/** A transient release. Persistent host layers ride on chunk and block sync instead. */
public record AmbientPulsePacket(ResourceLocation dimension, BlockPos pos, int state,int entityId) {
    public static void encode(AmbientPulsePacket msg, FriendlyByteBuf buf) {
        buf.writeResourceLocation(msg.dimension);
        buf.writeBlockPos(msg.pos);
        buf.writeVarInt(msg.state);
        buf.writeVarInt(msg.entityId);
    }
    public static AmbientPulsePacket decode(FriendlyByteBuf buf) {
        return new AmbientPulsePacket(buf.readResourceLocation(), buf.readBlockPos(),buf.readVarInt(),buf.readVarInt());
    }
    public static void handle(AmbientPulsePacket msg, Supplier<Channel.Context> ctx) {
        ctx.get().enqueueWork(() -> Port.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.abovethememe.client.vfx.NativeBlockDisplay.pulse(msg)));

    }
}
