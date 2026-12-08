package com.abovethememe.network;

import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class DesktopActionPacket {
    public enum Action {
        SLASH_WINDOW,
        EXPLODE_WINDOW,
        SHAKE_WINDOW,
        SPLIT_WINDOW,
        YANK_MOB,
        DELETE_MOB,
        RECYCLE_BIN,
        RETURN_SKY_DROP
    }

    private final Action action;
    private final int entityId;
    private final float power;

    public DesktopActionPacket(Action action) {
        this(action, -1, 1.0f);
    }

    public DesktopActionPacket(Action action, int entityId, float power) {
        this.action = action;
        this.entityId = entityId;
        this.power = power;
    }

    public static void encode(DesktopActionPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.action);
        buf.writeVarInt(msg.entityId);
        buf.writeFloat(msg.power);
    }

    public static DesktopActionPacket decode(FriendlyByteBuf buf) {
        return new DesktopActionPacket(buf.readEnum(Action.class), buf.readVarInt(), buf.readFloat());
    }

    public static void handle(DesktopActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                ConceptKnifeDispatcher.handleDesktopAction(player, msg.action, msg.entityId, msg.power);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
