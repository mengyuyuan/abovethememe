package com.abovethememe.client.gui;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.AuthorEconomyManager;
import com.abovethememe.core.authorbrush.AuthorEntityProfileManager.ProfileView;
import com.abovethememe.core.authorbrush.AuthorNbtAndAnomalyManager.NbtFieldView;
import com.abovethememe.core.authorbrush.AuthorWorldLawManager;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import com.abovethememe.core.authorbrush.WorldCodexEngine;
import com.abovethememe.network.AuthorBrushSyncPacket;
import com.abovethememe.network.AuthorFeatureSyncPacket;
import com.abovethememe.network.WorldCodexSyncPacket;
import com.abovethememe.world.AuthorManuscriptWorldData.CausalityRule;
import com.abovethememe.world.AuthorManuscriptWorldData.CustomAnomalyArchiveRecord;
import com.abovethememe.world.AuthorManuscriptWorldData.CustomAuthorRecipe;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class AuthorBrushClientCache {

    private static String envLine = "[#0000] [ENV] time=6000 weather=CLEAR gravity=1.00 fire=true mob_spawn=true";
    private static Map<String, String> worldLaws = Collections.emptyMap();
    private static List<AuthorWorldLawManager.GameRuleEntry> gameRules = Collections.emptyList();
    private static List<RealityLogEntry.ClientView> logEntries = Collections.emptyList();
    private static List<AuthorBrushSyncPacket.ZoneView> zones = Collections.emptyList();
    private static int tension = 0;
    private static int cooldownSeconds = 0;
    private static boolean canOpenLocalLog = false;
    private static String realityLogPath = "";
    private static boolean hasBrushForDeath = false;

    private static List<CausalityRule> causalityRules = Collections.emptyList();
    private static List<AuthorFeatureSyncPacket.BookmarkView> bookmarks = Collections.emptyList();
    private static List<AuthorFeatureSyncPacket.BlockAnnotationView> blockAnnotations = Collections.emptyList();
    private static List<CustomAuthorRecipe> customRecipes = Collections.emptyList();
    private static List<AuthorFeatureSyncPacket.DropRuleView> dropRules = Collections.emptyList();
    private static List<String> clipboardFiles = Collections.emptyList();
    private static List<CustomAnomalyArchiveRecord> customAnomalies = Collections.emptyList();

    private static int inspectedEntityId = -1;
    private static String inspectedEntityName = "";
    private static ProfileView inspectedProfile = new ProfileView("DEFAULT", "", "", "", "");
    private static List<NbtFieldView> inspectedNbtFields = Collections.emptyList();
    private static int inspectedBlockX = 0;
    private static int inspectedBlockY = Integer.MIN_VALUE;
    private static int inspectedBlockZ = 0;
    private static String inspectedBlockName = "";

    private static final String[] codexChapters = new String[WorldCodexEngine.CHAPTER_COUNT];
    private static int codexFocusChapter = 0;
    private static String codexFilePath = "";
    private static boolean canOpenLocalCodex = false;
    private static String codexStatusFeedback = "";
    private static String codexBlockSummary = "";

    private static String activeSubtitle = "";
    private static long subtitleExpireMs = 0L;
    private static long subtitleStartMs = 0L;

    static {
        com.abovethememe.core.authorbrush.AuthorBlockAnnotationManager.setClientIndestructiblePredicate(
                AuthorBrushClientCache::isClientIndestructible);
    }

    private AuthorBrushClientCache() {
    }

    public static boolean isClientIndestructible(net.minecraft.core.BlockPos pos) {
        if (pos == null || blockAnnotations.isEmpty()) {
            return false;
        }
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        for (var ann : blockAnnotations) {
            if (ann.x() == x && ann.y() == y && ann.z() == z
                    && com.abovethememe.core.authorbrush.AuthorBlockAnnotationManager.MODE_INDESTRUCTIBLE.equals(ann.mode())) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        envLine = "[#0000] [ENV] time=6000 weather=CLEAR gravity=1.00 fire=true mob_spawn=true";
        worldLaws = Collections.emptyMap();
        gameRules = Collections.emptyList();
        logEntries = Collections.emptyList();
        zones = Collections.emptyList();
        tension = 0;
        cooldownSeconds = 0;
        canOpenLocalLog = false;
        realityLogPath = "";
        hasBrushForDeath = false;
        causalityRules = Collections.emptyList();
        bookmarks = Collections.emptyList();
        blockAnnotations = Collections.emptyList();
        customRecipes = Collections.emptyList();
        dropRules = Collections.emptyList();
        clipboardFiles = Collections.emptyList();
        customAnomalies = Collections.emptyList();
        inspectedEntityId = -1;
        inspectedEntityName = "";
        inspectedProfile = new ProfileView("DEFAULT", "", "", "", "");
        inspectedNbtFields = Collections.emptyList();
        inspectedBlockX = 0;
        inspectedBlockY = Integer.MIN_VALUE;
        inspectedBlockZ = 0;
        inspectedBlockName = "";
        for (int i = 0; i < codexChapters.length; i++) codexChapters[i] = "";
        codexFocusChapter = 0;
        codexFilePath = "";
        canOpenLocalCodex = false;
        codexStatusFeedback = "";
        codexBlockSummary = "";
        activeSubtitle = "";
        subtitleExpireMs = 0L;
        AuthorEconomyManager.setClientRecipes(List.of());
        OobArchiveRepository.setDynamicCustomEntries(List.of());
    }

    @SubscribeEvent
    public static void onClientClone(ClientPlayerNetworkEvent.Clone event) {
        hasBrushForDeath = false;
    }

    public static void updateFromPacket(AuthorBrushSyncPacket pkt) {
        hasBrushForDeath = pkt.hasBrushForDeath();
        if (pkt.openMode() == -2) {
            return;
        }
        envLine = pkt.envLine();
        worldLaws = new LinkedHashMap<>(pkt.worldLaws());
        gameRules = List.copyOf(pkt.gameRules());
        logEntries = List.copyOf(pkt.logEntries());
        zones = List.copyOf(pkt.zones());
        tension = pkt.tension();
        cooldownSeconds = pkt.cooldownSeconds();
        canOpenLocalLog = pkt.canOpenLocalLog();
        realityLogPath = pkt.realityLogPath();
    }

    public static void updateFeaturesFromPacket(AuthorFeatureSyncPacket pkt) {
        if (pkt == null || pkt.isCorruptFallback()) {
            return;
        }
        causalityRules = List.copyOf(pkt.causalityRules());
        bookmarks = List.copyOf(pkt.bookmarks());
        blockAnnotations = List.copyOf(pkt.blockAnnotations());
        customRecipes = List.copyOf(pkt.customRecipes());
        dropRules = List.copyOf(pkt.dropRules());
        clipboardFiles = List.copyOf(pkt.clipboardFiles());
        customAnomalies = List.copyOf(pkt.customAnomalies());
        if (pkt.inspectedEntityId() > 0 || !pkt.inspectedEntityName().isEmpty()) {
            inspectedEntityId = pkt.inspectedEntityId();
            inspectedEntityName = pkt.inspectedEntityName();
            inspectedProfile = pkt.inspectedProfile();
            inspectedNbtFields = List.copyOf(pkt.inspectedNbtFields());
        }
        if (pkt.inspectedBlockY() != Integer.MIN_VALUE) {
            inspectedBlockX = pkt.inspectedBlockX();
            inspectedBlockY = pkt.inspectedBlockY();
            inspectedBlockZ = pkt.inspectedBlockZ();
            inspectedBlockName = pkt.inspectedBlockName();
        }
        AuthorEconomyManager.setClientRecipes(customRecipes);
        OobArchiveRepository.setDynamicCustomEntries(customAnomalies);
    }

    public static void updateCodexFromPacket(WorldCodexSyncPacket pkt) {
        for (int i = 0; i < codexChapters.length; i++) {
            codexChapters[i] = i < pkt.chapters().size() ? pkt.chapters().get(i) : "";
        }
        codexFocusChapter = Math.max(0, Math.min(WorldCodexEngine.CHAPTER_COUNT - 1, pkt.focusChapter()));
        inspectedEntityId = pkt.inspectedEntityId();
        inspectedEntityName = pkt.inspectedEntityName();
        codexBlockSummary = pkt.inspectedBlockSummary();
        tension = pkt.tension();
        cooldownSeconds = pkt.cooldownSeconds();
        codexFilePath = pkt.codexFilePath();
        canOpenLocalCodex = pkt.canOpenLocalFile();
        bookmarks = List.copyOf(pkt.bookmarks());
        clipboardFiles = List.copyOf(pkt.clipboardFiles());
        codexStatusFeedback = pkt.statusFeedback();
    }

    public static void pushSubtitle(String text, int durationTicks) {
        if (text == null || text.isBlank()) {
            return;
        }
        long now = System.currentTimeMillis();
        activeSubtitle = text;
        subtitleStartMs = now;
        subtitleExpireMs = now + Math.max(1200L, durationTicks * 50L);
    }

    public static String getEnvLine() { return envLine; }
    public static Map<String, String> getWorldLaws() { return worldLaws; }
    public static List<AuthorWorldLawManager.GameRuleEntry> getGameRules() { return gameRules; }
    public static List<RealityLogEntry.ClientView> getLogEntries() { return logEntries; }
    public static List<AuthorBrushSyncPacket.ZoneView> getZones() { return zones; }
    public static int getTension() { return tension; }
    public static int getCooldownSeconds() { return cooldownSeconds; }
    public static boolean canOpenLocalLog() { return canOpenLocalLog; }
    public static String getRealityLogPath() { return realityLogPath; }
    public static boolean hasBrushForDeath() { return hasBrushForDeath; }

    public static List<CausalityRule> getCausalityRules() { return causalityRules; }
    public static List<AuthorFeatureSyncPacket.BookmarkView> getBookmarks() { return bookmarks; }
    public static List<AuthorFeatureSyncPacket.BlockAnnotationView> getBlockAnnotations() { return blockAnnotations; }
    public static List<CustomAuthorRecipe> getCustomRecipes() { return customRecipes; }
    public static List<AuthorFeatureSyncPacket.DropRuleView> getDropRules() { return dropRules; }
    public static List<String> getClipboardFiles() { return clipboardFiles; }
    public static List<CustomAnomalyArchiveRecord> getCustomAnomalies() { return customAnomalies; }
    public static int getInspectedEntityId() { return inspectedEntityId; }
    public static String getInspectedEntityName() { return inspectedEntityName; }
    public static ProfileView getInspectedProfile() { return inspectedProfile; }
    public static List<NbtFieldView> getInspectedNbtFields() { return inspectedNbtFields; }
    public static int getInspectedBlockX() { return inspectedBlockX; }
    public static int getInspectedBlockY() { return inspectedBlockY; }
    public static int getInspectedBlockZ() { return inspectedBlockZ; }
    public static String getInspectedBlockName() { return inspectedBlockName; }

    public static String getActiveSubtitle() { return activeSubtitle; }
    public static long getSubtitleStartMs() { return subtitleStartMs; }
    public static long getSubtitleExpireMs() { return subtitleExpireMs; }
    public static String getCodexChapter(int idx) {
        return (idx >= 0 && idx < codexChapters.length && codexChapters[idx] != null) ? codexChapters[idx] : "";
    }
    public static int getCodexFocusChapter() { return codexFocusChapter; }
    public static String getCodexFilePath() { return codexFilePath; }
    public static boolean canOpenLocalCodex() { return canOpenLocalCodex; }
    public static String getCodexStatusFeedback() { return codexStatusFeedback; }
    public static String getCodexBlockSummary() { return codexBlockSummary; }
}
