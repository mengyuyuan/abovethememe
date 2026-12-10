package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record StorySubtitlePacket(
        String subtitle,
        int durationTicks,
        double x, double y, double z,
        float dirX, float dirY, float dirZ,
        boolean spawnInkStroke
) {
    public static void encode(StorySubtitlePacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(PacketWireUtil.clampUtf(msg.subtitle, 256), 256);
        buf.writeInt(msg.durationTicks);
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeFloat(msg.dirX);
        buf.writeFloat(msg.dirY);
        buf.writeFloat(msg.dirZ);
        buf.writeBoolean(msg.spawnInkStroke);
    }

    public static StorySubtitlePacket decode(FriendlyByteBuf buf) {
        return new StorySubtitlePacket(
                buf.readUtf(256),
                buf.readInt(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readBoolean()
        );
    }

    public static void handle(StorySubtitlePacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () ->
                () -> com.abovethememe.client.gui.AuthorBrushClientHooks.handleStorySubtitle(msg)));
        ctx.get().setPacketHandled(true);
    }
}
