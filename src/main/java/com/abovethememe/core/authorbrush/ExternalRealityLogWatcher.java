package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.world.AuthorRealityWorldData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lock-free live two-way sync for logs/oob_reality.log on disk.
 * Never keeps file handles open so external editors (Notepad / VSCode) can Ctrl+S without sharing violations.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class ExternalRealityLogWatcher {

    private static final Pattern ENTRY_LINE_PATTERN = Pattern.compile("^\\[#(\\d{4})]\\s+\\[([A-Z_]+)]\\s*(.*)$");
    private static final Pattern LAW_LINE_PATTERN = Pattern.compile("^([a-zA-Z0-9_.:-]+)\\s*=\\s*(.+)$");

    private static volatile boolean dirty = true;
    private static volatile String lastSelfWriteHash = "";
    private static final RealityLogFile FILE = new RealityLogFile();
    private static volatile String lastWrittenEnvLine = "";
    private static final Map<String, String> LAST_WRITTEN_LAWS = new LinkedHashMap<>();
    private static final Map<Integer, String> LAST_WRITTEN_ENTRIES = new LinkedHashMap<>();

    private ExternalRealityLogWatcher() {
    }

    public static void markDirty() {
        dirty = true;
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        dirty = false;
        lastSelfWriteHash = "";
        FILE.reset();
        lastWrittenEnvLine = "";
        LAST_WRITTEN_LAWS.clear();
        LAST_WRITTEN_ENTRIES.clear();
    }

    public static Path resolveRealityLogPath(MinecraftServer server) {
        Path base = server != null && server.getServerDirectory() != null
                ? server.getServerDirectory().toPath()
                : Paths.get(".");
        return base.resolve("logs").resolve("oob_reality.log");
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server == null || (server.getTickCount() % 10 != 0)) {
            return;
        }
        if (!ServerConfig.AUTHOR_BRUSH_ENABLED.get() || !ServerConfig.AUTHOR_BRUSH_ENABLE_EXTERNAL_LOG_SYNC.get()) {
            return;
        }
        if (server.isDedicatedServer() && !ServerConfig.AUTHOR_BRUSH_ALLOW_DEDICATED_FILE_WATCH.get()) {
            // Still maintain snapshot writes if requested, or skip external polling for safety
            if (dirty) {
                writeSnapshot(server);
            }
            return;
        }
        if (!dirty) {
            pollExternalChanges(server, pickHostActor(server), false);
        }
        if (dirty) {
            writeSnapshot(server);
        }
    }

    @Nullable
    private static ServerPlayer pickHostActor(MinecraftServer server) {
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (!(sp instanceof net.minecraftforge.common.util.FakePlayer)) {
                return sp;
            }
        }
        return null;
    }

    public static synchronized void writeSnapshot(MinecraftServer server) {
        if (server == null || server.overworld() == null) {
            return;
        }
        Path path = resolveRealityLogPath(server);
        try {
            Files.createDirectories(path.getParent());
            if (!RealityLogFile.writable(path)) return;
            StringBuilder sb = new StringBuilder(4096);
            sb.append("# OOB-REALITY LOG [MEME-005 作者之笔实时映射]\n");
            sb.append("# 直接修改任意行并 Ctrl+S 保存即可篡改现实；删除整行=浓墨涂黑撤回；在末尾追加中文故事=立即演绎。\n");
            String envLine = RealityLogLedger.buildEnvLine(server.overworld());
            sb.append(envLine).append('\n');
            sb.append("\n[WORLD_LAW]\n");

            Map<String,String> nextLaws = new LinkedHashMap<>();
            AuthorRealityWorldData data = AuthorRealityWorldData.get(server);
            for (var e : data.exportWorldLawMap().entrySet()) {
                sb.append(e.getKey()).append('=').append(e.getValue()).append('\n');
                nextLaws.put(e.getKey(), e.getValue());
            }
            for (AuthorWorldLawManager.GameRuleEntry gr : AuthorWorldLawManager.collectAllGameRules(server)) {
                String k = "gamerule:" + gr.name();
                sb.append(k).append('=').append(gr.value()).append('\n');
                nextLaws.put(k, gr.value());
            }

            sb.append("\n[REALITY_LEDGER]\n");
            Map<Integer,String> nextEntries = new LinkedHashMap<>();
            for (RealityLogEntry entry : RealityLogLedger.getEntriesSnapshot()) {
                String line = entry.formattedLine();
                sb.append(line).append('\n');
                nextEntries.put(entry.id(), line);
            }

            byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);
            if (bytes.length > RealityLogFile.MAX_BYTES) return;
            Files.write(path, bytes, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            LAST_WRITTEN_LAWS.clear();
            LAST_WRITTEN_LAWS.putAll(nextLaws);
            LAST_WRITTEN_ENTRIES.clear();
            LAST_WRITTEN_ENTRIES.putAll(nextEntries);
            lastWrittenEnvLine = envLine;
            lastSelfWriteHash = sha256(bytes);
            FILE.remember(path,bytes.length);
            dirty = false;
        } catch (IOException ignored) {
        }
    }

    /**
     * Reads logs/oob_reality.log if modified by an external editor, computes diffs, and executes them synchronously.
     * Returns number of applied changes.
     */
    public static synchronized int pollExternalChangesNow(MinecraftServer server, @Nullable ServerPlayer actor) {
        return pollExternalChanges(server,actor,true);
    }

    private static synchronized int pollExternalChanges(MinecraftServer server, @Nullable ServerPlayer actor, boolean force) {
        if (server == null || server.overworld() == null) {
            return 0;
        }
        Path path = resolveRealityLogPath(server);
        if (!Files.exists(path)) {
            writeSnapshot(server);
            return 0;
        }
        try {
            byte[] bytes = FILE.read(path,force);
            if (bytes == null) return 0;
            FILE.remember(path,bytes.length);
            if (sha256(bytes).equals(lastSelfWriteHash)) return 0;
            List<String> lines = RealityLogFile.lines(bytes);
            if (LAST_WRITTEN_ENTRIES.isEmpty() && LAST_WRITTEN_LAWS.isEmpty() && lastWrittenEnvLine.isEmpty()) {
                // First sight without baseline -> adopt current snapshot instead of false diff
                writeSnapshot(server);
                return 0;
            }

            int changes = 0;
            boolean inLaws = false;
            boolean inLedger = false;
            Map<Integer, String> seenIds = new HashMap<>();

            for (String raw : lines) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                if ("[WORLD_LAW]".equals(line)) {
                    inLaws = true;
                    inLedger = false;
                    continue;
                }
                if ("[REALITY_LEDGER]".equals(line)) {
                    inLaws = false;
                    inLedger = true;
                    continue;
                }

                Matcher em = ENTRY_LINE_PATTERN.matcher(line);
                if (em.matches()) {
                    int id = Integer.parseInt(em.group(1));
                    if (id == 0) {
                        if (!line.equals(lastWrittenEnvLine)) {
                            if (RealityLogRewriter.applyEdit(server, actor, 0, line)) {
                                changes++;
                            }
                        }
                    } else {
                        seenIds.put(id, line);
                        String prevLine = LAST_WRITTEN_ENTRIES.get(id);
                        if (prevLine != null && !prevLine.equals(line)) {
                            if (RealityLogRewriter.applyEdit(server, actor, id, line)) {
                                changes++;
                            }
                        }
                    }
                    continue;
                }

                if (inLaws) {
                    Matcher lm = LAW_LINE_PATTERN.matcher(line);
                    if (lm.matches()) {
                        String key = lm.group(1).trim();
                        String val = lm.group(2).trim();
                        String prevVal = LAST_WRITTEN_LAWS.get(key);
                        if (prevVal != null && !prevVal.equals(val)) {
                            if (key.startsWith("gamerule:")) {
                                if (AuthorWorldLawManager.setGameRule(server, key.substring("gamerule:".length()), val)) {
                                    changes++;
                                }
                            } else if (RealityLogRewriter.applyWorldLawEdit(server, actor, key, val)) {
                                changes++;
                            }
                        }
                    }
                    continue;
                }

                if (inLedger || (!inLaws && line.length() >= 2)) {
                    // Appended Chinese story or plain reality instruction!
                    if (actor != null) {
                        StoryDirectorScheduler.enqueueStory(actor, line);
                        changes++;
                    }
                }
            }

            // Detect deleted (redacted) lines
            for (Integer oldId : LAST_WRITTEN_ENTRIES.keySet()) {
                if (!seenIds.containsKey(oldId)) {
                    if (RealityLogRewriter.applyRedact(server, actor, oldId)) {
                        changes++;
                    }
                }
            }

            dirty = true;
            writeSnapshot(server);
            return changes;
        } catch (Exception e) {
            AboveTheMemeMod.LOGGER.warn("[ExternalRealityLogWatcher] Failed polling external reality log at {}: {}", path, e.toString());
            return 0;
        }
    }

    private static String sha256(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(data));
        } catch (Exception e) {
            return String.valueOf(data.length);
        }
    }
}
