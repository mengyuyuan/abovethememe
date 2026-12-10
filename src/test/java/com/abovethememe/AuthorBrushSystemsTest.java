package com.abovethememe;

import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.core.authorbrush.AuthorElementalSpellManager;
import com.abovethememe.core.authorbrush.CalligraphyDeathLedger;
import com.abovethememe.core.authorbrush.StoryDictionary;
import com.abovethememe.core.authorbrush.StoryScriptCompiler;
import com.abovethememe.core.authorbrush.StoryScriptCompiler.ActionKind;
import com.abovethememe.core.authorbrush.WorldCodexEngine;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import com.abovethememe.world.AuthorManuscriptWorldData;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AuthorBrushSystemsTest {

    @Test
    void testExtendedAnnotationFlagsParsing() {
        String note = "\u5f15\u96f7 \u70c8\u7130 \u5438\u8840 \u7834\u7532 \u6c89\u91cd \u8f7b\u76c8 \u4e0d\u673d "
                + "\u53ef\u98df\u7528 \u6c38\u4e0d\u6d88\u8017 \u5f52\u4f4d \u9632\u6bc1 \u53f3\u952e\u5267\u672c";
        int all = AuthorAnnotationManager.parseFlags(note);
        assertTrue((all & AuthorAnnotationManager.FLAG_LIGHTNING) != 0);
        assertTrue((all & AuthorAnnotationManager.FLAG_FLAME) != 0);
        assertTrue((all & AuthorAnnotationManager.FLAG_LIFESTEAL) != 0);
        assertTrue((all & AuthorAnnotationManager.FLAG_PIERCE) != 0);
        assertTrue((all & AuthorAnnotationManager.FLAG_HEAVY) != 0);
        assertTrue((all & AuthorAnnotationManager.FLAG_SWIFT) != 0);
        assertTrue((all & AuthorAnnotationManager.FLAG_IMMORTAL) != 0);
        assertTrue((all & AuthorAnnotationManager.FLAG_EDIBLE) != 0);
        assertTrue((all & AuthorAnnotationManager.FLAG_INFINITE) != 0);
        assertTrue((all & AuthorAnnotationManager.FLAG_SOULBOUND) != 0);
        assertTrue((all & AuthorAnnotationManager.FLAG_SCRIPT_ITEM) != 0);

        List<String> desc = AuthorAnnotationManager.describeFlags(all | AuthorAnnotationManager.FLAG_CUSTOM_ANOMALY);
        assertEquals(12, desc.size());
        assertTrue(desc.contains("\u4e07\u7269\u53ef\u98df"));
        assertTrue(desc.contains("\u6c38\u4e0d\u6d88\u8017"));
        assertTrue(desc.contains("\u5f52\u4f4d\u9632\u6bc1"));
    }

    @Test
    void testAuthorManuscriptWorldDataAndSpeciesRuleRoundTrip() {
        AuthorManuscriptWorldData data = new AuthorManuscriptWorldData();
        data.addCausalityRule(new AuthorManuscriptWorldData.CausalityRule(
                "c1", "TestCausality", "EXPLOSION", "minecraft:creeper", "CANCEL_FIREWORK_LOOT", "minecraft:diamond", true));
        data.addBookmark(new AuthorManuscriptWorldData.ChapterBookmark(
                "b1", "BookmarkAlpha", "minecraft:overworld", 10, 64, -5, 6,
                List.of(new AuthorManuscriptWorldData.SavedBlockSnapshot(10, 64, -5, new CompoundTag(), null))));
        data.putBlockAnnotation(new AuthorManuscriptWorldData.BlockAnnotation(
                "minecraft:overworld", new BlockPos(1, 2, 3), "INDESTRUCTIBLE", "Wall", UUID.randomUUID(), new ListTag()));

        CompoundTag itemTag = new CompoundTag();
        itemTag.putString("id", "minecraft:diamond");
        itemTag.putByte("Count", (byte) 2);
        data.addCustomRecipe(new AuthorManuscriptWorldData.CustomAuthorRecipe(
                "r1", "DirtToDiamond", true, List.of("minecraft:dirt", "minecraft:dirt"), itemTag));
        data.addDropOverride(new AuthorManuscriptWorldData.DropOverrideRule(
                "d1", "ENTITY", "minecraft:zombie", itemTag, 1.0f, true));
        data.addOrUpdateCustomAnomaly(new AuthorManuscriptWorldData.CustomAnomalyArchiveRecord(
                "OOB-999", "TimeWatch", "META", 0xC83E37, "Surface", "Truth", "minecraft:clock",
                AuthorAnnotationManager.FLAG_SOULBOUND | AuthorAnnotationManager.FLAG_CUSTOM_ANOMALY, "TestScript"));
        data.putSpeciesRule(new AuthorManuscriptWorldData.SpeciesRule(
                "minecraft:zombie", 120.0f, 0.35, 6.0, "ALLY", "OFF", "DEFAULT", "", "minecraft:diamond", true));

        CompoundTag saved = data.save(new CompoundTag());
        AuthorManuscriptWorldData loaded = AuthorManuscriptWorldData.load(saved);

        assertEquals(1, loaded.getCausalityRules().size());
        assertEquals("c1", loaded.getCausalityRules().get(0).id());
        assertEquals(1, loaded.getBookmarks().size());
        assertEquals("BookmarkAlpha", loaded.getBookmarks().get(0).name());
        assertNotNull(loaded.getBlockAnnotation("minecraft:overworld", new BlockPos(1, 2, 3)));
        assertEquals(1, loaded.getCustomRecipes().size());
        assertEquals(1, loaded.getDropOverrides().size());
        assertEquals(1, loaded.getCustomAnomalies().size());
        assertEquals("OOB-999", loaded.getCustomAnomalies().get(0).code());

        var sr = loaded.getSpeciesRule("minecraft:zombie");
        assertNotNull(sr);
        assertEquals(120.0f, sr.maxHpOverride(), 0.01f);
        assertEquals("ALLY", sr.role());
        assertEquals("OFF", sr.sunBurn());
        assertTrue(sr.blockHeal());
    }

    @Test
    void testWorldCodexValidationAcrossAllChapters() {
        var r0 = WorldCodexEngine.validateChapterText(0,
                "# comment\n\u91cd\u529b\u7cfb\u6570 = 0.25\nbad_line_without_eq");
        assertEquals(1, r0.validRules());
        assertEquals(1, r0.unknownLines());

        var r1 = WorldCodexEngine.validateChapterText(1,
                "[\u751f\u7269] minecraft:zombie | \u751f\u547d\u4e0a\u9650=120\n[\u4e2a\u4f53] test\n[NBT] Health = 20");
        assertEquals(3, r1.validRules());
        assertEquals(0, r1.unknownLines());

        var r2 = WorldCodexEngine.validateChapterText(2,
                "[\u5408\u6210] dirt + dirt -> diamond\n[\u6389\u843d:\u751f\u7269] zombie -> diamond\n[\u526f\u624b\u7269\u54c1] stick\n[\u65b9\u5757] 1,2,3");
        assertEquals(4, r2.validRules());
        assertEquals(0, r2.unknownLines());

        var r3 = WorldCodexEngine.validateChapterText(3,
                "[\u7981\u5237\u602a] spore\n[\u89c4\u5219] keepInventory = true");
        assertEquals(2, r3.validRules());
        assertEquals(0, r3.unknownLines());

        var r4 = WorldCodexEngine.validateChapterText(4,
                "[\u56e0\u679c] \u6d4b\u8bd5 | \u5f53 \u602a\u6253\u6211(hostile) -> \u6539\u4e3a\u6cbb\u7597() | \u542f\u7528=\u662f");
        assertEquals(1, r4.validRules());
        assertEquals(0, r4.unknownLines());

        var r5 = WorldCodexEngine.validateChapterText(5,
                "[#0001] [DEATH] Zombie died\n[\u5b9e\u5f55\u4e8b\u4ef6 #101] Sheep died");
        assertEquals(2, r5.validRules());
        assertEquals(0, r5.unknownLines());
    }

    @Test
    void testOmnipotentStoryScriptCompiler() {
        assertEquals(64, StoryDictionary.parseChineseNumber("\u4e00\u7ec4\u94bb\u77f3", 1));
        assertEquals(128, StoryDictionary.parseChineseNumber("\u4e24\u7ec4", 1));
        assertEquals(25, StoryDictionary.parseChineseNumber("\u4e8c\u5341\u4e94\u4e2a", 1));

        // Give 64 diamonds
        var bGive = StoryScriptCompiler.compile("\u7ed9\u621164\u4e2a\u94bb\u77f3");
        assertEquals(1, bGive.size());
        assertTrue(bGive.get(0).understood());
        assertEquals(ActionKind.GIVE_ITEM, bGive.get(0).actions().get(0).kind());
        assertEquals("minecraft:diamond", bGive.get(0).actions().get(0).paramA());
        assertEquals(64, bGive.get(0).actions().get(0).intParam());

        // Full netherite gear set
        var bSet = StoryScriptCompiler.compile("\u7ed9\u6211\u5168\u5957\u4e0b\u754c\u5408\u91d1\u88c5\u5907");
        assertEquals(ActionKind.GIVE_ITEM, bSet.get(0).actions().get(0).kind());
        assertEquals("SET_NETHERITE", bSet.get(0).actions().get(0).paramA());

        // Flight + invulnerability + strength/speed buffs + 50 XP levels
        var bSelf = StoryScriptCompiler.compile("\u8ba9\u6211\u98de\u884c\u4e14\u5f00\u542f\u65e0\u654c\uff0c\u7ed9\u6211\u529b\u91cf5\u548c\u901f\u5ea63\uff0c\u5347\u523050\u7ea7");
        assertEquals(3, bSelf.size());
        assertTrue(bSelf.get(0).actions().stream().anyMatch(a -> a.kind() == ActionKind.TOGGLE_FLIGHT && a.boolParam()));
        assertTrue(bSelf.get(0).actions().stream().anyMatch(a -> a.kind() == ActionKind.SET_INVULNERABLE && a.boolParam()));
        assertTrue(bSelf.get(1).actions().stream().anyMatch(a -> a.kind() == ActionKind.APPLY_BUFF && "minecraft:strength".equals(a.paramA()) && a.intParam() == 5));
        assertTrue(bSelf.get(1).actions().stream().anyMatch(a -> a.kind() == ActionKind.APPLY_BUFF && "minecraft:speed".equals(a.paramA()) && a.intParam() == 3));
        assertTrue(bSelf.get(2).actions().stream().anyMatch(a -> a.kind() == ActionKind.GIVE_XP && a.intParam() == 50));

        // Vortex + Explosion + Kill hostiles
        var bCombat = StoryScriptCompiler.compile("\u9ed1\u6d1e\u541e\u566c\u5468\u56f4\u602a\u7269\uff0c\u524d\u65b9\u5f15\u7206\u5927\u7206\u70b8\uff0c\u79d2\u6740\u5468\u56f4\u602a\u7269");
        assertEquals(ActionKind.ELEMENTAL_STORM, bCombat.get(0).actions().get(0).kind());
        assertEquals(ActionKind.EXPLOSION, bCombat.get(1).actions().get(0).kind());
        assertEquals(ActionKind.NARRATIVE_KILL, bCombat.get(2).actions().get(0).kind());

        // Dimension & structure teleport
        var bDim = StoryScriptCompiler.compile("\u53bb\u4e0b\u754c");
        assertEquals(ActionKind.TELEPORT_DIMENSION, bDim.get(0).actions().get(0).kind());
        assertEquals("minecraft:the_nether", bDim.get(0).actions().get(0).paramA());
        var bStruct = StoryScriptCompiler.compile("\u5e26\u6211\u53bb\u6700\u8fd1\u7684\u6751\u5e84");
        assertEquals(ActionKind.TELEPORT_STRUCTURE, bStruct.get(0).actions().get(0).kind());
        assertEquals("village", bStruct.get(0).actions().get(0).paramA());

        // Species rule + Causality rule
        var bSp = StoryScriptCompiler.compile("\u8ba9\u50f5\u5c38\u53d8\u6210\u53cb\u519b\u4e14\u4e0d\u518d\u6015\u592a\u9633");
        assertEquals(ActionKind.SET_SPECIES_RULE_NL, bSp.get(0).actions().get(0).kind());
        assertTrue(bSp.get(0).actions().get(0).paramB().contains("role=ALLY"));
        assertTrue(bSp.get(0).actions().get(0).paramB().contains("sunBurn=OFF"));

        var bCause = StoryScriptCompiler.compile("\u4ee5\u540e\u82e6\u529b\u6015\u7206\u70b8\u5c31\u53d8\u6210\u70df\u82b1\u6389\u94bb\u77f3");
        assertEquals(ActionKind.ADD_CAUSALITY_NL, bCause.get(0).actions().get(0).kind());

        // Economy recipe & block drop
        var bRec = StoryScriptCompiler.compile("\u4ee5\u540e\u4e24\u4e2a\u6ce5\u571f\u53ef\u4ee5\u5408\u6210\u94bb\u77f3");
        assertEquals(ActionKind.ADD_ECONOMY_NL, bRec.get(0).actions().get(0).kind());
        assertEquals("RECIPE", bRec.get(0).actions().get(0).paramA());
        assertEquals("minecraft:dirt+minecraft:dirt->minecraft:diamond:1", bRec.get(0).actions().get(0).paramB());

        var bDrop = StoryScriptCompiler.compile("\u4ee5\u540e\u6316\u77f3\u5934\u5fc5\u6389\u94bb\u77f3");
        assertEquals(ActionKind.ADD_ECONOMY_NL, bDrop.get(0).actions().get(0).kind());
        assertEquals("BLOCK_DROP", bDrop.get(0).actions().get(0).paramA());

        // GameRule + Terrain Rollback + Offhand Enchant/Annotation
        assertEquals(ActionKind.SET_GAMERULE_NL, StoryScriptCompiler.compile("\u5f00\u542f\u6b7b\u4ea1\u4e0d\u6389\u843d").get(0).actions().get(0).kind());
        assertEquals(ActionKind.ROLLBACK_TERRAIN, StoryScriptCompiler.compile("\u64a4\u56de\u521a\u624d\u7684\u7834\u574f").get(0).actions().get(0).kind());

        var bEnch = StoryScriptCompiler.compile("\u7ed9\u526f\u624b\u52a0\u4e0a\u950b\u522910\u548c\u5f15\u96f7\u4e0d\u673d");
        assertEquals(ActionKind.ENCHANT_OR_ANNOTATE_ITEM, bEnch.get(0).actions().get(0).kind());
        assertTrue(bEnch.get(0).actions().get(0).paramA().contains("minecraft:sharpness=10"));
        assertTrue((bEnch.get(0).actions().get(0).intParam() & AuthorAnnotationManager.FLAG_LIGHTNING) != 0);
        assertTrue((bEnch.get(0).actions().get(0).intParam() & AuthorAnnotationManager.FLAG_IMMORTAL) != 0);

        // Preserve existing story combat regression
        var bClassic = StoryScriptCompiler.compile("\u9762\u524d\u7684\u50f5\u5c38\u5931\u53bb\u4e86\u6240\u6709\u529b\u91cf\uff0c\u968f\u540e\u5b83\u5316\u4f5c\u4e00\u53ea\u6e29\u987a\u7684\u7ef5\u7f8a");
        assertEquals(ActionKind.MAKE_FRAGILE, bClassic.get(0).actions().get(0).kind());
        assertEquals(ActionKind.MORPH_ENTITY, bClassic.get(1).actions().get(0).kind());
        assertEquals("minecraft:sheep", bClassic.get(1).actions().get(0).paramA());
    }

    @Test
    void testCalligraphySpellCyclingStrokesAndMountainBlueprint() {
        // 1. Spell enum cycling & NBT tag round-trip across all 9 spells
        AuthorCalligraphySpell[] expectedOrder = {
                AuthorCalligraphySpell.BANISH,
                AuthorCalligraphySpell.MOUNTAIN,
                AuthorCalligraphySpell.WATER,
                AuthorCalligraphySpell.WIND,
                AuthorCalligraphySpell.FIRE,
                AuthorCalligraphySpell.IMPRISON,
                AuthorCalligraphySpell.LIGHTNING,
                AuthorCalligraphySpell.DEATH,
                AuthorCalligraphySpell.LIFE
        };
        assertEquals(expectedOrder.length, AuthorCalligraphySpell.values().length);
        for (int i = 0; i < expectedOrder.length; i++) {
            assertEquals(expectedOrder[(i + 1) % expectedOrder.length], expectedOrder[i].next());
        }

        CompoundTag tag = new CompoundTag();
        assertEquals(AuthorCalligraphySpell.BANISH, AuthorCalligraphySpell.fromTag(tag));
        AuthorCalligraphySpell.writeToTag(tag, AuthorCalligraphySpell.IMPRISON);
        assertEquals(AuthorCalligraphySpell.IMPRISON, AuthorCalligraphySpell.fromTag(tag));
        assertEquals(AuthorCalligraphySpell.BANISH, AuthorCalligraphySpell.byId("banish"));
        assertEquals(AuthorCalligraphySpell.MOUNTAIN, AuthorCalligraphySpell.byId("\u5c71"));
        assertEquals(AuthorCalligraphySpell.WATER, AuthorCalligraphySpell.byId("\u6c34"));
        assertEquals(AuthorCalligraphySpell.WIND, AuthorCalligraphySpell.byId("\u98ce"));
        assertEquals(AuthorCalligraphySpell.FIRE, AuthorCalligraphySpell.byId("\u706b"));
        assertEquals(AuthorCalligraphySpell.IMPRISON, AuthorCalligraphySpell.byId("\u56da\u7981"));
        assertEquals(AuthorCalligraphySpell.LIGHTNING, AuthorCalligraphySpell.byId("\u7535"));
        assertEquals(AuthorCalligraphySpell.DEATH, AuthorCalligraphySpell.byId("\u6b7b"));
        assertEquals(AuthorCalligraphySpell.LIFE, AuthorCalligraphySpell.byId("\u751f"));

        // 2. Stroke timeline continuity & bounds for every calligraphy spell
        for (AuthorCalligraphySpell spell : AuthorCalligraphySpell.values()) {
            assertFalse(spell.strokes().isEmpty());
            for (int step = 0; step <= 20; step++) {
                float t = step / 20.0f;
                var sample = spell.sampleAt(t);
                assertTrue(Float.isFinite(sample.x()) && Float.isFinite(sample.y()));
                assertTrue(sample.x() >= -1.35f && sample.x() <= 1.35f);
                assertTrue(sample.y() >= -1.1f && sample.y() <= 1.1f);
            }
        }

        float[][] smoothed = AuthorCalligraphySpell.smoothStroke(new float[][]{{0.0f, 0.0f}, {0.5f, 0.8f}, {1.0f, 0.0f}}, 4);
        assertTrue(smoothed.length >= 9);
        for (float[] pt : smoothed) {
            assertTrue(Float.isFinite(pt[0]) && Float.isFinite(pt[1]));
        }

        // 3. Deterministic headless-safe randomized multi-block terrain mountain blueprints across all 6 themes
        for (long seedSample : new long[]{123456789L, -987654321L, 0xCAFEBABEL, 42L}) {
            int picked = AuthorCalligraphySpell.pickRandomMountainTheme(seedSample);
            assertTrue(picked >= 0 && picked < AuthorCalligraphySpell.MOUNTAIN_THEME_COUNT);
        }

        for (int theme = 0; theme < AuthorCalligraphySpell.MOUNTAIN_THEME_COUNT; theme++) {
            long seed = 100003L + theme * 7717L;
            var m1 = AuthorCalligraphySpell.buildMountainLayout(seed, theme);
            var m2 = AuthorCalligraphySpell.buildMountainLayout(seed, theme);
            assertEquals(m1, m2, "Theme " + theme + " must be deterministic");
            assertTrue(m1.size() >= 8000, "Mountain theme " + theme + " should have >= 8000 blocks: " + m1.size());

            long exteriorCount = m1.stream().filter(AuthorCalligraphySpell.MountainBlockSpec::exterior).count();
            long interiorCount = m1.size() - exteriorCount;
            assertTrue(exteriorCount >= 1800 && interiorCount >= 5000);
            assertTrue(m1.stream().anyMatch(b -> b.dy() >= 34), "Mountain summit should reach >= 34 blocks");
            assertTrue(m1.stream().anyMatch(b -> Math.abs(b.dx()) >= 16), "Mountain width should span >= 32 blocks");

            EnumSet<AuthorCalligraphySpell.MountainMaterial> distinctMats =
                    EnumSet.noneOf(AuthorCalligraphySpell.MountainMaterial.class);
            for (var spec : m1) {
                distinctMats.add(spec.material());
                assertNotEquals(AuthorCalligraphySpell.MountainMaterial.SAND, spec.material(),
                        "Randomized mountains must never output monochrome sand (theme " + theme + ")");
            }
            assertTrue(distinctMats.size() >= 5,
                    "Theme " + theme + " should mix >= 5 distinct blocks, got: " + distinctMats);
        }

        var wildA = AuthorCalligraphySpell.buildMountainLayout(1111111L, AuthorCalligraphySpell.THEME_WILD_RANDOM_CRAG);
        var wildB = AuthorCalligraphySpell.buildMountainLayout(9999999L, AuthorCalligraphySpell.THEME_WILD_RANDOM_CRAG);
        EnumSet<AuthorCalligraphySpell.MountainMaterial> setA = EnumSet.noneOf(AuthorCalligraphySpell.MountainMaterial.class);
        EnumSet<AuthorCalligraphySpell.MountainMaterial> setB = EnumSet.noneOf(AuthorCalligraphySpell.MountainMaterial.class);
        wildA.forEach(s -> setA.add(s.material()));
        wildB.forEach(s -> setB.add(s.material()));
        assertNotEquals(setA, setB, "Wild random crag should roll varied block palettes across seeds");
    }

    @Test
    void testElementalCalligraphyPacketDeathTextAnd30MinLedger() {
        assertEquals("Steve \u5bff\u5c3d", AuthorElementalSpellManager.formatDeathText("Steve", false));
        assertEquals("\u82e6\u529b\u6015 \u5bff\u5c3d", AuthorElementalSpellManager.formatDeathText("\u82e6\u529b\u6015", false));
        assertEquals("\u5929\u7a79 \u5bff\u5c3d", AuthorElementalSpellManager.formatDeathText("ignored", true));
        assertEquals("\u5929\u7a79 \u5bff\u5c3d", AuthorElementalSpellManager.formatDeathText(" ", false));

        ResourceLocation overworld = ResourceLocation.tryBuild("minecraft", "overworld");
        ResourceLocation nether = ResourceLocation.tryBuild("minecraft", "the_nether");
        long t0 = 1_700_000_000_000L;
        var rec = new CalligraphyDeathLedger.DeathRecord(
                UUID.randomUUID(), "minecraft:sheep", false, null, "Sheep",
                overworld, 10.0, 64.0, -5.0, 0.9f, 1.3f, t0, new CompoundTag());

        // Inside 30 real minutes & 28 blocks
        assertTrue(CalligraphyDeathLedger.isRecordEligible(rec, overworld, 0.0, 64.0, 0.0,
                CalligraphyDeathLedger.RESURRECT_RADIUS, t0 + 29L * 60L * 1000L));
        // Past 30 real minutes
        assertFalse(CalligraphyDeathLedger.isRecordEligible(rec, overworld, 0.0, 64.0, 0.0,
                CalligraphyDeathLedger.RESURRECT_RADIUS, t0 + CalligraphyDeathLedger.RETENTION_WINDOW_MS + 1L));
        // Too far away (> 28 blocks)
        assertFalse(CalligraphyDeathLedger.isRecordEligible(rec, overworld, 60.0, 64.0, 0.0,
                CalligraphyDeathLedger.RESURRECT_RADIUS, t0 + 5000L));
        // Wrong dimension
        assertFalse(CalligraphyDeathLedger.isRecordEligible(rec, nether, 10.0, 64.0, -5.0,
                CalligraphyDeathLedger.RESURRECT_RADIUS, t0 + 5000L));

        // Packet wire round-trip with dynamic calligraphy customText
        UUID caster = UUID.randomUUID();
        var pkt = new AuthorCalligraphyVfxPacket(
                AuthorCalligraphyVfxPacket.PHASE_WRITING,
                AuthorCalligraphySpell.DEATH.ordinal(),
                caster, 42, 1.5, 65.0, -2.5,
                0.5f, 0.0f, 0.86f, 22, 9999L, "@entity:\u82e6\u529b\u6015");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        AuthorCalligraphyVfxPacket.encode(pkt, buf);
        AuthorCalligraphyVfxPacket decoded = AuthorCalligraphyVfxPacket.decode(buf);
        assertEquals(pkt, decoded);
        buf.release();
    }
}
