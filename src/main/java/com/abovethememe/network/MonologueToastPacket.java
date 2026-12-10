package com.abovethememe.network;

import com.abovethememe.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class MonologueToastPacket {
    private final String translationKey;

    public MonologueToastPacket(String translationKey) {
        this.translationKey = translationKey;
    }

    public static void encode(MonologueToastPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(PacketWireUtil.clampUtf(msg.translationKey, 512), 512);
    }

    public static MonologueToastPacket decode(FriendlyByteBuf buf) {
        return new MonologueToastPacket(buf.readUtf(512));
    }

    public static void handle(MonologueToastPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHooks.showMonologue(msg.translationKey)
        ));
        ctx.get().setPacketHandled(true);
    }
}
