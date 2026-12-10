package com.abovethememe.network;

import com.abovethememe.client.ClientHooks;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

public class DesktopWalkStatePacket {
    private static final UUID EMPTY_UUID = new UUID(0L, 0L);

    private final boolean active;
    private final int durationTicks;
    private final UUID hostUuid;
    private final String hostName;
    private final boolean visitingRemote;

    public DesktopWalkStatePacket(boolean active, int durationTicks) {
        this(active, durationTicks, EMPTY_UUID, "", false);
    }

    public DesktopWalkStatePacket(boolean active, int durationTicks, UUID hostUuid, String hostName, boolean visitingRemote) {
        this.active = active;
        this.durationTicks = durationTicks;
        this.hostUuid = hostUuid == null ? EMPTY_UUID : hostUuid;
        this.hostName = hostName == null ? "" : hostName;
        this.visitingRemote = visitingRemote;
    }

    public static void encode(DesktopWalkStatePacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.active);
        buf.writeVarInt(msg.durationTicks);
        buf.writeUUID(msg.hostUuid);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.hostName, 64), 64);
        buf.writeBoolean(msg.visitingRemote);
    }

    public static DesktopWalkStatePacket decode(FriendlyByteBuf buf) {
        return new DesktopWalkStatePacket(
                buf.readBoolean(),
                buf.readVarInt(),
                buf.readUUID(),
                buf.readUtf(64),
                buf.readBoolean()
        );
    }

    public static void handle(DesktopWalkStatePacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_SERVER) {
                ServerPlayer player = ctx.get().getSender();
                if (player != null) {
                    ConceptKnifeDispatcher.setDesktopWalkState(player, msg.active);
                }
            } else {
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                        ClientHooks.syncDesktopWalk(msg.active, msg.durationTicks, msg.hostUuid, msg.hostName, msg.visitingRemote)
                );
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
