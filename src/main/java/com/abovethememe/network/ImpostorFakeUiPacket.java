package com.abovethememe.network;

import com.abovethememe.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class ImpostorFakeUiPacket {

    public enum Kind {
        CLEAR_ALL,
        FAKE_JOIN_LEFT,
        FAKE_CHAT,
        FAKE_TAB_ENTRY,
        SCREEN_PEEK_PULSE,
        SILENT_RULE_PROGRESS;

        public static Kind fromOrdinal(int ord) {
            Kind[] vals = values();
            if (ord < 0 || ord >= vals.length) {
                return CLEAR_ALL;
            }
            return vals[ord];
        }
    }

    private final Kind kind;
    private final String actorName;
    private final String message;
    private final int valueInt;

    public ImpostorFakeUiPacket(Kind kind, String actorName, String message, int valueInt) {
        this.kind = kind != null ? kind : Kind.CLEAR_ALL;
        this.actorName = PacketWireUtil.clampUtf(actorName, 64);
        this.message = PacketWireUtil.clampUtf(message, 256);
        this.valueInt = Math.max(0, Math.min(10000, valueInt));
    }

    public Kind kind() {
        return kind;
    }

    public String actorName() {
        return actorName;
    }

    public String message() {
        return message;
    }

    public int valueInt() {
        return valueInt;
    }

    public static void encode(ImpostorFakeUiPacket msg, FriendlyByteBuf buf) {
        buf.writeByte(msg.kind.ordinal());
        buf.writeUtf(msg.actorName, 64);
        buf.writeUtf(msg.message, 256);
        buf.writeVarInt(msg.valueInt);
    }

    public static ImpostorFakeUiPacket decode(FriendlyByteBuf buf) {
        return new ImpostorFakeUiPacket(
                Kind.fromOrdinal(buf.readByte()),
                PacketWireUtil.clampUtf(buf.readUtf(64), 64),
                PacketWireUtil.clampUtf(buf.readUtf(256), 256),
                buf.readVarInt()
        );
    }

    public static void handle(ImpostorFakeUiPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHooks.handleImpostorFakeUi(msg)
        ));
        ctx.get().setPacketHandled(true);
    }
}
