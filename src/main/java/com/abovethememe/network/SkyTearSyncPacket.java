package com.abovethememe.network;

import com.abovethememe.client.vfx.SkyTearRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SkyTearSyncPacket {
    private final double x;
    private final double y;
    private final double z;
    private final boolean sunMode;
    private final int durationTicks;

    public SkyTearSyncPacket(double x, double y, double z, boolean sunMode, int durationTicks) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.sunMode = sunMode;
        this.durationTicks = durationTicks;
    }

    public static void encode(SkyTearSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeBoolean(msg.sunMode);
        buf.writeInt(msg.durationTicks);
    }

    public static SkyTearSyncPacket decode(FriendlyByteBuf buf) {
        return new SkyTearSyncPacket(
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readBoolean(),
                buf.readInt()
        );
    }

    public static void handle(SkyTearSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                SkyTearRenderer.addTear(msg.x, msg.y, msg.z, msg.sunMode, msg.durationTicks)
        ));
        ctx.get().setPacketHandled(true);
    }
}
