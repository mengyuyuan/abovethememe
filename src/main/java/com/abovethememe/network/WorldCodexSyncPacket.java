package com.abovethememe.network;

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
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }

    public static void encode(WorldCodexSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.chapters.size());
        for (String ch : msg.chapters) {
            buf.writeUtf(clamp(ch, 30000), 32000);
        }
        buf.writeInt(msg.focusChapter);
        buf.writeInt(msg.inspectedEntityId);
        buf.writeUtf(clamp(msg.inspectedEntityName, 96), 96);
        buf.writeUtf(clamp(msg.inspectedBlockSummary, 160), 160);
        buf.writeInt(msg.tension);
        buf.writeInt(msg.cooldownSeconds);
        buf.writeUtf(clamp(msg.codexFilePath, 512), 512);
        buf.writeBoolean(msg.canOpenLocalFile);
        buf.writeVarInt(msg.bookmarks.size());
        for (var bm : msg.bookmarks) bm.write(buf);
        buf.writeVarInt(msg.clipboardFiles.size());
        for (String f : msg.clipboardFiles) buf.writeUtf(clamp(f, 96), 96);
        buf.writeBoolean(msg.openScreen);
        buf.writeUtf(clamp(msg.statusFeedback, 256), 256);
    }

    public static WorldCodexSyncPacket decode(FriendlyByteBuf buf) {
        int chCount = buf.readVarInt();
        List<String> chapters = new ArrayList<>(chCount);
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
        int bmCnt = buf.readVarInt();
        List<AuthorFeatureSyncPacket.BookmarkView> bms = new ArrayList<>(bmCnt);
        for (int i = 0; i < bmCnt; i++) bms.add(AuthorFeatureSyncPacket.BookmarkView.read(buf));
        int fCnt = buf.readVarInt();
        List<String> files = new ArrayList<>(fCnt);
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
