package com.abovethememe.network;

import com.abovethememe.core.authorbrush.AuthorEntityProfileManager;
import com.abovethememe.core.authorbrush.AuthorFourthWallManager;
import com.abovethememe.core.authorbrush.AuthorNbtAndAnomalyManager;
import com.abovethememe.core.authorbrush.AuthorWorldLawManager;
import com.abovethememe.core.authorbrush.ExternalRealityLogWatcher;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import com.abovethememe.world.AuthorManuscriptWorldData;
import com.abovethememe.world.AuthorRealityWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public final class AuthorBrushNetworkHelper {

    private AuthorBrushNetworkHelper() {
    }

    public static void sendSync(ServerPlayer player, int openMode, int focusEntryId) {
        if (player == null || player instanceof FakePlayer) {
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        if (com.abovethememe.config.ServerConfig.AUTHOR_BRUSH_ENABLE_EXTERNAL_LOG_SYNC.get()
                && (!server.isDedicatedServer() || com.abovethememe.config.ServerConfig.AUTHOR_BRUSH_ALLOW_DEDICATED_FILE_WATCH.get())) {
            ExternalRealityLogWatcher.markDirty();
        }

        if (openMode > 0) RealityLogLedger.refreshAnomalies(player.serverLevel(), player);
        AuthorRealityWorldData data = AuthorRealityWorldData.get(server);
        AuthorRealityWorldData.PlayerNarrativeState st = data.getOrCreatePlayerState(player.getUUID());
        net.minecraft.server.level.ServerLevel ow = server.overworld();
        long now = ow != null ? ow.getGameTime() : player.serverLevel().getGameTime();
        int cdSec = now < st.getExhaustionEndTick() ? (int) Math.max(1L, (st.getExhaustionEndTick() - now + 19L) / 20L) : 0;

        String dimId = player.serverLevel().dimension().location().toString();
        List<AuthorBrushSyncPacket.ZoneView> zones = new ArrayList<>();
        for (var z : data.getZones()) {
            if (z.dimensionId().equals(dimId)) {
                zones.add(new AuthorBrushSyncPacket.ZoneView(
                        z.id(), z.ruleType(), z.label(),
                        (int) Math.round(z.x()), (int) Math.round(z.y()), (int) Math.round(z.z())));
            }
        }
        boolean canOpenLocalLog = !server.isDedicatedServer() && server.isSingleplayerOwner(player.getGameProfile());
        String logPath = canOpenLocalLog ? ExternalRealityLogWatcher.resolveRealityLogPath(server).toAbsolutePath().toString() : "";
        net.minecraft.nbt.CompoundTag pd = player.getPersistentData();
        boolean hasBrushForDeath = com.abovethememe.item.AuthorBrushItem.hasAuthorBrushInInventory(player)
                || pd.getBoolean(com.abovethememe.core.authorbrush.AuthorBrushEvents.TAG_KEEP_BRUSH_ON_RESPAWN)
                || pd.contains(com.abovethememe.core.authorbrush.AuthorBrushEvents.TAG_SAVED_BRUSH_NBT)
                || pd.contains(com.abovethememe.core.authorbrush.AuthorBrushEvents.TAG_SAVED_BRUSH_LIST);

        ModNetwork.sendToPlayer(player, new AuthorBrushSyncPacket(
                RealityLogLedger.buildEnvLine(player.serverLevel()),
                data.exportWorldLawMap(),
                AuthorWorldLawManager.collectAllGameRules(server),
                RealityLogLedger.getClientViews(),
                zones,
                st.getTension(),
                cdSec,
                openMode,
                focusEntryId,
                canOpenLocalLog,
                logPath,
                hasBrushForDeath
        ));
        if (openMode == 1) {
            sendFeatureSync(player, -1, null, null);
        }
    }

    public static void broadcastWorldFeatures(@Nullable MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            sendFeatureSync(sp, -1, null, null);
        }
    }

    public static void sendFeatureSync(ServerPlayer player, int focusTab,
                                       @Nullable LivingEntity inspectedEntity,
                                       @Nullable BlockPos inspectedBlock) {
        if (player == null || player instanceof FakePlayer) {
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        AuthorManuscriptWorldData data = AuthorManuscriptWorldData.get(server);

        List<AuthorFeatureSyncPacket.BookmarkView> bms = new ArrayList<>();
        for (var bm : data.getBookmarks()) {
            bms.add(new AuthorFeatureSyncPacket.BookmarkView(
                    bm.id(), bm.name(), bm.centerX(), bm.centerY(), bm.centerZ(), bm.radius(), bm.blocks().size()));
        }

        String dimId = player.serverLevel().dimension().location().toString();
        List<AuthorFeatureSyncPacket.BlockAnnotationView> bas = new ArrayList<>();
        for (var ann : data.getBlockAnnotations().values()) {
            if (dimId.equals(ann.dim())) {
                bas.add(new AuthorFeatureSyncPacket.BlockAnnotationView(
                        ann.pos().getX(), ann.pos().getY(), ann.pos().getZ(), ann.mode(), ann.scriptOrLabel()));
                if (bas.size() >= 512) break;
            }
        }

        List<AuthorFeatureSyncPacket.DropRuleView> drs = new ArrayList<>();
        for (var dr : data.getDropOverrides()) {
            ItemStack dropSt = ItemStack.of(dr.dropStackTag());
            String dropName = dropSt.isEmpty() ? "?" : (dropSt.getHoverName().getString() + " x" + dropSt.getCount());
            drs.add(new AuthorFeatureSyncPacket.DropRuleView(
                    dr.id(), dr.targetType(), dr.targetId(), dropName, dr.chance(), dr.replaceExisting()));
        }

        int entId = inspectedEntity != null ? inspectedEntity.getId() : -1;
        String entName = inspectedEntity != null ? inspectedEntity.getName().getString() : "";
        AuthorEntityProfileManager.ProfileView prof = AuthorEntityProfileManager.readProfile(inspectedEntity);
        List<AuthorNbtAndAnomalyManager.NbtFieldView> nbtFields = AuthorNbtAndAnomalyManager.inspectEntity(inspectedEntity);

        int bx = inspectedBlock != null ? inspectedBlock.getX() : 0;
        int by = inspectedBlock != null ? inspectedBlock.getY() : Integer.MIN_VALUE;
        int bz = inspectedBlock != null ? inspectedBlock.getZ() : 0;
        String bName = inspectedBlock != null
                ? player.serverLevel().getBlockState(inspectedBlock).getBlock().getName().getString()
                : "";

        ModNetwork.sendToPlayer(player, new AuthorFeatureSyncPacket(
                List.copyOf(data.getCausalityRules()),
                bms,
                bas,
                List.copyOf(data.getCustomRecipes()),
                drs,
                AuthorFourthWallManager.listClipboardFiles(),
                List.copyOf(data.getCustomAnomalies()),
                entId,
                entName,
                prof,
                nbtFields,
                bx, by, bz, bName,
                focusTab
        ));
    }
}
