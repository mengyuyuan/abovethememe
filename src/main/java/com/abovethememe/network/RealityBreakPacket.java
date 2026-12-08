package com.abovethememe.network;

import com.abovethememe.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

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

    public static void handle(RealityBreakPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHooks.triggerRealityBreak(msg.desktopSplitStage)
        ));
        ctx.get().setPacketHandled(true);
    }
}
