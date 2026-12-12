package com.abovethememe.network;

import com.abovethememe.client.ClientHooks;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncDayunTrailPacket {
    private final float x;
    private final float y;
    private final float z;
    private final int face3d;
    private final float yaw;
    private final boolean clearAll;

    public SyncDayunTrailPacket(float x, float y, float z, int face3d, float yaw, boolean clearAll) {
        this.x = Float.isFinite(x) ? x : 0.0f;
        this.y = Float.isFinite(y) ? y : 0.0f;
        this.z = Float.isFinite(z) ? z : 0.0f;
        this.face3d = Math.max(0, Math.min(5, face3d));
        this.yaw = Float.isFinite(yaw) ? yaw : 0.0f;
        this.clearAll = clearAll;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    public float z() {
        return z;
    }

    public Direction face() {
        return Direction.from3DDataValue(face3d);
    }

    public float yaw() {
        return yaw;
    }

    public boolean clearAll() {
        return clearAll;
    }

    public static void encode(SyncDayunTrailPacket msg, FriendlyByteBuf buf) {
        buf.writeFloat(msg.x);
        buf.writeFloat(msg.y);
        buf.writeFloat(msg.z);
        buf.writeByte(msg.face3d);
        buf.writeFloat(msg.yaw);
        buf.writeBoolean(msg.clearAll);
    }

    public static SyncDayunTrailPacket decode(FriendlyByteBuf buf) {
        return new SyncDayunTrailPacket(
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readByte(),
                buf.readFloat(),
                buf.readBoolean()
        );
    }

    public static void handle(SyncDayunTrailPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHooks.syncDayunTrail(msg)
        ));
        ctx.get().setPacketHandled(true);
    }
}
