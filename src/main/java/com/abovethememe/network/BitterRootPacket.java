package com.abovethememe.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Short-lived sensory clue, sent only to players within earshot in the same level. */
public record BitterRootPacket(BlockPos crop, boolean watered, boolean alone, int menuId) {
    public BitterRootPacket(BlockPos crop, boolean watered, boolean alone) {
        this(crop, watered, alone, -1);
    }

    public static void encode(BitterRootPacket packet, FriendlyByteBuf buf) {
        buf.writeBlockPos(packet.crop);
        buf.writeBoolean(packet.watered);
        buf.writeBoolean(packet.alone);
        buf.writeVarInt(packet.menuId);
    }

    public static BitterRootPacket decode(FriendlyByteBuf buf) {
        return new BitterRootPacket(buf.readBlockPos(), buf.readBoolean(), buf.readBoolean(), buf.readVarInt());
    }

    public static void handle(BitterRootPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.abovethememe.client.bitter.BitterRootRenderer.accept(packet)));
        context.get().setPacketHandled(true);
    }
}
