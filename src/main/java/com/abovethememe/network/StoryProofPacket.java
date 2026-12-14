package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

/** The author alone receives the marked draft and their live page. */
public record StoryProofPacket(String receipt,int flags,String note,String details,String status,String origin) {
    public static void encode(StoryProofPacket p,FriendlyByteBuf b) {
        b.writeUtf(p.receipt,36);
        b.writeVarInt(p.flags);
        b.writeUtf(PacketWireUtil.clampUtf(p.note,512),512);
        b.writeUtf(PacketWireUtil.clampUtf(p.details,4096),4096);
        b.writeUtf(PacketWireUtil.clampUtf(p.status,256),256);
        b.writeUtf(PacketWireUtil.clampUtf(p.origin,512),512);
    }
    public static StoryProofPacket decode(FriendlyByteBuf b) {
        return new StoryProofPacket(b.readUtf(36),b.readVarInt(),b.readUtf(512),b.readUtf(4096),b.readUtf(256),b.readUtf(512));
    }
    public static void handle(StoryProofPacket p,Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT, ()->
                ()->com.abovethememe.client.gui.StoryProofScreen.accept(p)));
        ctx.get().setPacketHandled(true);
    }
}
