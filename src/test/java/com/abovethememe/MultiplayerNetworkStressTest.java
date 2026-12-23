package com.abovethememe;

import com.abovethememe.core.conceptknife.WorldConceptSavedData;
import com.abovethememe.network.AuthorBrushActionPacket;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import com.abovethememe.network.AuthorFeatureActionPacket;
import com.abovethememe.network.BossBarSplitPacket;
import com.abovethememe.network.ConceptSlashPacket;
import com.abovethememe.network.DesktopLayoutSyncPacket;
import com.abovethememe.network.DesktopPeerSyncPacket;
import com.abovethememe.network.DesktopRoomPresencePacket;
import com.abovethememe.network.DesktopSnapshotChunkPacket;
import com.abovethememe.network.DesktopWalkStatePacket;
import com.abovethememe.network.MonologueToastPacket;
import com.abovethememe.network.PacketWireUtil;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.network.SkyTearSyncPacket;
import com.abovethememe.network.StorySubtitlePacket;
import com.abovethememe.network.SyncBlockSeverPacket;
import com.abovethememe.network.SyncBlockUiGraftPacket;
import com.abovethememe.network.SyncWorldConceptPacket;
import com.abovethememe.network.WorldCodexActionPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class MultiplayerNetworkStressTest {

    private static final int VANILLA_C2S_BYTE_LIMIT = 32767;

    @Test
    void testPacketWireFuzzAndBoundaryLimits() {
        String hugeCjk = "\u865A\u7A7A\u6982\u5FF5\u5265\u79BB\u91CD\u5851".repeat(250); // 2000 chars
        String emojiBoundary = "AB\uD83D\uDE00".repeat(300) + "\u5C3E";
        UUID uuidA = UUID.randomUUID();

        // 1. DesktopLayoutSyncPacket (C2S + S2C)
        List<DesktopLayoutSyncPacket.WindowRect> windows = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            windows.add(new DesktopLayoutSyncPacket.WindowRect(
                    Float.NaN, Float.POSITIVE_INFINITY, -5.0f, 99.0f,
                    (i % 2 == 0 ? hugeCjk : emojiBoundary)
            ));
        }
        DesktopLayoutSyncPacket layoutIn = new DesktopLayoutSyncPacket(Float.NaN, true, windows);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        DesktopLayoutSyncPacket.encode(layoutIn, buf);
        assertTrue(buf.readableBytes() < VANILLA_C2S_BYTE_LIMIT, "DesktopLayoutSyncPacket must fit C2S limit");
        DesktopLayoutSyncPacket layoutOut = DesktopLayoutSyncPacket.decode(buf);
        assertEquals(10, layoutOut.windows().size());
        for (DesktopLayoutSyncPacket.WindowRect w : layoutOut.windows()) {
            assertTrue(w.label().length() <= 32);
        }

        // 2. DesktopPeerSyncPacket (C2S + S2C)
        buf.clear();
        DesktopPeerSyncPacket peerIn = new DesktopPeerSyncPacket(
                null, hugeCjk, false, Float.NaN, Float.NEGATIVE_INFINITY, 100f, -100f, true, true, Float.NaN);
        DesktopPeerSyncPacket.encode(peerIn, buf);
        assertTrue(buf.readableBytes() < VANILLA_C2S_BYTE_LIMIT, "DesktopPeerSyncPacket must fit C2S limit");
        DesktopPeerSyncPacket peerOut = DesktopPeerSyncPacket.decode(buf);
        assertEquals(64, peerOut.peerName().length());
        assertFalse(Character.isHighSurrogate(peerOut.peerName().charAt(peerOut.peerName().length() - 1)));

        // 3. DesktopSnapshotChunkPacket (>16KB chunk must clamp safely and stay under C2S limit)
        buf.clear();
        byte[] hugeChunk = new byte[DesktopSnapshotChunkPacket.MAX_CHUNK_BYTES + 4096];
        for (int i = 0; i < hugeChunk.length; i++) {
            hugeChunk[i] = (byte) (i & 0xFF);
        }
        DesktopSnapshotChunkPacket snapIn = new DesktopSnapshotChunkPacket(99, 1, 16, hugeChunk);
        DesktopSnapshotChunkPacket.encode(snapIn, buf);
        assertTrue(buf.readableBytes() < VANILLA_C2S_BYTE_LIMIT, "DesktopSnapshotChunkPacket must fit C2S limit");
        DesktopSnapshotChunkPacket snapOut = DesktopSnapshotChunkPacket.decode(buf);
        assertEquals(99, snapOut.frameId());
        assertEquals(DesktopSnapshotChunkPacket.MAX_CHUNK_BYTES, snapOut.data().length);

        // 4. DesktopRoomPresencePacket (S2C)
        buf.clear();
        DesktopRoomPresencePacket.encode(new DesktopRoomPresencePacket(null, 42, hugeCjk, true, emojiBoundary), buf);
        DesktopRoomPresencePacket.decode(buf);

        // 5. DesktopWalkStatePacket (C2S + S2C)
        buf.clear();
        DesktopWalkStatePacket.encode(new DesktopWalkStatePacket(true, 1200, null, hugeCjk, true), buf);
        assertTrue(buf.readableBytes() < VANILLA_C2S_BYTE_LIMIT, "DesktopWalkStatePacket must fit C2S limit");
        DesktopWalkStatePacket.decode(buf);

        // 6. AuthorBrushActionPacket (C2S)
        buf.clear();
        AuthorBrushActionPacket.encode(new AuthorBrushActionPacket(
                AuthorBrushActionPacket.Action.EXECUTE_STORY, 7, hugeCjk, emojiBoundary), buf);
        assertTrue(buf.readableBytes() < VANILLA_C2S_BYTE_LIMIT, "AuthorBrushActionPacket must fit C2S limit");
        AuthorBrushActionPacket brushOut = AuthorBrushActionPacket.decode(buf);
        assertEquals(1024, brushOut.strA().length());
        assertTrue(brushOut.strB().length() <= 1024);

        // 7. AuthorFeatureActionPacket (C2S)
        buf.clear();
        AuthorFeatureActionPacket.encode(new AuthorFeatureActionPacket(
                AuthorFeatureActionPacket.Action.ADD_CAUSALITY, 1,
                hugeCjk, emojiBoundary, null, hugeCjk, emojiBoundary), buf);
        assertTrue(buf.readableBytes() < VANILLA_C2S_BYTE_LIMIT, "AuthorFeatureActionPacket must fit C2S limit");
        AuthorFeatureActionPacket featOut = AuthorFeatureActionPacket.decode(buf);
        assertEquals(1024, featOut.strA().length());
        assertEquals("", featOut.strC());

        // 8. WorldCodexActionPacket (C2S)
        buf.clear();
        WorldCodexActionPacket.encode(new WorldCodexActionPacket(
                WorldCodexActionPacket.Action.APPLY_CHAPTER, 0, 55, hugeCjk.repeat(10), emojiBoundary.repeat(10)), buf);
        assertTrue(buf.readableBytes() < VANILLA_C2S_BYTE_LIMIT, "WorldCodexActionPacket must fit C2S limit");
        WorldCodexActionPacket codexOut = WorldCodexActionPacket.decode(buf);
        assertEquals(hugeCjk.repeat(10), codexOut.textA());

        // 9. SeverTraitRequestPacket (C2S)
        buf.clear();
        SeverTraitRequestPacket.encode(new SeverTraitRequestPacket(
                0, 42, null, SeverTraitRequestPacket.ACTION_ITEM_SPECIAL, 1, hugeCjk, Float.NaN), buf);
        assertTrue(buf.readableBytes() < VANILLA_C2S_BYTE_LIMIT, "SeverTraitRequestPacket must fit C2S limit");
        SeverTraitRequestPacket severOut = SeverTraitRequestPacket.decode(buf);
        assertEquals(256, severOut.strParam().length());

        // 10. MonologueToastPacket (S2C)
        buf.clear();
        MonologueToastPacket.encode(new MonologueToastPacket(null), buf);
        MonologueToastPacket.decode(buf);
        buf.clear();
        MonologueToastPacket.encode(new MonologueToastPacket(hugeCjk), buf);
        MonologueToastPacket.decode(buf);

        // 11. StorySubtitlePacket (S2C)
        buf.clear();
        StorySubtitlePacket.encode(new StorySubtitlePacket(hugeCjk, 40, 0, 64, 0, 1, 0, 0, true), buf);
        assertEquals(256, StorySubtitlePacket.decode(buf).subtitle().length());

        // 12. BossBarSplitPacket (S2C)
        buf.clear();
        BossBarSplitPacket.encode(new BossBarSplitPacket(12, hugeCjk, 0.5f, 50f, 50f, 0xABCDEF), buf);
        BossBarSplitPacket.decode(buf);

        // 13. SyncBlockSeverPacket (S2C)
        buf.clear();
        SyncBlockSeverPacket.encode(new SyncBlockSeverPacket(
                new BlockPos(10, 64, -20), 7, 3, 1.5f, 15, hugeCjk, 8, emojiBoundary), buf);
        SyncBlockSeverPacket.decode(buf);

        // 14. SyncBlockUiGraftPacket (S2C)
        buf.clear();
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:chest");
        SyncBlockUiGraftPacket.encode(new SyncBlockUiGraftPacket(
                new BlockPos(1, 2, 3), false, hugeCjk, emojiBoundary, true, true, tag, tag, hugeCjk, hugeCjk, false), buf);
        SyncBlockUiGraftPacket.decode(buf);

        // 15. SyncWorldConceptPacket (S2C)
        buf.clear();
        List<WorldConceptSavedData.ClientPortalPair> portals = new ArrayList<>();
        for (int i = 0; i < 80; i++) {
            portals.add(new WorldConceptSavedData.ClientPortalPair(hugeCjk, i, null, i + 1L));
        }
        List<WorldConceptSavedData.ClientTimeStopZone> zones = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            zones.add(new WorldConceptSavedData.ClientTimeStopZone(emojiBoundary, i, 64.0, -i, 8.0f, 100));
        }
        List<WorldConceptSavedData.ClientStormCloud> clouds = new ArrayList<>();
        for (int i = 0; i < 80; i++) {
            clouds.add(new WorldConceptSavedData.ClientStormCloud(hugeCjk, i, true));
        }
        SyncWorldConceptPacket.encode(new SyncWorldConceptPacket(portals, zones, clouds), buf);
        SyncWorldConceptPacket.decode(buf);

        // 16. AuthorCalligraphyVfxPacket (S2C)
        buf.clear();
        AuthorCalligraphyVfxPacket.encode(new AuthorCalligraphyVfxPacket(
                AuthorCalligraphyVfxPacket.PHASE_DEATH_ENTITY_ASH, 5, uuidA, 123,
                10.5, 64.0, -20.5, 0f, 0f, 1f, 80, 999L, hugeCjk), buf);
        AuthorCalligraphyVfxPacket vfxOut = AuthorCalligraphyVfxPacket.decode(buf);
        assertEquals(128, vfxOut.customText().length());

        // 17. SkyTearSyncPacket (S2C)
        buf.clear();
        SkyTearSyncPacket.encode(new SkyTearSyncPacket(1.0, 80.0, 2.0, false, 200, hugeCjk), buf);
        SkyTearSyncPacket.decode(buf);

        // 18. ConceptSlashPacket (S2C across all 6 spatial slash shader styles)
        for (int style = 0; style <= 5; style++) {
            buf.clear();
            ConceptSlashPacket.encode(new ConceptSlashPacket(
                    10.0, 64.0, -5.0, 1.0f, 0.0f, 0.0f, 0.0f, 1.0f, 0.0f, 6.5f, 0xFF66EEFF, style), buf);
            ConceptSlashPacket decSlash = ConceptSlashPacket.decode(buf);
            assertEquals(style, decSlash.style(), "ConceptSlashPacket style must round-trip cleanly");
        }

        buf.release();
    }

    @Test
    void testConcurrentWireEncodeDecodeStress() throws Exception {
        final int threads = 8;
        final int iterationsPerThread = 2000;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Callable<Integer>> tasks = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final int tid = t;
                tasks.add(() -> {
                    FriendlyByteBuf localBuf = new FriendlyByteBuf(Unpooled.buffer(4096));
                    byte[] rawChunk = new byte[4096];
                    UUID id = new UUID(tid + 1L, 9999L);
                    int ok = 0;
                    try {
                        for (int i = 0; i < iterationsPerThread; i++) {
                            localBuf.clear();
                            int kind = (tid + i) % 5;
                            switch (kind) {
                                case 0 -> {
                                    String label = "Win#" + tid + "_" + i + "_\u5929\u5730\u7384\u9EC4";
                                    DesktopLayoutSyncPacket p = new DesktopLayoutSyncPacket(
                                            0.05f, (i & 1) == 0,
                                            List.of(new DesktopLayoutSyncPacket.WindowRect(0.1f, 0.8f, 0.1f, 0.7f, label))
                                    );
                                    DesktopLayoutSyncPacket.encode(p, localBuf);
                                    assertTrue(localBuf.readableBytes() < VANILLA_C2S_BYTE_LIMIT);
                                    DesktopLayoutSyncPacket dec = DesktopLayoutSyncPacket.decode(localBuf);
                                    assertEquals(PacketWireUtil.clampUtf(label, 32), dec.windows().get(0).label());
                                }
                                case 1 -> {
                                    String name = "Peer_" + tid + "_" + i + "\uD83D\uDE00";
                                    DesktopPeerSyncPacket p = new DesktopPeerSyncPacket(
                                            id, name, false, 0.4f, 0.6f, 0.01f, -0.02f, true, false, 0.5f);
                                    DesktopPeerSyncPacket.encode(p, localBuf);
                                    DesktopPeerSyncPacket dec = DesktopPeerSyncPacket.decode(localBuf);
                                    assertEquals(PacketWireUtil.clampUtf(name, 64), dec.peerName());
                                }
                                case 2 -> {
                                    DesktopSnapshotChunkPacket p = new DesktopSnapshotChunkPacket(i, i % 4, 4, rawChunk);
                                    DesktopSnapshotChunkPacket.encode(p, localBuf);
                                    assertTrue(localBuf.readableBytes() < VANILLA_C2S_BYTE_LIMIT);
                                    DesktopSnapshotChunkPacket dec = DesktopSnapshotChunkPacket.decode(localBuf);
                                    assertEquals(rawChunk.length, dec.data().length);
                                }
                                case 3 -> {
                                    String text = "\u6CD5\u5178\u7AE0\u8282\u5185\u5BB9_" + tid + "_" + i;
                                    WorldCodexActionPacket p = new WorldCodexActionPacket(
                                            WorldCodexActionPacket.Action.APPLY_CHAPTER, i % 3, tid, text, text + "_B");
                                    WorldCodexActionPacket.encode(p, localBuf);
                                    assertTrue(localBuf.readableBytes() < VANILLA_C2S_BYTE_LIMIT);
                                    WorldCodexActionPacket dec = WorldCodexActionPacket.decode(localBuf);
                                    assertEquals(text, dec.textA());
                                }
                                default -> {
                                    String spec = "trait_" + tid + "_" + i;
                                    SeverTraitRequestPacket p = new SeverTraitRequestPacket(
                                            0, i, new BlockPos(tid, 64, i), 12, 0, spec, 1.0f);
                                    SeverTraitRequestPacket.encode(p, localBuf);
                                    SeverTraitRequestPacket dec = SeverTraitRequestPacket.decode(localBuf);
                                    assertEquals(spec, dec.strParam());
                                }
                            }
                            ok++;
                        }
                    } finally {
                        localBuf.release();
                    }
                    return ok;
                });
            }
            List<Future<Integer>> futures = pool.invokeAll(tasks);
            int total = 0;
            for (Future<Integer> f : futures) {
                total += f.get();
            }
            assertEquals(threads * iterationsPerThread, total);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void testDedicatedServerDistSafetyScan() throws IOException {
        Path classesRoot = Paths.get("build", "classes", "java", "main", "com", "abovethememe");
        assertTrue(Files.isDirectory(classesRoot), "Compiled classes directory must exist: " + classesRoot);

        List<String> violations = new ArrayList<>();
        // Rendering adapters share their package with the photo codecs. Check the boundary
        // in both directions: shared photo classes may not link to these adapters either.
        var photoViews = java.util.Set.of("Viewer","PhotoClient","PhotoScreen","PhotoRosterScreen","PhotoAlbumScreen",
                "PhotoShelf","FingerGesture","FingerLayer","GrayRoad","GrayHorizon","Shutter",
                "FilmCapture","FilmDisplay","FilmItemRenderer","FilmVertices","AvatarPlayer",
                "FilmAtlas","FilmObserver","FilmStudio","MobDisplay","RideDisplay","InkDisplay",
                "FilmDraws","FilmPaint","FilmPrint","FilmCanvas",
                "PistonDisplay","PropDisplay","BladeDisplay","SparkDisplay","SparkRecorder",
                "PhotoBookmarks","PhotoJournalScreen","PhotoView","PhotoFinder","PhotoRain","PhotoSky",
                "PhotoRenderColumns","PhotoWindow","PhotoFade","PhotoPlayback","PhotoPlate","PhotoPass",
                "PhotoCrossing","PhotoPane","PhotoRipple","SkinExposure","ArchivePrints","ThreadGlass");
        try (Stream<Path> walk = Files.walk(classesRoot)) {
            List<Path> classFiles = walk.filter(p -> p.toString().endsWith(".class")).toList();
            assertFalse(classFiles.isEmpty(), "Expected compiled .class files under " + classesRoot);

            for (Path cls : classFiles) {
                String rel = classesRoot.relativize(cls).toString().replace('\\', '/');
                if (rel.startsWith("client/")
                        || rel.startsWith("mixin/client/")
                        || rel.startsWith("desktop/")
                        || rel.contains("$ClientHandler")
                        || rel.startsWith("item/MinedEntityBlockItem")) {
                    continue;
                }
                byte[] bytes = Files.readAllBytes(cls);
                // BlockMechanicManager intentionally uses Class.forName("net.minecraft.client.renderer.chunk.RenderChunkRegion")
                // guarded by FMLEnvironment.dist.isClient(). All other non-client classes must never reference client/AWT Robot.
                String latin1 = new String(bytes, StandardCharsets.ISO_8859_1);
                boolean photoView = rel.startsWith("photo/") &&
                        photoViews.contains(rel.substring(6).split("[$.]",2)[0]);
                boolean extension = rel.equals("photo/FilmItem$1.class");
                if (!photoView && !extension) {
                    for (var view : photoViews) {
                        if (latin1.contains("com/abovethememe/photo/" + view))
                            violations.add(rel + " links to client view " + view);
                    }
                }
                boolean flightView = rel.equals("network/FlightVisualPacket$Client.class")
                        || rel.equals("network/FlightRhythmPacket$Trail$Client.class");
                if (flightView) {
                    var parent = classesRoot.resolve(rel.replace("$Client.class",".class"));
                    assertTrue(new String(Files.readAllBytes(parent),StandardCharsets.ISO_8859_1)
                            .contains("net/minecraftforge/fml/DistExecutor"),"Missing side guard on " + parent);
                }
                if (!photoView && !extension && !flightView
                        && !rel.equals("core/conceptknife/BlockMechanicManager.class")
                        && latin1.contains("net/minecraft/client/")) {
                    violations.add(rel + " references net/minecraft/client/");
                }
                if (latin1.contains("java/awt/Robot")) {
                    violations.add(rel + " references java/awt/Robot");
                }
            }
        }
        assertTrue(violations.isEmpty(), "Dedicated-server dist-safety violations found:\n" + String.join("\n", violations));
    }

    @Test
    void testUniversalSkillNbtPacketsAndConstantPoolConcurrency() throws Exception {
        final int threads = 8;
        final int iterationsPerThread = 2000;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Callable<Integer>> tasks = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final int tid = t;
                tasks.add(() -> {
                    FriendlyByteBuf localBuf = new FriendlyByteBuf(Unpooled.buffer(2048));
                    int ok = 0;
                    try {
                        for (int i = 0; i < iterationsPerThread; i++) {
                            localBuf.clear();
                            int mode = (tid + i) % 3;
                            if (mode == 0) {
                                int style = i % 6;
                                float rad = 4.0f + (i % 6);
                                ConceptSlashPacket p = new ConceptSlashPacket(
                                        tid * 12.5, 64.0 + (i % 20), -tid * 8.0,
                                        0.0f, 1.0f, 0.0f, 1.0f, 0.0f, 0.0f,
                                        rad, 0xFFAA33FF, style);
                                ConceptSlashPacket.encode(p, localBuf);
                                ConceptSlashPacket dec = ConceptSlashPacket.decode(localBuf);
                                assertEquals(style, dec.style());
                            } else if (mode == 1) {
                                String param = switch (i % 5) {
                                    case 0 -> "combat_law:attack";
                                    case 1 -> "combat_law:defense";
                                    case 2 -> "combat_law:invuln";
                                    case 3 -> "ModMeta.SubTag.ManaFlux_" + i;
                                    default -> "synched:com.example.Boss#PHASE";
                                };
                                SeverTraitRequestPacket p = new SeverTraitRequestPacket(
                                        0, i + 1, new BlockPos(tid, 70, i),
                                        SeverTraitRequestPacket.ACTION_MOD_NBT_TRAIT, 0, param, 1.0f);
                                SeverTraitRequestPacket.encode(p, localBuf);
                                SeverTraitRequestPacket dec = SeverTraitRequestPacket.decode(localBuf);
                                assertEquals(param, dec.strParam());
                            } else {
                                String title = "\u5168\u6A21\u7EC4\u9996\u9886_" + tid + "_" + i;
                                BossBarSplitPacket p = new BossBarSplitPacket(
                                        i + 1, title, 0.5f, 120.0f, 240.0f, 0xFFCC44FF);
                                BossBarSplitPacket.encode(p, localBuf);
                                int len1 = localBuf.readableBytes();
                                BossBarSplitPacket dec = BossBarSplitPacket.decode(localBuf);
                                assertNotNull(dec);
                                localBuf.clear();
                                BossBarSplitPacket.encode(dec, localBuf);
                                assertEquals(len1, localBuf.readableBytes());
                            }
                            ok++;
                        }
                    } finally {
                        localBuf.release();
                    }
                    return ok;
                });
            }
            List<Future<Integer>> futures = pool.invokeAll(tasks);
            int total = 0;
            for (Future<Integer> f : futures) {
                total += f.get();
            }
            assertEquals(threads * iterationsPerThread, total);
        } finally {
            pool.shutdownNow();
        }
    }
}
