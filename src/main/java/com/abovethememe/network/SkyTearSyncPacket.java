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
    private final String dimId;

    public SkyTearSyncPacket(double x, double y, double z, boolean sunMode, int durationTicks) {
        this(x, y, z, sunMode, durationTicks, "");
    }

    public SkyTearSyncPacket(double x, double y, double z, boolean sunMode, int durationTicks, String dimId) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.sunMode = sunMode;
        this.durationTicks = durationTicks;
        this.dimId = dimId == null ? "" : dimId;
    }

    public static void encode(SkyTearSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeBoolean(msg.sunMode);
        buf.writeInt(msg.durationTicks);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.dimId, 128), 128);
    }

    public static SkyTearSyncPacket decode(FriendlyByteBuf buf) {
        return new SkyTearSyncPacket(
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readBoolean(),
                buf.readInt(),
                buf.readUtf(128)
        );
    }

    public static void handle(SkyTearSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                SkyTearRenderer.addTear(msg.x, msg.y, msg.z, msg.sunMode, msg.durationTicks, msg.dimId)
        ));
        ctx.get().setPacketHandled(true);
    }
}
