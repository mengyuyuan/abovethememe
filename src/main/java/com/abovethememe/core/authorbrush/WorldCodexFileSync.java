package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.channels.FileChannel;

/**
 * Lock-free two-way mirror of the live World Codex:
 * - <gameDir>/oob_world_codex.txt (singleplayer & host)
 * - <Desktop>/OOB_宇宙法典.txt (singleplayer only when AUTHOR_BRUSH_DESKTOP_CODEX_MIRROR=true)
 * Never holds open file locks so Notepad / VSCode can Ctrl+S freely.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class WorldCodexFileSync {

    private static volatile boolean dirty = true;
    private static volatile CodexSnapshot snapshot;
    private static FileChannel desktopLease;
    private static boolean desktopChecked;
    private static volatile long lastPollTimeMs = 0L;

    private WorldCodexFileSync() {
    }

    public static void markDirty() {
        dirty = true;
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        dirty = true;
        snapshot = null;
        CodexSnapshot.release(desktopLease);
        desktopLease = null;
        desktopChecked = false;
        lastPollTimeMs = 0L;
        WorldCodexEngine.clearUndoHistory();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        dirty = false;
        snapshot = null;
        CodexSnapshot.release(desktopLease);
        desktopLease = null;
        desktopChecked = false;
        WorldCodexEngine.clearUndoHistory();
    }

    public static Path resolveGameCodexPath(MinecraftServer server) {
        Path base = server != null && server.getServerDirectory() != null
                ? server.getServerDirectory().toPath()
                : Paths.get(".");
        return base.resolve("oob_world_codex.txt");
    }

    @Nullable
    public static synchronized Path resolveDesktopCodexPath(MinecraftServer server) {
        if (server == null || server.isDedicatedServer() || !ServerConfig.AUTHOR_BRUSH_DESKTOP_CODEX_MIRROR.get()) {
            return null;
        }
        // Skip writing to the real OS desktop during GameTest headless test runs
        if (Boolean.getBoolean("forge.gameTestServer") || server.getClass().getSimpleName().contains("GameTest")) {
            return null;
        }
        String home = System.getProperty("user.home", "");
        if (home.isEmpty()) return null;
        Path desktop = Paths.get(home).resolve("Desktop");
        if (!Files.isDirectory(desktop)) return null;
        Path file = desktop.resolve("OOB_宇宙法典.txt");
        if (!desktopChecked) {
            desktopLease = CodexSnapshot.claimDesktop(file);
            desktopChecked = true;
        }
        return desktopLease != null ? file : null;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server == null || (server.getTickCount() % 20 != 0)) {
            return;
        }
        if (!ServerConfig.AUTHOR_BRUSH_ENABLED.get() || !ServerConfig.AUTHOR_BRUSH_ENABLE_EXTERNAL_LOG_SYNC.get()) {
            return;
        }
        if (server.isDedicatedServer() && !ServerConfig.AUTHOR_BRUSH_ALLOW_DEDICATED_FILE_WATCH.get()) {
            return;
        }
        if (!dirty && snapshot != null) {
            pollExternalEdits(server);
        }
        if (dirty) {
            writeSnapshot(server);
        }
    }

    public static synchronized void writeSnapshot(MinecraftServer server) {
        if (server == null || server.overworld() == null) {
            return;
        }
        ServerPlayer actor = pickHostPlayer(server);
        CodexSnapshot next = CodexSnapshot.create(WorldCodexEngine.renderFullCodex(server.overworld(), actor));
        String text = next.text();

        Path gamePath = resolveGameCodexPath(server);
        writeSafely(gamePath, text, false);

        Path desktopPath = resolveDesktopCodexPath(server);
        if (desktopPath != null) {
            writeSafely(desktopPath, text, true);
        }
        snapshot = next;
        dirty = false;
    }

    private static synchronized void pollExternalEdits(MinecraftServer server) {
        CodexSnapshot current = snapshot;
        if (current == null) return;
        long now = System.currentTimeMillis();
        if (now - lastPollTimeMs < 800L) {
            return;
        }
        lastPollTimeMs = now;
        Path[] candidates = new Path[]{resolveDesktopCodexPath(server), resolveGameCodexPath(server)};
        for (Path p : candidates) {
            if (p == null || !Files.isRegularFile(p)) continue;
            try {
                String content = current.editedBody(Files.readString(p, StandardCharsets.UTF_8));
                if (content != null) {
                    ServerPlayer actor = pickHostPlayer(server);
                    WorldCodexEngine.ApplyResult res = WorldCodexEngine.applyFullCodexDiff(server, actor, current.body(), content);
                    if (res.applied() > 0 && actor != null) {
                        actor.displayClientMessage(Component.literal("✦ [现世文件热同步] 已从 " + p.getFileName()
                                        + " 编译改写 " + res.applied() + " 条现实规则！")
                                .withStyle(ChatFormatting.GOLD), true);
                    }
                    writeSnapshot(server);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static void writeSafely(Path target, String content, boolean backupNonCodex) {
        try {
            if (target.getParent() != null) Files.createDirectories(target.getParent());
            if (backupNonCodex && Files.isRegularFile(target)) {
                String existing = Files.readString(target, StandardCharsets.UTF_8);
                if (!existing.contains("OOB-宇宙法典")) {
                    Path bak = target.resolveSibling(target.getFileName().toString() + ".bak");
                    if (!Files.exists(bak)) {
                        Files.copy(target, bak);
                    }
                }
            }
            Files.writeString(target, content, StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    @Nullable
    private static ServerPlayer pickHostPlayer(MinecraftServer server) {
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (!(sp instanceof FakePlayer)) return sp;
        }
        return null;
    }
}
