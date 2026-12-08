package com.abovethememe.network;

import com.abovethememe.core.conceptknife.EntityBlockMiningHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class MineEntityTickPacket {
    private final int targetEntityId;
    private final boolean selfMine;

    public MineEntityTickPacket(int targetEntityId, boolean selfMine) {
        this.targetEntityId = targetEntityId;
        this.selfMine = selfMine;
    }

    public static void encode(MineEntityTickPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.targetEntityId);
        buf.writeBoolean(msg.selfMine);
    }

    public static MineEntityTickPacket decode(FriendlyByteBuf buf) {
        return new MineEntityTickPacket(buf.readInt(), buf.readBoolean());
    }

    public static void handle(MineEntityTickPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender != null && EntityBlockMiningHandler.allowMinePulsePacket(sender)) {
                EntityBlockMiningHandler.handleMinePulse(sender, msg.targetEntityId, msg.selfMine);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
