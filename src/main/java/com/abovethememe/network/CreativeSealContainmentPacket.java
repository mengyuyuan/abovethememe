package com.abovethememe.network;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.kindness.KindnessManager;
import com.abovethememe.world.BitterPotatoWorldData;
import com.abovethememe.world.KindnessWorldData;
import com.abovethememe.world.MadubiaoWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class CreativeSealContainmentPacket {
    public enum AnomalyType {
        KINDNESS,
        MADUBIAO,
        BITTER_POTATO,
        IMPOSTOR_SOIL
    }

    private final AnomalyType anomalyType;

    public CreativeSealContainmentPacket(AnomalyType anomalyType) {
        this.anomalyType = anomalyType;
    }

    public static void encode(CreativeSealContainmentPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.anomalyType);
    }

    public static CreativeSealContainmentPacket decode(FriendlyByteBuf buf) {
        return new CreativeSealContainmentPacket(buf.readEnum(AnomalyType.class));
    }

    public static void handle(CreativeSealContainmentPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null || !player.isAlive() || player.isSpectator() || !player.getAbilities().instabuild) {
                return;
            }
            ServerLevel sl = player.serverLevel();
            String msgKey;
            switch (msg.anomalyType) {
                case KINDNESS -> {
                    if (KindnessManager.isBoundBySword(player)) {
                        KindnessManager.containSwordFromPlayer(player);
                    } else {
                        KindnessManager.unbindPreviousWorldSwordHolder(sl.getServer(), null);
                    }
                    KindnessWorldData.get(sl.getServer()).setContained();
                    msgKey = ".containment.sealed";
                }
                case MADUBIAO -> {
                    MadubiaoWorldData.get(sl.getServer()).setContained();
                    msgKey = ".containment.sealed_madubiao";
                }
                case BITTER_POTATO -> {
                    BitterPotatoWorldData.get(sl.getServer()).setContained();
                    msgKey = ".containment.sealed_bitter_potato";
                }
                case IMPOSTOR_SOIL -> {
                    com.abovethememe.core.impostor.ImpostorManager.containViaAbyssalSoil(sl, player, null, false);
                    return;
                }
                default -> {
                    return;
                }
            }
            sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9f, 1.35f);
            player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + msgKey)
                    .withStyle(ChatFormatting.AQUA), true);
        });
        ctx.get().setPacketHandled(true);
    }
}
