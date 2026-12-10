package com.abovethememe.network;

import com.abovethememe.client.shader.OceanSubmergePostPass;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Drives the client's seamless zero-loading-screen ocean dimension plunge/return FBO post-shader state machine.
 */
public record WaterDimensionTransitionPacket(int state, int durationTicks) {

    public static final int STATE_CLEAR = 0;
    public static final int STATE_BEGIN_PLUNGE = 1;
    public static final int STATE_DIM_READY = 2;
    public static final int STATE_BEGIN_RETURN = 3;
    public static final int STATE_RETURN_READY = 4;

    public static void encode(WaterDimensionTransitionPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.state);
        buf.writeVarInt(msg.durationTicks);
    }

    public static WaterDimensionTransitionPacket decode(FriendlyByteBuf buf) {
        return new WaterDimensionTransitionPacket(buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(WaterDimensionTransitionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> OceanSubmergePostPass.handlePacket(msg)));
        ctx.get().setPacketHandled(true);
    }
}
