package com.abovethememe.network;

import com.abovethememe.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

public class DesktopRoomPresencePacket {
    private static final UUID EMPTY_UUID = new UUID(0L, 0L);

    private final UUID hostUuid;
    private final int remoteVisitorCount;
    private final String hostName;
    private final boolean hostSnapshotActive;
    private final String lastVisitorName;

    public DesktopRoomPresencePacket(UUID hostUuid, int remoteVisitorCount, String hostName, boolean hostSnapshotActive) {
        this(hostUuid, remoteVisitorCount, hostName, hostSnapshotActive, "");
    }

    public DesktopRoomPresencePacket(UUID hostUuid, int remoteVisitorCount, String hostName,
                                     boolean hostSnapshotActive, String lastVisitorName) {
        this.hostUuid = hostUuid == null ? EMPTY_UUID : hostUuid;
        this.remoteVisitorCount = remoteVisitorCount;
        this.hostName = hostName == null ? "" : hostName;
        this.hostSnapshotActive = hostSnapshotActive;
        this.lastVisitorName = lastVisitorName == null ? "" : lastVisitorName;
    }

    public static void encode(DesktopRoomPresencePacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.hostUuid);
        buf.writeVarInt(msg.remoteVisitorCount);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.hostName, 64), 64);
        buf.writeBoolean(msg.hostSnapshotActive);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.lastVisitorName, 64), 64);
    }

    public static DesktopRoomPresencePacket decode(FriendlyByteBuf buf) {
        return new DesktopRoomPresencePacket(
                buf.readUUID(),
                buf.readVarInt(),
                buf.readUtf(64),
                buf.readBoolean(),
                buf.readUtf(64)
        );
    }

    public static void handle(DesktopRoomPresencePacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHooks.syncDesktopRoomPresence(msg.hostUuid, msg.remoteVisitorCount, msg.hostName,
                        msg.hostSnapshotActive, msg.lastVisitorName)
        ));
        ctx.get().setPacketHandled(true);
    }
}
