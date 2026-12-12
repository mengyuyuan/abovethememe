package com.abovethememe.network;

import com.abovethememe.client.ClientHooks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncMimicryPacket {
    private final int entityId;
    private final CompoundTag data;

    public SyncMimicryPacket(int entityId, CompoundTag data) {
        this.entityId = entityId;
        this.data = data != null ? data.copy() : new CompoundTag();
    }

    public int entityId() {
        return entityId;
    }

    public CompoundTag data() {
        return data;
    }

    public static void encode(SyncMimicryPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.entityId);
        buf.writeNbt(msg.data);
    }

    public static SyncMimicryPacket decode(FriendlyByteBuf buf) {
        return new SyncMimicryPacket(buf.readVarInt(), buf.readNbt());
    }

    public static void handle(SyncMimicryPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHooks.syncMimicry(msg.entityId, msg.data)
        ));
        ctx.get().setPacketHandled(true);
    }
}
