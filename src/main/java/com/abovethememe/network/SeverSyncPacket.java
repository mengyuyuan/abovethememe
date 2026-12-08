package com.abovethememe.network;

import com.abovethememe.client.ClientHooks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SeverSyncPacket {
    private final int entityId;
    private final CompoundTag data;

    public SeverSyncPacket(int entityId, CompoundTag data) {
        this.entityId = entityId;
        this.data = data;
    }

    public static void encode(SeverSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.entityId);
        buf.writeNbt(msg.data);
    }

    public static SeverSyncPacket decode(FriendlyByteBuf buf) {
        return new SeverSyncPacket(buf.readVarInt(), buf.readNbt());
    }

    public static void handle(SeverSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHooks.syncSever(msg.entityId, msg.data)
        ));
        ctx.get().setPacketHandled(true);
    }
}
