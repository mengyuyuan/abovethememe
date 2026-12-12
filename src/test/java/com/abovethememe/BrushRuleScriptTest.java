package com.abovethememe;

import com.abovethememe.core.authorbrush.BrushRuleScript;
import com.abovethememe.core.authorbrush.StoryScriptCompiler;
import com.abovethememe.core.authorbrush.StoryScriptCompiler.ActionKind;
import com.abovethememe.core.authorbrush.StoryScriptCompiler.SubjectSelector;
import com.abovethememe.core.authorbrush.WorldCodexEngine;
import com.abovethememe.world.AuthorManuscriptWorldData;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BrushRuleScriptTest {
    @Test
    void effectIdIsNotParsedAsItemOrDefaultBuff() {
        var beats = StoryScriptCompiler.compile("\u7ed9\u6211\u65bd\u52a0\u72b6\u6001 abc_2:magic/frost.3 4\u7ea7 22\u79d2\uff0c\u4e09\u79d2\u540e\u6e05\u9664\u6211\u7684\u72b6\u6001 abc_2:magic/frost.3");
        assertEquals(2, beats.size());
        var grant = beats.get(0).actions().get(0);
        assertEquals(ActionKind.WRITE_REGISTRY_EFFECT, grant.kind());
        assertEquals(SubjectSelector.SELF, beats.get(0).subject());
        assertEquals("abc_2:magic/frost.3", grant.paramA());
        assertEquals("22", grant.paramB());
        assertEquals(4, grant.intParam());
        assertTrue(grant.boolParam());
        assertEquals(60, beats.get(1).delayTicksFromPrev());
        assertFalse(beats.get(1).actions().get(0).boolParam());
    }

    @Test
    void effectSyntaxBoundsAndInvalidInputFailClosed() {
        var grant = StoryScriptCompiler.compile("\u7ed9\u6211\u65bd\u52a0\u72b6\u6001 a:b 999\u7ea7 9999\u79d2").get(0).actions().get(0);
        assertEquals("300", grant.paramB());
        assertEquals(10, grant.intParam());
        assertFalse(StoryScriptCompiler.compile("\u7ed9\u6211\u65bd\u52a0\u72b6\u6001 x:y:z").get(0).understood());
        assertFalse(StoryScriptCompiler.compile("\u7ed9\u6211\u65bd\u52a0\u72b6\u6001 abc:power \u901f\u5ea62").get(0).understood());
        assertFalse(BrushRuleScript.validEffectId("a:b|c"));
    }

    @Test
    void replayTemplatesRespectRecipients() {
        var beats = StoryScriptCompiler.compile("\u590d\u5199\u62db\u5f0f\uff0c\u7ed9\u6211\u590d\u5199\u589e\u76ca\uff0c\u7ed9\u5468\u56f4\u654c\u4eba\u590d\u5199\u51cf\u76ca");
        assertEquals(ActionKind.REPLAY_BRUSH_SKILL, beats.get(0).actions().get(0).kind());
        assertEquals(SubjectSelector.SELF, beats.get(1).subject());
        assertTrue(beats.get(1).actions().get(0).boolParam());
        assertEquals(SubjectSelector.NEARBY_HOSTILES, beats.get(2).subject());
        assertFalse(beats.get(2).actions().get(0).boolParam());
    }

    @Test
    void arbitraryModSpawnScopeDoesNotExpandToAllHostiles() {
        var block = StoryScriptCompiler.compile("\u4ece\u6b64\u6a21\u7ec4 extra_test \u4e0d\u518d\u751f\u6210").get(0).actions().get(0);
        assertEquals(ActionKind.MOD_SPAWN_RULE, block.kind());
        assertEquals("extra_test", block.paramA());
        assertFalse(block.boolParam());
        var restore = StoryScriptCompiler.compile("\u6a21\u7ec4 extra_test \u6062\u590d\u751f\u6210").get(0).actions().get(0);
        assertTrue(restore.boolParam());
        assertEquals("extra_test", restore.paramA());
    }

    @Test
    void wildcardAndExactFiltersStayInTheirNamespace() {
        assertTrue(BrushRuleScript.matchesFilter("spore:*", "spore:rust"));
        assertFalse(BrushRuleScript.matchesFilter("spore:*", "spore2:rust"));
        assertFalse(BrushRuleScript.matchesFilter("spore:rust", "spore:dust"));
        assertTrue(BrushRuleScript.matchesFilter("@mods", "other:frost"));
        assertFalse(BrushRuleScript.matchesFilter("@mods", "minecraft:poison"));
        assertFalse(BrushRuleScript.matchesFilter("@mods", "abovethememe:alien"));
        assertTrue(BrushRuleScript.matchesFilter("*", "minecraft:poison"));
    }

    @Test
    void convertedStatusLawSurvivesSaveAndInvalidInputDoesNotBecomeWildcard() {
        var rule = WorldCodexEngine.parseCausalityLine("[\u56e0\u679c] \u62a4\u7b26 | \u5f53 \u73a9\u5bb6\u8d1f\u9762\u72b6\u6001(spore:*) -> \u66ff\u6362\u72b6\u6001(minecraft:regeneration) | \u542f\u7528=\u662f");
        assertNotNull(rule);
        assertEquals("PLAYER_HARMFUL_EFFECT", rule.triggerType());
        assertEquals("REPLACE_EFFECT", rule.actionType());
        var world = new AuthorManuscriptWorldData();
        world.addCausalityRule(rule);
        var loaded = AuthorManuscriptWorldData.load(world.save(new net.minecraft.nbt.CompoundTag()));
        assertEquals(rule, loaded.getCausalityRules().get(0));
        assertNull(WorldCodexEngine.parseCausalityLine("[\u56e0\u679c] \u62a4\u7b26 | \u5f53 \u73a9\u5bb6\u8d1f\u9762\u72b6\u6001() -> \u5f3a\u884c\u9a73\u56de()"));
        assertNull(WorldCodexEngine.parseCausalityLine("[\u56e0\u679c] \u62a4\u7b26 | \u5f53 \u73a9\u5bb6\u8d1f\u9762\u72b6\u6001(spore:*) -> \u66ff\u6362\u72b6\u6001(bad)"));
    }
}
