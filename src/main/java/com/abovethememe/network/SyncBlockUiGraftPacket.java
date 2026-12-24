package com.abovethememe.network;

import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncBlockUiGraftPacket {
    private final BlockPos pos;
    private final boolean remove;
    private final String sourceBlockId;
    private final String sourceDisplayName;
    private final boolean remoteLink;
    private final boolean hasBlockEntity;
    private final CompoundTag sourceStateTag;
    private final CompoundTag beNbt;
    private final String hudSummary;
    private final String dimId;
    private final boolean clearAll;

    public SyncBlockUiGraftPacket(BlockPos pos, boolean remove, String sourceBlockId, String sourceDisplayName,
                                  boolean remoteLink, boolean hasBlockEntity,
                                  CompoundTag sourceStateTag, CompoundTag beNbt, String hudSummary) {
        this(pos, remove, sourceBlockId, sourceDisplayName, remoteLink, hasBlockEntity, sourceStateTag, beNbt, hudSummary, "", false);
    }

    public SyncBlockUiGraftPacket(BlockPos pos, boolean remove, String sourceBlockId, String sourceDisplayName,
                                  boolean remoteLink, boolean hasBlockEntity,
                                  CompoundTag sourceStateTag, CompoundTag beNbt, String hudSummary,
                                  String dimId, boolean clearAll) {
        this.pos = pos;
        this.remove = remove;
        this.sourceBlockId = sourceBlockId == null ? "" : sourceBlockId;
        this.sourceDisplayName = sourceDisplayName == null ? "" : sourceDisplayName;
        this.remoteLink = remoteLink;
        this.hasBlockEntity = hasBlockEntity;
        this.sourceStateTag = sourceStateTag == null ? new CompoundTag() : sourceStateTag.copy();
        this.beNbt = com.abovethememe.core.conceptknife.PaperCargo.preview(beNbt);
        this.hudSummary = hudSummary == null ? "" : hudSummary;
        this.dimId = dimId == null ? "" : dimId;
        this.clearAll = clearAll;
    }

    public static void encode(SyncBlockUiGraftPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeBoolean(msg.remove);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.dimId, 128), 128);
        buf.writeBoolean(msg.clearAll);
        if (!msg.remove && !msg.clearAll) {
            buf.writeUtf(PacketWireUtil.clampUtf(msg.sourceBlockId, 256), 256);
            buf.writeUtf(PacketWireUtil.clampUtf(msg.sourceDisplayName, 256), 256);
            buf.writeBoolean(msg.remoteLink);
            buf.writeBoolean(msg.hasBlockEntity);
            buf.writeNbt(msg.sourceStateTag);
            buf.writeNbt(msg.beNbt);
            buf.writeUtf(PacketWireUtil.clampUtf(msg.hudSummary, 512), 512);
        }
    }

    public static SyncBlockUiGraftPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        boolean remove = buf.readBoolean();
        String dimId = buf.readUtf(128);
        boolean clearAll = buf.readBoolean();
        if (remove || clearAll) {
            return new SyncBlockUiGraftPacket(pos, remove, "", "", false, false,
                    new CompoundTag(), new CompoundTag(), "", dimId, clearAll);
        }
        String srcId = buf.readUtf(256);
        String srcName = buf.readUtf(256);
        boolean remote = buf.readBoolean();
        boolean hasBe = buf.readBoolean();
        CompoundTag stTag = buf.readNbt();
        CompoundTag beTag = buf.readNbt();
        String hud = buf.readUtf(512);
        return new SyncBlockUiGraftPacket(pos, false, srcId, srcName, remote, hasBe, stTag, beTag, hud, dimId, false);
    }

    public static void handle(SyncBlockUiGraftPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHandler.apply(msg)));
        ctx.get().setPacketHandled(true);
    }

    private static class ClientHandler {
        private static void apply(SyncBlockUiGraftPacket msg) {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.level == null) {
                return;
            }
            if (msg.clearAll) {
                BlockUiGraftManager.clearClientGrafts();
                return;
            }
            if (!msg.dimId.isEmpty() && !mc.level.dimension().location().toString().equals(msg.dimId)) {
                return;
            }
            BlockUiGraftManager.handleClientSync(
                    mc.level, msg.pos, msg.remove, msg.sourceBlockId, msg.sourceDisplayName,
                    msg.remoteLink, msg.hasBlockEntity, msg.sourceStateTag, msg.beNbt, msg.hudSummary
            );
        }
    }
}
