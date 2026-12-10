package com.abovethememe.network;

import com.abovethememe.core.conceptknife.WorldConceptSavedData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class SyncWorldConceptPacket {

    private final List<WorldConceptSavedData.ClientPortalPair> portals;
    private final List<WorldConceptSavedData.ClientTimeStopZone> timeStops;
    private final List<WorldConceptSavedData.ClientStormCloud> clouds;

    public SyncWorldConceptPacket(List<WorldConceptSavedData.ClientPortalPair> portals,
                                  List<WorldConceptSavedData.ClientTimeStopZone> timeStops,
                                  List<WorldConceptSavedData.ClientStormCloud> clouds) {
        this.portals = portals;
        this.timeStops = timeStops;
        this.clouds = clouds;
    }

    public static void encode(SyncWorldConceptPacket msg, FriendlyByteBuf buf) {
        int pCount = msg.portals == null ? 0 : Math.min(64, msg.portals.size());
        buf.writeVarInt(pCount);
        for (int i = 0; i < pCount; i++) {
            var p = msg.portals.get(i);
            buf.writeUtf(PacketWireUtil.clampUtf(p.dimA(), 256), 256);
            buf.writeLong(p.posA());
            buf.writeUtf(PacketWireUtil.clampUtf(p.dimB(), 256), 256);
            buf.writeLong(p.posB());
        }
        int tCount = msg.timeStops == null ? 0 : Math.min(32, msg.timeStops.size());
        buf.writeVarInt(tCount);
        for (int i = 0; i < tCount; i++) {
            var z = msg.timeStops.get(i);
            buf.writeUtf(PacketWireUtil.clampUtf(z.dim(), 256), 256);
            buf.writeDouble(z.x());
            buf.writeDouble(z.y());
            buf.writeDouble(z.z());
            buf.writeFloat(z.radius());
            buf.writeVarInt(z.remainingTicks());
        }
        int cCount = msg.clouds == null ? 0 : Math.min(64, msg.clouds.size());
        buf.writeVarInt(cCount);
        for (int i = 0; i < cCount; i++) {
            var c = msg.clouds.get(i);
            buf.writeUtf(PacketWireUtil.clampUtf(c.dim(), 256), 256);
            buf.writeLong(c.pos());
            buf.writeBoolean(c.thunder());
        }
    }

    public static SyncWorldConceptPacket decode(FriendlyByteBuf buf) {
        int pCount = Math.max(0, Math.min(64, buf.readVarInt()));
        List<WorldConceptSavedData.ClientPortalPair> portals = new ArrayList<>(pCount);
        for (int i = 0; i < pCount; i++) {
            portals.add(new WorldConceptSavedData.ClientPortalPair(
                    buf.readUtf(256), buf.readLong(), buf.readUtf(256), buf.readLong()));
        }
        int tCount = Math.max(0, Math.min(32, buf.readVarInt()));
        List<WorldConceptSavedData.ClientTimeStopZone> timeStops = new ArrayList<>(tCount);
        for (int i = 0; i < tCount; i++) {
            timeStops.add(new WorldConceptSavedData.ClientTimeStopZone(
                    buf.readUtf(256), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readFloat(), buf.readVarInt()));
        }
        int cCount = Math.max(0, Math.min(64, buf.readVarInt()));
        List<WorldConceptSavedData.ClientStormCloud> clouds = new ArrayList<>(cCount);
        for (int i = 0; i < cCount; i++) {
            clouds.add(new WorldConceptSavedData.ClientStormCloud(
                    buf.readUtf(256), buf.readLong(), buf.readBoolean()));
        }
        return new SyncWorldConceptPacket(portals, timeStops, clouds);
    }

    public static void handle(SyncWorldConceptPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                WorldConceptSavedData.updateClientSnapshot(msg.portals, msg.timeStops, msg.clouds)));
        ctx.get().setPacketHandled(true);
    }
}
