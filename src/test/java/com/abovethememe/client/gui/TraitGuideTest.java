package com.abovethememe.client.gui;

import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static com.abovethememe.client.gui.TraitGuide.Route.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static org.junit.jupiter.api.Assertions.*;

class TraitGuideTest {
    private static TraitGuide hint(int kind, String key, String... hooks) {
        return TraitGuide.describe(new TraitEntry(kind, 0, key, "", "", false), Set.of(hooks));
    }

    @Test void observedOnlyWhenTheInspectorActuallyRecordedTheMove() {
        for (String key : List.of("observed_volley|other:arrow|a", "observed_strike|other:tick|b",
                "observed_cloud|id|c", "observed_native_effect|other:fangs|d",
                "mod_proj|other:bolt|实战捕获弹幕:bolt", "summon_ally|other:add|实战捕获召唤:add")) {
            var guide = hint(KIND_NATIVE_ACTIVE_SKILL, key);
            assertEquals(OBSERVED, guide.route(), key);
            assertTrue(guide.matches("实战"), key);
        }
        assertEquals(OBSERVED, hint(KIND_ACTIVE_EFFECT, "obs_eff:other:poison").route());
        assertEquals(PART, hint(KIND_ACTIVE_EFFECT, "other:poison").route());
        assertEquals(SKILL, hint(KIND_NATIVE_ACTIVE_SKILL, "mod_proj|other:bolt|闪电").route());
        assertEquals(SKILL, hint(KIND_NATIVE_ACTIVE_SKILL, "summon_ally|other:add|随从").route());
        assertEquals(ORIGINAL, hint(KIND_NATIVE_ACTIVE_SKILL, "ranged|other:ranger|远程").route());
        assertEquals(CONDITIONAL, hint(KIND_MOD_AI_GOAL, "other.SomeGoal").route());
    }

    @Test void itemActionsAreSearchableAndDoNotAssignCastControlsToPurePassives() {
        var passive = hint(KIND_ITEM_SPECIAL, "item_power:other:charm", "FORGE_INVENTORY", "ARMOR");
        assertTrue(passive.matches("被动"));
        assertFalse(passive.matches("右键"));
        var mixed = hint(KIND_ITEM_SPECIAL, "item_power:other:staff",
                "USE", "RELEASE", "INTERACT", "FIRST", "HIT", "SWING", "SPEED");
        for (String query : List.of("原件", "蓄力", "右键生物", "右键方块", "近战命中", "挥动", "采集", "耐久"))
            assertTrue(mixed.matches(query), query);
    }

    @Test void fluidSourceAndBucketHaveDifferentExtractionCosts() {
        var bucket = hint(KIND_ITEM_SPECIAL, "fluid_body:other:acid");
        var source = hint(KIND_BLOCK_TRAIT, "fluid_body:other:acid");
        assertTrue(bucket.matches("返还空桶"));
        assertTrue(source.matches("抽走一格源液"));
        assertFalse(source.matches("返还空桶"));
        for (var guide : List.of(bucket, source)) {
            assertEquals(ORIGINAL, guide.route());
            assertTrue(guide.matches("液化"));
            assertTrue(guide.matches("主手近战"));
            assertTrue(guide.matches("踩踏"));
            assertTrue(guide.matches("可能无效"));
        }
        assertSame(TraitGuide.NONE, hint(KIND_ITEM_SPECIAL, "block_flow:fluid_flow_water"));
    }

    @Test void extractionPreviewsDistinguishHostCostAndSingleDoses() {
        assertTrue(hint(KIND_ITEM_SPECIAL, "placement:some:block").matches("一次后耗尽"));
        assertTrue(hint(KIND_ITEM_SPECIAL, "ingredient:some:part").matches("消耗宿主"));
        assertTrue(hint(KIND_ITEM_SPECIAL, "native_meal:some:meal").matches("保留宿主"));
        assertTrue(hint(KIND_ITEM_SPECIAL, "native_block:ambient:some:flower").matches("粒子"));
        assertTrue(hint(KIND_BLOCK_TRAIT, "native_block:contact:some:spike").matches("踩踏"));
    }

    @Test void unknownAndRecoveredRowsKeepTheirOwnServerInstructions() {
        assertSame(TraitGuide.NONE, hint(KIND_ITEM_SPECIAL, "native_block:future:other:id"));
        assertSame(TraitGuide.NONE, hint(KIND_ITEM_SPECIAL, "fluid_body:"));
        assertSame(TraitGuide.NONE, hint(KIND_NATIVE_ACTIVE_SKILL, "transfer_skill|uuid"));
        assertSame(TraitGuide.NONE, TraitGuide.describe(new TraitEntry(KIND_ITEM_SPECIAL, 0, "ungraft:2",
                "[已赋予概念]", "取回", false, "other:bow"), Set.of("USE")));
        assertSame(TraitGuide.NONE, TraitGuide.describe(new TraitEntry(KIND_ITEM_SPECIAL, 0,
                "item_power:some:staff", "", "", true), Set.of("USE")));
    }

    @Test void swappedAndSpecialKeyNamesAreSubstitutedOnlyOnce() {
        assertEquals("按 V 释放 · G 切换 · [按V] · 按 [V] · Golem",
                TraitGuide.mappedKeys("按 G 释放 · V 切换 · [按G] · 按 [G] · Golem", "V", "G"));
        assertEquals("按 $ 施放", TraitGuide.mappedKeys("按 G 施放", "$", "V"));
    }
}
