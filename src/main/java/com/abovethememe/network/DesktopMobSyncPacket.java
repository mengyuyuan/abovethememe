package com.abovethememe.network;

import com.abovethememe.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class DesktopMobSyncPacket {
    private final int entityId;

    public DesktopMobSyncPacket(int entityId) {
        this.entityId = entityId;
    }

    public static void encode(DesktopMobSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.entityId);
    }

    public static DesktopMobSyncPacket decode(FriendlyByteBuf buf) {
        return new DesktopMobSyncPacket(buf.readVarInt());
    }

    public static void handle(DesktopMobSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHooks.spawnDesktopMob(msg.entityId)
        ));
        ctx.get().setPacketHandled(true);
    }
}
