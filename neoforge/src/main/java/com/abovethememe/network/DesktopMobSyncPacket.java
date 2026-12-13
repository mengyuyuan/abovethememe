package com.abovethememe.network;

import com.abovethememe.port.*;

import com.abovethememe.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.api.distmarker.Dist;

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

    public static void handle(DesktopMobSyncPacket msg, Supplier<Channel.Context> ctx) {
        ctx.get().enqueueWork(() -> Port.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHooks.spawnDesktopMob(msg.entityId)
        ));

    }
}
