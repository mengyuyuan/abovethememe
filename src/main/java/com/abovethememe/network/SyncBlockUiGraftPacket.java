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

    public SyncBlockUiGraftPacket(BlockPos pos, boolean remove, String sourceBlockId, String sourceDisplayName,
                                  boolean remoteLink, boolean hasBlockEntity,
                                  CompoundTag sourceStateTag, CompoundTag beNbt, String hudSummary) {
        this.pos = pos;
        this.remove = remove;
        this.sourceBlockId = sourceBlockId == null ? "" : sourceBlockId;
        this.sourceDisplayName = sourceDisplayName == null ? "" : sourceDisplayName;
        this.remoteLink = remoteLink;
        this.hasBlockEntity = hasBlockEntity;
        this.sourceStateTag = sourceStateTag == null ? new CompoundTag() : sourceStateTag.copy();
        this.beNbt = beNbt == null ? new CompoundTag() : beNbt.copy();
        this.hudSummary = hudSummary == null ? "" : hudSummary;
    }

    public static void encode(SyncBlockUiGraftPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeBoolean(msg.remove);
        if (!msg.remove) {
            buf.writeUtf(msg.sourceBlockId, 256);
            buf.writeUtf(msg.sourceDisplayName, 256);
            buf.writeBoolean(msg.remoteLink);
            buf.writeBoolean(msg.hasBlockEntity);
            buf.writeNbt(msg.sourceStateTag);
            buf.writeNbt(msg.beNbt);
            buf.writeUtf(msg.hudSummary, 512);
        }
    }

    public static SyncBlockUiGraftPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        boolean remove = buf.readBoolean();
        if (remove) {
            return new SyncBlockUiGraftPacket(pos, true, "", "", false, false, new CompoundTag(), new CompoundTag(), "");
        }
        String srcId = buf.readUtf(256);
        String srcName = buf.readUtf(256);
        boolean remote = buf.readBoolean();
        boolean hasBe = buf.readBoolean();
        CompoundTag stTag = buf.readNbt();
        CompoundTag beTag = buf.readNbt();
        String hud = buf.readUtf(512);
        return new SyncBlockUiGraftPacket(pos, false, srcId, srcName, remote, hasBe, stTag, beTag, hud);
    }

    public static void handle(SyncBlockUiGraftPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHandler.apply(msg)));
        ctx.get().setPacketHandled(true);
    }

    private static class ClientHandler {
        private static void apply(SyncBlockUiGraftPacket msg) {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            BlockUiGraftManager.handleClientSync(
                    mc.level, msg.pos, msg.remove, msg.sourceBlockId, msg.sourceDisplayName,
                    msg.remoteLink, msg.hasBlockEntity, msg.sourceStateTag, msg.beNbt, msg.hudSummary
            );
        }
    }
}
