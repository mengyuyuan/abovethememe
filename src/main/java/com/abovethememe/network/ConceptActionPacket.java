package com.abovethememe.network;

import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.SpaceTimeSeverHandler;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class ConceptActionPacket {
    public enum Action {
        LEFT_AIR,
        RIGHT_AIR,
        REALITY_BREAK,
        SEVER_UI_CURSE,
        OPEN_SELF_DISSECT,
        OPEN_OFFHAND_DISSECT,
        TIME_FREEZE,
        TIME_REWIND,
        SPACE_WARP,
        RIFT_SHIELD,
        SKY_TEAR,
        TOGGLE_OVERRIDE_SILENCE
    }

    private final Action action;

    public ConceptActionPacket(Action action) {
        this.action = action;
    }

    public static void encode(ConceptActionPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.action);
    }

    public static ConceptActionPacket decode(FriendlyByteBuf buf) {
        return new ConceptActionPacket(buf.readEnum(Action.class));
    }

    public static void handle(ConceptActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null || !player.isAlive() || player.isSpectator()) {
                return;
            }
            boolean usingKnife = ConceptKnifeDispatcher.isUsingConceptKnife(player);
            boolean hasKnife = usingKnife || ConceptKnifeDispatcher.hasConceptKnifeInInventory(player);
            if (!hasKnife) {
                return;
            }
            if (msg.action != Action.TOGGLE_OVERRIDE_SILENCE && msg.action != Action.OPEN_SELF_DISSECT) {
                if (SpaceTimeSeverHandler.isPlayerInDesktopWalk(player)
                        || WorldConceptHandler.isInsideActiveTimeStop(player.serverLevel(), player)) {
                    return;
                }
            }
            if (msg.action!=Action.OPEN_SELF_DISSECT && msg.action!=Action.OPEN_OFFHAND_DISSECT
                    && msg.action!=Action.LEFT_AIR && msg.action!=Action.RIGHT_AIR && msg.action!=Action.TOGGLE_OVERRIDE_SILENCE
                    && !com.abovethememe.core.conceptknife.BladeRules.permitsShortcut(player)) return;
            switch (msg.action) {
                case LEFT_AIR -> {
                    if (usingKnife) {
                        ConceptKnifeDispatcher.handleAirLeftClick(player);
                    }
                }
                case RIGHT_AIR -> {
                    if (usingKnife) {
                        ConceptKnifeDispatcher.handleRightClick(player);
                    }
                }
                case REALITY_BREAK -> {
                    if (usingKnife && player.isShiftKeyDown() && player.getOffhandItem().isEmpty()) {
                        ConceptKnifeDispatcher.triggerRealityBreak(player);
                    }
                }
                case SEVER_UI_CURSE -> ConceptKnifeDispatcher.severPlayerUiCurseAndCooldown(player);
                case OPEN_SELF_DISSECT -> ConceptKnifeDispatcher.openSelfDissectionScreen(player);
                case OPEN_OFFHAND_DISSECT -> ConceptKnifeDispatcher.openOffhandDissection(player);
                case TIME_FREEZE -> ConceptKnifeDispatcher.triggerTimeFreeze(player);
                case TIME_REWIND -> ConceptKnifeDispatcher.triggerTimeRewind(player);
                case SPACE_WARP -> ConceptKnifeDispatcher.triggerSpaceWarp(player);
                case RIFT_SHIELD -> ConceptKnifeDispatcher.triggerRiftShield(player);
                case SKY_TEAR -> ConceptKnifeDispatcher.triggerSkyTear(player);
                case TOGGLE_OVERRIDE_SILENCE -> ConceptKnifeDispatcher.toggleConceptOverrideAndSilence(player);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
