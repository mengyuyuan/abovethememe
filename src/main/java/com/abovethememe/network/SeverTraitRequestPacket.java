package com.abovethememe.network;

import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SeverTraitRequestPacket {
    public static final int ACTION_CORE_JSON = 0;
    public static final int ACTION_ACTIVE_EFFECT = 1;
    public static final int ACTION_EQUIPMENT = 2;
    public static final int ACTION_MOD_MECHANIC = 3;
    public static final int ACTION_MOD_ATTRIBUTE = 4;
    public static final int ACTION_MOD_AI_GOAL = 5;
    public static final int ACTION_MOD_NBT_TRAIT = 6;
    public static final int ACTION_BLOCK_TRAIT = 7;
    public static final int ACTION_ITEM_ATTR = 8;
    public static final int ACTION_ITEM_ENCHANT = 9;
    public static final int ACTION_ITEM_DURABILITY = 10;
    public static final int ACTION_ITEM_FOOD = 11;
    public static final int ACTION_ITEM_SPECIAL = 12;
    public static final int ACTION_SELF_BORROWED = 13;
    public static final int ACTION_NATIVE_ON_HIT = 14;
    public static final int ACTION_NATIVE_ACTIVE_SKILL = 15;
    public static final int ACTION_BIO_PASSIVE = 16;
    public static final int ACTION_FACTION_AFFINITY = 17;
    public static final int ACTION_WORLD_TRAIT = 18;
    public static final int ACTION_HUD_TRAIT = 19;
    public static final int ACTION_RULE = OpenTraitSeverScreenPacket.KIND_RULE;
    public static final int ACTION_OPEN_CONTAINER_SLOT = 96;
    public static final int ACTION_PEEL_ALL_SELF = 97;
    public static final int ACTION_HEALTH_BAR = 98;
    public static final int ACTION_SWITCH_SELF = 99;

    private final int targetMode;
    private final int entityId;
    private final BlockPos targetPos;
    private final int actionKind;
    private final int intParam;
    private final String strParam;
    private final float floatParam;

    public SeverTraitRequestPacket(int entityId, int actionKind, int intParam, String strParam, float floatParam) {
        this(OpenTraitSeverScreenPacket.MODE_ENTITY, entityId, BlockPos.ZERO, actionKind, intParam, strParam, floatParam);
    }

    public SeverTraitRequestPacket(int targetMode, int entityId, BlockPos targetPos,
                                   int actionKind, int intParam, String strParam, float floatParam) {
        this.targetMode = targetMode;
        this.entityId = entityId;
        this.targetPos = targetPos == null ? BlockPos.ZERO : targetPos;
        this.actionKind = actionKind;
        this.intParam = intParam;
        this.strParam = strParam == null ? "" : strParam;
        this.floatParam = floatParam;
    }

    public int targetMode() { return targetMode; }
    public int entityId() { return entityId; }
    public BlockPos targetPos() { return targetPos; }
    public int actionKind() { return actionKind; }
    public int intParam() { return intParam; }
    public String strParam() { return strParam; }
    public float floatParam() { return floatParam; }

    public static void encode(SeverTraitRequestPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.targetMode);
        buf.writeInt(msg.entityId);
        buf.writeBlockPos(msg.targetPos);
        buf.writeInt(msg.actionKind);
        buf.writeInt(msg.intParam);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.strParam, 256), 256);
        buf.writeFloat(msg.floatParam);
    }

    public static SeverTraitRequestPacket decode(FriendlyByteBuf buf) {
        return new SeverTraitRequestPacket(
                buf.readInt(),
                buf.readInt(),
                buf.readBlockPos(),
                buf.readInt(),
                buf.readInt(),
                buf.readUtf(256),
                buf.readFloat()
        );
    }

    public static void handle(SeverTraitRequestPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp != null && sp.isAlive() && !sp.isSpectator()
                    && msg.targetMode() >= OpenTraitSeverScreenPacket.MODE_ENTITY
                    && msg.targetMode() <= OpenTraitSeverScreenPacket.MODE_CLICK_CHOICE
                    && Float.isFinite(msg.floatParam())
                    && (msg.actionKind() != ACTION_HEALTH_BAR || msg.floatParam() > 0.0f)) {
                ConceptKnifeDispatcher.handleTraitSeverRequest(sp, msg);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
