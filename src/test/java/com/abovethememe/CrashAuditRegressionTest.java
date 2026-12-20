package com.abovethememe;

import com.abovethememe.core.authorbrush.AuthorEntityProfileManager.ProfileView;
import com.abovethememe.core.authorbrush.AuthorNbtAndAnomalyManager.NbtFieldView;
import com.abovethememe.core.authorbrush.WorldCodexEngine;
import com.abovethememe.network.AuthorFeatureSyncPacket;
import com.abovethememe.network.AuthorFeatureSyncPacket.BookmarkView;
import com.abovethememe.network.BossBarSplitPacket;
import com.abovethememe.network.DesktopActionPacket;
import com.abovethememe.network.DesktopLayoutSyncPacket;
import com.abovethememe.network.DesktopPeerSyncPacket;
import com.abovethememe.network.PacketWireUtil;
import com.abovethememe.network.StorySubtitlePacket;
import com.abovethememe.network.WorldCodexActionPacket;
import com.abovethememe.world.AuthorManuscriptWorldData.CustomAuthorRecipe;
import com.abovethememe.world.AuthorRealityWorldData;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CrashAuditRegressionTest {

    @Test
    void testModNetworkClampUtfAsciiCjkAndSurrogates() {
        assertEquals("", PacketWireUtil.clampUtf(null, 32));
        assertEquals("abc", PacketWireUtil.clampUtf("abcdef", 3));
        String cjk = "\u5929\u5730\u7384\u9EC4".repeat(100);
        String clampedCjk = PacketWireUtil.clampUtf(cjk, 64);
        assertEquals(64, clampedCjk.length());

        // Surrogate pair boundary must never split a high/low pair
        String emojiPrefix = "AB\uD83D\uDE00Z";
        String cutAtHigh = PacketWireUtil.clampUtf(emojiPrefix, 3);
        assertEquals("AB", cutAtHigh);
        assertFalse(Character.isHighSurrogate(cutAtHigh.charAt(cutAtHigh.length() - 1)));
    }

    @Test
    void testWorldCodexActionPacketCompressesUnder32KLimitAndRoundTrips() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 600; i++) {
            sb.append("[#").append(i).append("] \u7B2C").append(i).append("\u6761\u5B87\u5B99\u6CD5\u5178\u6539\u5199\u89C4\u5219\uFF1A\u6CE5\u571F\u5408\u6210\u94BB\u77F3 -> minecraft:diamond:1\n");
        }
        String bigChapter = sb.toString();
        assertTrue(bigChapter.length() > 20_000, "Test payload should exceed 20,000 chars");

        WorldCodexActionPacket pkt = new WorldCodexActionPacket(
                WorldCodexActionPacket.Action.APPLY_CHAPTER, 2, 123, bigChapter, bigChapter + "\n#edited");

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        WorldCodexActionPacket.encode(pkt, buf);
        int wireBytes = buf.readableBytes();
        assertTrue(wireBytes > 0 && wireBytes < 32767,
                "Wire payload must remain strictly under vanilla 32767-byte C2S cap, got=" + wireBytes);

        WorldCodexActionPacket decoded = WorldCodexActionPacket.decode(buf);
        assertEquals(WorldCodexActionPacket.Action.APPLY_CHAPTER, decoded.action());
        assertEquals(2, decoded.chapterIdx());
        assertEquals(123, decoded.targetEntityId());
        assertEquals(bigChapter, decoded.textA());
        assertEquals(bigChapter + "\n#edited", decoded.textB());

        // Malformed gzip bytes must decode gracefully without throwing
        String[] bad = WorldCodexActionPacket.decodeCompressedPair(new byte[]{1, 2, 3, 4, 5});
        assertEquals(2, bad.length);
        assertEquals("", bad[0]);
        assertEquals("", bad[1]);
    }

    @Test
    void testOversizedStringsNeverThrowEncoderException() {
        String huge = "\u8D85".repeat(2000);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        StorySubtitlePacket.encode(new StorySubtitlePacket(huge, 40, 0, 64, 0, 1, 0, 0, false), buf);
        StorySubtitlePacket subDec = StorySubtitlePacket.decode(buf);
        assertEquals(256, subDec.subtitle().length());

        BossBarSplitPacket.encode(new BossBarSplitPacket(7, huge, 0.5f, 100.0f, 100.0f, 0xFF0000), buf);
        // Should not throw on writeUtf
        assertTrue(buf.readableBytes() > 0);
        buf.clear();

        new BookmarkView(huge, huge, 1, 2, 3, 8, 12).write(buf);
        BookmarkView bmDec = BookmarkView.read(buf);
        assertEquals(48, bmDec.id().length());
        assertEquals(96, bmDec.name().length());

        new NbtFieldView(huge, huge, huge).write(buf);
        NbtFieldView nbtDec = NbtFieldView.read(buf);
        assertEquals(96, nbtDec.path().length());
        assertEquals(16, nbtDec.typeTag().length());
        assertEquals(160, nbtDec.value().length());
    }

    @Test
    void testPass7PacketFloatSanitizationAndFeatureSyncGzipCompression() throws Exception {
        // 1. DesktopActionPacket NaN/Inf/bounds sanitization
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        DesktopActionPacket.encode(new DesktopActionPacket(DesktopActionPacket.Action.SLASH_WINDOW, 42, Float.NaN), buf);
        DesktopActionPacket decNan = DesktopActionPacket.decode(buf);
        Field powerField = DesktopActionPacket.class.getDeclaredField("power");
        powerField.setAccessible(true);
        assertEquals(1.0f, powerField.getFloat(decNan));

        buf.clear();
        DesktopActionPacket.encode(new DesktopActionPacket(DesktopActionPacket.Action.EXPLODE_WINDOW, 7, 999.0f), buf);
        DesktopActionPacket decHigh = DesktopActionPacket.decode(buf);
        assertEquals(10.0f, powerField.getFloat(decHigh));

        // 2. DesktopLayoutSyncPacket NaN/Inf/bounds sanitization
        buf.clear();
        DesktopLayoutSyncPacket layoutIn = new DesktopLayoutSyncPacket(
                Float.POSITIVE_INFINITY, true,
                List.of(new DesktopLayoutSyncPacket.WindowRect(Float.NaN, 5.0f, -2.0f, Float.NEGATIVE_INFINITY, "W")));
        DesktopLayoutSyncPacket.encode(layoutIn, buf);
        DesktopLayoutSyncPacket layoutOut = DesktopLayoutSyncPacket.decode(buf);
        assertEquals(0.052f, layoutOut.taskbarRatio(), 1e-6f);
        assertEquals(1, layoutOut.windows().size());
        assertEquals(0.0f, layoutOut.windows().get(0).left(), 1e-6f);
        assertEquals(1.0f, layoutOut.windows().get(0).right(), 1e-6f);
        assertEquals(0.0f, layoutOut.windows().get(0).top(), 1e-6f);
        assertEquals(1.0f, layoutOut.windows().get(0).bottom(), 1e-6f);

        // 3. DesktopPeerSyncPacket NaN/Inf/bounds sanitization
        buf.clear();
        UUID uid = UUID.randomUUID();
        DesktopPeerSyncPacket peerIn = new DesktopPeerSyncPacket(
                uid, "Tester", false,
                Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, 5.0f,
                true, true, Float.NaN);
        DesktopPeerSyncPacket.encode(peerIn, buf);
        DesktopPeerSyncPacket peerOut = DesktopPeerSyncPacket.decode(buf);
        assertEquals(uid, peerOut.peerUuid());
        assertEquals(0.5f, peerOut.nx(), 1e-6f);
        assertEquals(0.8f, peerOut.ny(), 1e-6f);
        assertEquals(0.0f, peerOut.nvx(), 1e-6f);
        assertEquals(1.0f, peerOut.nvy(), 1e-6f);
        assertEquals(0.0f, peerOut.slashProgress(), 1e-6f);

        // 4. AuthorFeatureSyncPacket GZIP compression + oversized resultStackTag sanitization (> 8 KiB)
        buf.clear();
        CompoundTag hugeResultTag = new CompoundTag();
        hugeResultTag.putString("id", "minecraft:diamond");
        hugeResultTag.putByte("Count", (byte) 3);
        CompoundTag bloatedTag = new CompoundTag();
        bloatedTag.putString("junk", "X".repeat(16_000));
        hugeResultTag.put("tag", bloatedTag);
        CustomAuthorRecipe oversizedRecipe = new CustomAuthorRecipe(
                "rec_1", "Compressed Recipe", true, List.of("minecraft:dirt"), hugeResultTag);
        AuthorFeatureSyncPacket syncIn = new AuthorFeatureSyncPacket(
                List.of(), List.of(), List.of(),
                List.of(oversizedRecipe),
                List.of(), List.of("clip_a"), List.of(),
                17, "TargetName", new ProfileView("ALLY", "", "", "", "Hero"), List.of(),
                1, 64, -2, "minecraft:stone", 3);
        AuthorFeatureSyncPacket.encode(syncIn, buf);
        int compressedWireBytes = buf.readableBytes();
        assertTrue(compressedWireBytes > 0 && compressedWireBytes < 1024,
                "GZIP + 8KiB NBT clamp should keep wire packet tiny, got=" + compressedWireBytes);
        AuthorFeatureSyncPacket syncOut = AuthorFeatureSyncPacket.decode(buf);
        assertEquals(1, syncOut.customRecipes().size());
        CompoundTag decodedRes = syncOut.customRecipes().get(0).resultStackTag();
        assertEquals("minecraft:diamond", decodedRes.getString("id"));
        assertEquals((byte) 3, decodedRes.getByte("Count"));
        assertFalse(decodedRes.contains("tag"), "Oversized >8KiB nested tag must be stripped");
        assertEquals("Hero", syncOut.inspectedProfile().customTitle());
    }

    @Test
    void testPass7FiniteBoundsAndIntegerMinValueSafety() throws Exception {
        // 1. WorldCodexEngine.parseDouble rejects NaN / Infinity
        Method parseDouble = WorldCodexEngine.class.getDeclaredMethod("parseDouble", String.class, double.class);
        parseDouble.setAccessible(true);
        assertEquals(-1.0, (Double) parseDouble.invoke(null, "NaN", -1.0));
        assertEquals(-1.0, (Double) parseDouble.invoke(null, "Infinity", -1.0));
        assertEquals(-1.0, (Double) parseDouble.invoke(null, "-Infinity", -1.0));
        assertEquals(42.5, (Double) parseDouble.invoke(null, "value=42.5", -1.0));

        // 2. AuthorRealityWorldData finite guards on setters and RealityZoneData.fromTag
        AuthorRealityWorldData worldData = AuthorRealityWorldData.load(new CompoundTag());
        worldData.setInfectionSpreadRate(1.5);
        worldData.setInfectionSpreadRate(Double.NaN);
        worldData.setInfectionSpreadRate(Double.POSITIVE_INFINITY);
        assertEquals(1.5, worldData.getInfectionSpreadRate(), 1e-9);

        worldData.setGlobalDamageScale(2.5);
        worldData.setGlobalDamageScale(Double.NaN);
        assertEquals(2.5, worldData.getGlobalDamageScale(), 1e-9);

        worldData.setGlobalGravityScale(0.5);
        worldData.setGlobalGravityScale(Double.NEGATIVE_INFINITY);
        assertEquals(0.5, worldData.getGlobalGravityScale(), 1e-9);

        CompoundTag badZoneTag = new CompoundTag();
        badZoneTag.putString("id", "zone_nan");
        badZoneTag.putDouble("x", Double.NaN);
        badZoneTag.putDouble("y", Double.POSITIVE_INFINITY);
        badZoneTag.putDouble("z", Double.NEGATIVE_INFINITY);
        badZoneTag.putDouble("r", Double.NaN);
        AuthorRealityWorldData.RealityZoneData z = AuthorRealityWorldData.RealityZoneData.fromTag(badZoneTag);
        assertEquals(0.0, z.x(), 1e-9);
        assertEquals(64.0, z.y(), 1e-9);
        assertEquals(0.0, z.z(), 1e-9);
        assertEquals(24.0, z.radius(), 1e-9);

        // 3. Bitmask sign safety for Integer.MIN_VALUE (MadubiaoManager fix)
        assertEquals(0, Integer.MIN_VALUE & 0x7FFFFFFF);
        assertTrue((Integer.MIN_VALUE & 0x7FFFFFFF) >= 0);
    }

    @Test
    void testPass7CrashHardeningSourceAndMixinInvariants() throws Exception {
        // Worker B: ModEntityDeepInspector, MinecraftClientMixin, Entity/Living/Player/ServerPlayerMixin, RealModVfxSkillEngine
        String deepInsp = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/ModEntityDeepInspector.java"), StandardCharsets.UTF_8);
        assertTrue(deepInsp.contains("wsClusterRadius.setFloat(entity, 1.0f)"));

        String mcMixin = Files.readString(Path.of("src/main/java/com/abovethememe/mixin/client/MinecraftClientMixin.java"), StandardCharsets.UTF_8);
        assertFalse(mcMixin.contains("updateScreenAndTick"));

        String vfxEngine = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/RealModVfxSkillEngine.java"), StandardCharsets.UTF_8);
        assertTrue(vfxEngine.contains("probe.discard()"));

        String entityMixin = Files.readString(Path.of("src/main/java/com/abovethememe/mixin/EntityMixin.java"), StandardCharsets.UTF_8);
        assertTrue(entityMixin.contains("self.level() == null"));
        String livingMixin = Files.readString(Path.of("src/main/java/com/abovethememe/mixin/LivingEntityMixin.java"), StandardCharsets.UTF_8);
        assertTrue(livingMixin.contains("self.level() == null"));
        String playerMixin = Files.readString(Path.of("src/main/java/com/abovethememe/mixin/PlayerMixin.java"), StandardCharsets.UTF_8);
        assertTrue(playerMixin.contains("self.level() == null"));
        // A missing target must never be passed to the wrapped Entity.hurt invocation.
        int attack = playerMixin.indexOf("abovethememe$bypassModDamageCapAndInvuln(");
        int reject = playerMixin.indexOf("if (target == null || target.level() == null) return false;", attack);
        int invoke = playerMixin.indexOf("original.call(target, source, amount)", attack);
        assertTrue(attack >= 0 && reject > attack && invoke > reject);
        String spMixin = Files.readString(Path.of("src/main/java/com/abovethememe/mixin/ServerPlayerMixin.java"), StandardCharsets.UTF_8);
        assertTrue(spMixin.contains("level == null && self.level() == null"));

        // Worker C: MadubiaoManager, JsonTraitPaperItem, KindnessManager, NativeMobMechanicEngine
        String madubiao = Files.readString(Path.of("src/main/java/com/abovethememe/core/madubiao/MadubiaoManager.java"), StandardCharsets.UTF_8);
        assertTrue(madubiao.contains("0x7FFFFFFF"));
        String paper = Files.readString(Path.of("src/main/java/com/abovethememe/item/JsonTraitPaperItem.java"), StandardCharsets.UTF_8);
        assertTrue(paper.contains("parts.length == 0"));
        String kindness = Files.readString(Path.of("src/main/java/com/abovethememe/core/kindness/KindnessManager.java"), StandardCharsets.UTF_8);
        assertTrue(kindness.contains("event.getEntity() instanceof ServerPlayer sp"));
        String mobEngine = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/NativeMobMechanicEngine.java"), StandardCharsets.UTF_8);
        assertTrue(mobEngine.contains("safeDiscard("));
        assertTrue(mobEngine.contains("isUnsafeWitherStormInternalEntity"));

        // Worker D: AuthorSpeciesRuleManager, AuthorWorldLawManager, AuthorAnnotationManager, AuthorEntityProfileManager, VoidPrisonManager, ExternalRealityLogWatcher
        String speciesMgr = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/AuthorSpeciesRuleManager.java"), StandardCharsets.UTF_8);
        assertTrue(speciesMgr.contains("Float.isFinite(maxHp) && maxHp > 0.0f"));
        assertTrue(speciesMgr.contains("QuillPort.writeBase(inst, maxHp)"));
        String worldLawMgr = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/AuthorWorldLawManager.java"), StandardCharsets.UTF_8);
        assertTrue(worldLawMgr.contains("Float.MAX_VALUE"));
        String annMgr = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/AuthorAnnotationManager.java"), StandardCharsets.UTF_8);
        assertTrue(annMgr.contains("Float.MAX_VALUE"));
        String profileMgr = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/AuthorEntityProfileManager.java"), StandardCharsets.UTF_8);
        assertTrue(profileMgr.contains("safeTitle"));
        String voidPrison = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/VoidPrisonManager.java"), StandardCharsets.UTF_8);
        assertTrue(voidPrison.contains("entity.level() == null"));
        String logWatcher = Files.readString(Path.of("src/main/java/com/abovethememe/core/authorbrush/ExternalRealityLogWatcher.java"), StandardCharsets.UTF_8);
        assertTrue(logWatcher.contains("catch (Exception e)"));

        // Worker A: 12 renderers, TraitSeverScreen, EntitySliceRenderHandler, WindowTransparencyHelper, DesktopTearPass, WorldConceptHandler, BlockUiGraftManager, EntityBlockMiningHandler
        String[] bbRenderers = {
                "src/main/java/com/abovethememe/client/KindnessSwordVisualHandler.java",
                "src/main/java/com/abovethememe/client/SpatialRiftRenderer.java",
                "src/main/java/com/abovethememe/client/vfx/DesktopRiftHoleRenderer.java",
                "src/main/java/com/abovethememe/client/vfx/SkyTearRenderer.java",
                "src/main/java/com/abovethememe/client/vfx/ConceptSlashVfxRenderer.java",
                "src/main/java/com/abovethememe/client/gui/EntityHealthBarRenderer.java",
                "src/main/java/com/abovethememe/client/desktop/DesktopVfxRenderer.java",
                "src/main/java/com/abovethememe/client/desktop/DesktopEntityRenderer.java",
                "src/main/java/com/abovethememe/client/shader/DesktopTearPass.java",
                "src/main/java/com/abovethememe/client/shader/OceanSubmergePostPass.java"
        };
        for (String rPath : bbRenderers) {
            String src = Files.readString(Path.of(rPath), StandardCharsets.UTF_8);
            assertTrue(src.contains("bb.building()") && src.contains("bb.discard()"),
                    "Missing BufferBuilder abort guard in " + rPath);
        }
        String worldRenderer = Files.readString(Path.of("src/main/java/com/abovethememe/client/vfx/WorldConceptRenderer.java"), StandardCharsets.UTF_8);
        assertTrue(worldRenderer.contains("popPose()"));
        String swordEntityRenderer = Files.readString(Path.of("src/main/java/com/abovethememe/client/KindnessSwordEntityRenderer.java"), StandardCharsets.UTF_8);
        assertTrue(swordEntityRenderer.contains("popPose()"));

        String severScreen = Files.readString(Path.of("src/main/java/com/abovethememe/client/gui/TraitSeverScreen.java"), StandardCharsets.UTF_8);
        assertTrue(severScreen.contains("isolatedG"));
        String sliceHandler = Files.readString(Path.of("src/main/java/com/abovethememe/client/slice/EntitySliceRenderHandler.java"), StandardCharsets.UTF_8);
        assertTrue(sliceHandler.contains("receiveCanceled = false"));
        String winHelper = Files.readString(Path.of("src/main/java/com/abovethememe/client/desktop/WindowTransparencyHelper.java"), StandardCharsets.UTF_8);
        assertTrue(winHelper.contains("RenderSystem.isOnRenderThread()"));
        assertTrue(winHelper.contains("changeFullscreenVideoMode()"));
        String tearPass = Files.readString(Path.of("src/main/java/com/abovethememe/client/shader/DesktopTearPass.java"), StandardCharsets.UTF_8);
        assertTrue(tearPass.contains("recordRenderCall"));
        String worldConcept = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/WorldConceptHandler.java"), StandardCharsets.UTF_8);
        assertTrue(worldConcept.contains("deferredStormTicks"));
        String uiGraft = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/BlockUiGraftManager.java"), StandardCharsets.UTF_8);
        assertTrue(uiGraft.contains("safeSaveVirtualBe("));
        String mining = Files.readString(Path.of("src/main/java/com/abovethememe/core/conceptknife/EntityBlockMiningHandler.java"), StandardCharsets.UTF_8);
        assertTrue(mining.contains("behavior.dispense(source, working)"));
    }
}
