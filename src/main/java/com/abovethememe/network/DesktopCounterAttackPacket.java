package com.abovethememe.network;

import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class DesktopCounterAttackPacket {
    private final boolean throwTnt;

    public DesktopCounterAttackPacket(boolean throwTnt) {
        this.throwTnt = throwTnt;
    }

    public static void encode(DesktopCounterAttackPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.throwTnt);
    }

    public static DesktopCounterAttackPacket decode(FriendlyByteBuf buf) {
        return new DesktopCounterAttackPacket(buf.readBoolean());
    }

    public static void handle(DesktopCounterAttackPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                ConceptKnifeDispatcher.handleDesktopCounterAttack(player, msg.throwTnt);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
