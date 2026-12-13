package com.abovethememe.network;

import com.abovethememe.port.*;

import com.abovethememe.client.gui.BossBarSplitOverlay;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.api.distmarker.Dist;

import java.util.function.Supplier;

public class BossBarSplitPacket {
    private final int entityId;
    private final String bossName;
    private final float cutRatio;
    private final float severedHp;
    private final float remainingMaxHp;
    private final int barColor;

    public BossBarSplitPacket(int entityId, String bossName, float cutRatio, float severedHp, float remainingMaxHp, int barColor) {
        this.entityId = entityId;
        this.bossName = bossName == null ? "" : bossName;
        this.cutRatio = cutRatio;
        this.severedHp = severedHp;
        this.remainingMaxHp = remainingMaxHp;
        this.barColor = barColor;
    }

    public static void encode(BossBarSplitPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.entityId);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.bossName, 128), 128);
        buf.writeFloat(msg.cutRatio);
        buf.writeFloat(msg.severedHp);
        buf.writeFloat(msg.remainingMaxHp);
        buf.writeInt(msg.barColor);
    }

    public static BossBarSplitPacket decode(FriendlyByteBuf buf) {
        return new BossBarSplitPacket(
                buf.readInt(),
                buf.readUtf(128),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readInt()
        );
    }

    public static void handle(BossBarSplitPacket msg, Supplier<Channel.Context> ctx) {
        ctx.get().enqueueWork(() -> Port.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                BossBarSplitOverlay.triggerSplit(msg.entityId, msg.bossName, msg.cutRatio, msg.severedHp, msg.remainingMaxHp, msg.barColor)
        ));

    }
}
