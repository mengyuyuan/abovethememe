package com.abovethememe.core.authorbrush;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FootstepClauseTest {
    @Test void savedTextAndShortFormsHaveOnePigConditionAndOneEffect() {
        var expected = new FootstepClause("minecraft:pig", "落雷");
        for (String text : List.of("猪踩在上面的时候落雷", "猪踩在上面落雷", "猪踩上去就落雷",
                "当猪踩到这个方块上时，落雷", "如果有一只猪踏上方块，就落雷", "minecraft:pig踩上时,落雷")) {
            assertEquals(expected, FootstepClause.read(text), text);
        }
    }

    @Test void matchesWholeNameAndDoesNotFeedSubjectToCompiler() {
        assertEquals("minecraft:zombified_piglin", FootstepClause.read("僵尸猪灵踩上后变成鸡").who());
        assertEquals("minecraft:piglin", FootstepClause.read("猪灵走到这里时，落雷").who());
        assertEquals("example:pig_guard", FootstepClause.read("example:pig_guard踩上去就落雷").who());
        assertNotEquals("minecraft:pig", FootstepClause.read("奇怪的猪踩上方块后落雷").who());
        var rule = FootstepClause.read("当一只闪电龙踩在上面的时候，恢复满血");
        assertEquals("iceandfire:lightning_dragon", rule.who());
        var actions = StoryScriptCompiler.compile(rule.outcome()).get(0).actions();
        assertEquals(1, actions.size());
        assertEquals(StoryScriptCompiler.ActionKind.FULL_HEAL, actions.get(0).kind());
    }

    @Test void retainsSubsequentBeatsAndLegacyScripts() {
        assertEquals(new FootstepClause("player","落雷，随后它恢复满血"),
                FootstepClause.read("每当玩家踩在上面时，落雷，随后它恢复满血"));
        assertEquals("author", FootstepClause.read("我踩上去就回血").who());
        assertEquals("@ThreadQA", FootstepClause.read("玩家ThreadQA踩在上面时，治疗").who());
        assertEquals("*", FootstepClause.read("踩上去就落雷").who());
        assertNull(FootstepClause.read("落雷"));
        assertNull(FootstepClause.read("我身上的伤势完全痊愈"));
        assertNull(FootstepClause.read("我身上的伤势完全痊愈，随后落雷"));
    }
}
