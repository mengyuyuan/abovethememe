package com.abovethememe.network;

import com.abovethememe.port.*;

import com.abovethememe.client.ClientHooks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.api.distmarker.Dist;

import java.util.function.Supplier;

public class SyncBitterMelancholyPacket {
    private final int entityId;
    private final CompoundTag data;

    public SyncBitterMelancholyPacket(int entityId, CompoundTag data) {
        this.entityId = entityId;
        this.data = data;
    }

    public static void encode(SyncBitterMelancholyPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.entityId);
        buf.writeNbt(msg.data);
    }

    public static SyncBitterMelancholyPacket decode(FriendlyByteBuf buf) {
        return new SyncBitterMelancholyPacket(buf.readVarInt(), buf.readNbt());
    }

    public static void handle(SyncBitterMelancholyPacket msg, Supplier<Channel.Context> ctx) {
        ctx.get().enqueueWork(() -> Port.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHooks.syncBitterMelancholy(msg.entityId, msg.data)
        ));

    }
}
