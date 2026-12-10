package com.abovethememe.network;

import com.abovethememe.client.ClientHooks;
import com.abovethememe.core.conceptknife.SharedDesktopRoomManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

public class DesktopPeerSyncPacket {
    private static final UUID EMPTY_UUID = new UUID(0L, 0L);

    private final UUID peerUuid;
    private final String peerName;
    private final boolean leaving;
    private final float nx;
    private final float ny;
    private final float nvx;
    private final float nvy;
    private final boolean facingRight;
    private final boolean flying;
    private final float slashProgress;

    public DesktopPeerSyncPacket(UUID peerUuid, String peerName, boolean leaving,
                                 float nx, float ny, float nvx, float nvy,
                                 boolean facingRight, boolean flying, float slashProgress) {
        this.peerUuid = peerUuid == null ? EMPTY_UUID : peerUuid;
        this.peerName = peerName == null ? "" : peerName;
        this.leaving = leaving;
        this.nx = nx;
        this.ny = ny;
        this.nvx = nvx;
        this.nvy = nvy;
        this.facingRight = facingRight;
        this.flying = flying;
        this.slashProgress = slashProgress;
    }

    public UUID peerUuid() { return peerUuid; }
    public String peerName() { return peerName; }
    public boolean leaving() { return leaving; }
    public float nx() { return nx; }
    public float ny() { return ny; }
    public float nvx() { return nvx; }
    public float nvy() { return nvy; }
    public boolean facingRight() { return facingRight; }
    public boolean flying() { return flying; }
    public float slashProgress() { return slashProgress; }

    public static void encode(DesktopPeerSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.peerUuid);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.peerName, 64), 64);
        buf.writeBoolean(msg.leaving);
        buf.writeFloat(msg.nx);
        buf.writeFloat(msg.ny);
        buf.writeFloat(msg.nvx);
        buf.writeFloat(msg.nvy);
        buf.writeBoolean(msg.facingRight);
        buf.writeBoolean(msg.flying);
        buf.writeFloat(msg.slashProgress);
    }

    private static float sanitizeFloat(float raw, float min, float max, float fallback) {
        return Float.isFinite(raw) ? Mth.clamp(raw, min, max) : fallback;
    }

    public static DesktopPeerSyncPacket decode(FriendlyByteBuf buf) {
        return new DesktopPeerSyncPacket(
                buf.readUUID(),
                buf.readUtf(64),
                buf.readBoolean(),
                sanitizeFloat(buf.readFloat(), -0.25f, 1.25f, 0.5f),
                sanitizeFloat(buf.readFloat(), -0.25f, 1.25f, 0.8f),
                sanitizeFloat(buf.readFloat(), -1.0f, 1.0f, 0.0f),
                sanitizeFloat(buf.readFloat(), -1.0f, 1.0f, 0.0f),
                buf.readBoolean(),
                buf.readBoolean(),
                sanitizeFloat(buf.readFloat(), 0.0f, 1.0f, 0.0f)
        );
    }

    public static void handle(DesktopPeerSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_SERVER) {
                ServerPlayer sender = ctx.get().getSender();
                if (sender != null) {
                    DesktopPeerSyncPacket authoritative = new DesktopPeerSyncPacket(
                            sender.getUUID(),
                            sender.getName().getString(),
                            msg.leaving,
                            msg.nx, msg.ny, msg.nvx, msg.nvy,
                            msg.facingRight, msg.flying, msg.slashProgress
                    );
                    SharedDesktopRoomManager.relayPeerState(sender, authoritative);
                }
            } else {
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                        ClientHooks.syncRemoteDesktopPeer(msg)
                );
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
