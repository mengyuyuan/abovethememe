package com.abovethememe.network;

import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SeverDeathPacket {
    public SeverDeathPacket() {
    }

    public static void encode(SeverDeathPacket msg, FriendlyByteBuf buf) {
    }

    public static SeverDeathPacket decode(FriendlyByteBuf buf) {
        return new SeverDeathPacket();
    }

    public static void handle(SeverDeathPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                ConceptKnifeDispatcher.trySeverDeathAndRevive(player);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
