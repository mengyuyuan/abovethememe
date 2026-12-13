package com.abovethememe.network;

import com.abovethememe.port.*;

import com.abovethememe.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.api.distmarker.Dist;

import java.util.function.Supplier;

public class RealityBreakPacket {
    private final boolean desktopSplitStage;

    public RealityBreakPacket(boolean desktopSplitStage) {
        this.desktopSplitStage = desktopSplitStage;
    }

    public static void encode(RealityBreakPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.desktopSplitStage);
    }

    public static RealityBreakPacket decode(FriendlyByteBuf buf) {
        return new RealityBreakPacket(buf.readBoolean());
    }

    public static void handle(RealityBreakPacket msg, Supplier<Channel.Context> ctx) {
        ctx.get().enqueueWork(() -> Port.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHooks.triggerRealityBreak(msg.desktopSplitStage)
        ));

    }
}
