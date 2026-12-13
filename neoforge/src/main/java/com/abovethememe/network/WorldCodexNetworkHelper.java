package com.abovethememe.network;

import com.abovethememe.core.authorbrush.AuthorFourthWallManager;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import com.abovethememe.core.authorbrush.WorldCodexEngine;
import com.abovethememe.core.authorbrush.WorldCodexFileSync;
import com.abovethememe.world.AuthorManuscriptWorldData;
import com.abovethememe.world.AuthorRealityWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.util.FakePlayer;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class WorldCodexNetworkHelper {

    private WorldCodexNetworkHelper() {
    }

    public static void openCodex(ServerPlayer player, int focusChapter,
                                 @Nullable LivingEntity inspectedEntity, @Nullable BlockPos inspectedBlock) {
        if (player == null) return;
        // Codex uses a passive brush packet so the separate brush screen doesn't open.
        // Rebuild the rolling log from saved capabilities before taking that packet's snapshot.
        RealityLogLedger.refreshAnomalies(player.serverLevel(), player);
        AuthorBrushNetworkHelper.sendSync(player, 0, -1);
        AuthorBrushNetworkHelper.sendFeatureSync(player, -1, inspectedEntity, inspectedBlock);
        sendCodex(player, focusChapter, inspectedEntity, inspectedBlock, true, "");
    }

    public static void sendCodex(ServerPlayer player, int focusChapter,
                                 @Nullable LivingEntity inspectedEntity, @Nullable BlockPos inspectedBlock,
                                 boolean openScreen, String statusFeedback) {
        if (player == null || player instanceof FakePlayer) {
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        if (com.abovethememe.config.ServerConfig.AUTHOR_BRUSH_ENABLE_EXTERNAL_LOG_SYNC.get()
                && (!server.isDedicatedServer() || com.abovethememe.config.ServerConfig.AUTHOR_BRUSH_ALLOW_DEDICATED_FILE_WATCH.get())) {
            WorldCodexFileSync.markDirty();
        }

        AuthorRealityWorldData real = AuthorRealityWorldData.get(server);
        AuthorRealityWorldData.PlayerNarrativeState st = real.getOrCreatePlayerState(player.getUUID());
        net.minecraft.server.level.ServerLevel ow = server.overworld();
        long now = ow != null ? ow.getGameTime() : player.serverLevel().getGameTime();
        int cdSec = now < st.getExhaustionEndTick()
                ? (int) Math.max(1L, (st.getExhaustionEndTick() - now + 19L) / 20L) : 0;

        String[] chArr = WorldCodexEngine.renderAllChapters(player.serverLevel(), player, inspectedEntity, inspectedBlock);

        AuthorManuscriptWorldData man = AuthorManuscriptWorldData.get(server);
        List<AuthorFeatureSyncPacket.BookmarkView> bms = new ArrayList<>();
        for (var bm : man.getBookmarks()) {
            bms.add(new AuthorFeatureSyncPacket.BookmarkView(
                    bm.id(), bm.name(), bm.centerX(), bm.centerY(), bm.centerZ(), bm.radius(), bm.blocks().size()));
        }

        boolean canOpen = !server.isDedicatedServer() && server.isSingleplayerOwner(player.getGameProfile());
        Path desktopPath = WorldCodexFileSync.resolveDesktopCodexPath(server);
        Path targetPath = desktopPath != null ? desktopPath : WorldCodexFileSync.resolveGameCodexPath(server);
        String codexPath = canOpen && targetPath != null ? targetPath.toAbsolutePath().toString() : "";

        int entId = inspectedEntity != null ? inspectedEntity.getId() : -1;
        String entName = inspectedEntity != null ? inspectedEntity.getName().getString() : "";
        String blkSummary = inspectedBlock != null
                ? (player.serverLevel().getBlockState(inspectedBlock).getBlock().getName().getString()
                + " (" + inspectedBlock.getX() + "," + inspectedBlock.getY() + "," + inspectedBlock.getZ() + ")")
                : "";

        ModNetwork.sendToPlayer(player, new WorldCodexSyncPacket(
                Arrays.asList(chArr),
                focusChapter < 0 ? -1 : Math.min(WorldCodexEngine.CHAPTER_COUNT - 1, focusChapter),
                entId,
                entName,
                blkSummary,
                st.getTension(),
                cdSec,
                codexPath,
                canOpen,
                bms,
                AuthorFourthWallManager.listClipboardFiles(),
                openScreen,
                statusFeedback == null ? "" : statusFeedback
        ));
    }
}
