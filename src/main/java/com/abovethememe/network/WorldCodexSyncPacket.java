package com.abovethememe.network;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public record WorldCodexSyncPacket(
        List<String> chapters,
        int focusChapter,
        int inspectedEntityId,
        String inspectedEntityName,
        String inspectedBlockSummary,
        int tension,
        int cooldownSeconds,
        String codexFilePath,
        boolean canOpenLocalFile,
        List<AuthorFeatureSyncPacket.BookmarkView> bookmarks,
        List<String> clipboardFiles,
        boolean openScreen,
        String statusFeedback
) {
    private static String clamp(String s, int max) {
        return PacketWireUtil.clampUtf(s, max);
    }

    public static void encode(WorldCodexSyncPacket msg, FriendlyByteBuf buf) {
        int chCharCap = 30000;
        int listCap = 1024;
        for (int attempt = 0; attempt < 6; attempt++) {
            FriendlyByteBuf inner = new FriendlyByteBuf(Unpooled.buffer());
            try {
                writeRaw(msg, inner, chCharCap, listCap);
                byte[] gz = AuthorBrushSyncPacket.gzipBuffer(inner);
                if (gz.length <= AuthorBrushSyncPacket.MAX_WIRE_BYTES || attempt == 5) {
                    if (gz.length > AuthorBrushSyncPacket.MAX_WIRE_BYTES) {
                        FriendlyByteBuf minBuf = new FriendlyByteBuf(Unpooled.buffer());
                        try {
                            writeRaw(msg, minBuf, 512, 32);
                            gz = AuthorBrushSyncPacket.gzipBuffer(minBuf);
                        } finally {
                            minBuf.release();
                        }
                    }
                    buf.writeByteArray(gz);
                    return;
                }
            } finally {
                inner.release();
            }
            chCharCap = Math.max(512, chCharCap / 2);
            listCap = Math.max(32, listCap / 2);
        }
    }

    private static void writeRaw(WorldCodexSyncPacket msg, FriendlyByteBuf buf, int chCharCap, int listCap) {
        int chCount = msg.chapters == null ? 0 : Math.min(64, msg.chapters.size());
        buf.writeVarInt(chCount);
        for (int i = 0; i < chCount; i++) {
            buf.writeUtf(clamp(msg.chapters.get(i), chCharCap), 32000);
        }
        buf.writeInt(msg.focusChapter);
        buf.writeInt(msg.inspectedEntityId);
        buf.writeUtf(clamp(msg.inspectedEntityName, 96), 96);
        buf.writeUtf(clamp(msg.inspectedBlockSummary, 160), 160);
        buf.writeInt(msg.tension);
        buf.writeInt(msg.cooldownSeconds);
        buf.writeUtf(clamp(msg.codexFilePath, 512), 512);
        buf.writeBoolean(msg.canOpenLocalFile);
        int bmCount = msg.bookmarks == null ? 0 : Math.min(listCap, msg.bookmarks.size());
        buf.writeVarInt(bmCount);
        for (int i = 0; i < bmCount; i++) msg.bookmarks.get(i).write(buf);
        int fCount = msg.clipboardFiles == null ? 0 : Math.min(listCap, msg.clipboardFiles.size());
        buf.writeVarInt(fCount);
        for (int i = 0; i < fCount; i++) buf.writeUtf(clamp(msg.clipboardFiles.get(i), 96), 96);
        buf.writeBoolean(msg.openScreen);
        buf.writeUtf(clamp(msg.statusFeedback, 256), 256);
    }

    public static WorldCodexSyncPacket decode(FriendlyByteBuf buf) {
        byte[] gz = buf.readByteArray(AuthorBrushSyncPacket.MAX_WIRE_BYTES);
        byte[] raw = AuthorBrushSyncPacket.gunzipBuffer(gz);
        FriendlyByteBuf inner = new FriendlyByteBuf(Unpooled.wrappedBuffer(raw));
        try {
            return readRaw(inner);
        } finally {
            inner.release();
        }
    }

    private static WorldCodexSyncPacket readRaw(FriendlyByteBuf buf) {
        int chCount = PacketWireUtil.clampCount(buf.readVarInt(), 64);
        List<String> chapters = new ArrayList<>(Math.min(chCount, 16));
        for (int i = 0; i < chCount; i++) {
            chapters.add(buf.readUtf(32000));
        }
        int focus = buf.readInt();
        int entId = buf.readInt();
        String entName = buf.readUtf(96);
        String blkSum = buf.readUtf(160);
        int tension = buf.readInt();
        int cd = buf.readInt();
        String path = buf.readUtf(512);
        boolean canOpen = buf.readBoolean();
        int bmCnt = PacketWireUtil.clampCount(buf.readVarInt(), 1024);
        List<AuthorFeatureSyncPacket.BookmarkView> bms = new ArrayList<>(Math.min(bmCnt, 64));
        for (int i = 0; i < bmCnt; i++) bms.add(AuthorFeatureSyncPacket.BookmarkView.read(buf));
        int fCnt = PacketWireUtil.clampCount(buf.readVarInt(), 1024);
        List<String> files = new ArrayList<>(Math.min(fCnt, 64));
        for (int i = 0; i < fCnt; i++) files.add(buf.readUtf(96));
        boolean open = buf.readBoolean();
        String feedback = buf.readUtf(256);
        return new WorldCodexSyncPacket(chapters, focus, entId, entName, blkSum, tension, cd, path, canOpen, bms, files, open, feedback);
    }

    public static void handle(WorldCodexSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () ->
                () -> com.abovethememe.client.gui.AuthorBrushClientHooks.handleCodexSync(msg)));
        ctx.get().setPacketHandled(true);
    }
}
