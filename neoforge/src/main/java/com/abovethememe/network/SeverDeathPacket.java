package com.abovethememe.network;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Supplier;

public class SeverDeathPacket {
    public SeverDeathPacket() {
    }

    public static void encode(SeverDeathPacket msg, FriendlyByteBuf buf) {
    }

    public static SeverDeathPacket decode(FriendlyByteBuf buf) {
        return new SeverDeathPacket();
    }

    public static void handle(SeverDeathPacket msg, Supplier<Channel.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                ConceptKnifeDispatcher.trySeverDeathAndRevive(player);
            }
        });

    }
}
