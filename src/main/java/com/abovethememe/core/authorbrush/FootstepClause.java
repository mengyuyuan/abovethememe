package com.abovethememe.core.authorbrush;

import java.util.Locale;
import java.util.regex.Pattern;

/** Split the condition off before the story compiler looks for action words or quantities. */
record FootstepClause(String who, String outcome) {
    private static final Pattern STEP = Pattern.compile(
            "^(?:每当|当|如果|只要|若)?\\s*([^，,。；;！？\\n]*?)\\s*"
            + "(?:踩踏|踩|踏入|踏|站在|走上|走到|经过)"
            + "(?:在|到|上|着|入)?(?:了)?(?:这块方块|这个方块|这格方块|该方块|此方块|方块|这块地板|地板|这里|此处|这格)?"
            + "(?:上面|上边|上方|上去|上来|上|面|去|来)?"
            + "\\s*(?:的时候起|的时候|时候|之时|之后|以后|时|后)?[\\s，,。；;：:]*"
            + "(?:便会|就会|则会|就|则|便)?\\s*(.*)$", Pattern.DOTALL);

    static FootstepClause read(String text) {
        if (text == null || text.isBlank()) return null;
        var match = STEP.matcher(text.strip());
        if (!match.matches()) return null;
        String name = match.group(1).strip().replaceFirst("^(?:有一只|有一个|有|一只|一个|任何一只|任何一个|任意一只|任意一个|任何|任意|所有)", "").strip();
        String who = switch (name) {
            case "", "生物", "实体", "活物", "生灵", "东西", "谁" -> "*";
            case "玩家", "人" -> "player";
            case "我", "我自己", "自己", "执笔人" -> "author";
            case "其他玩家", "别人", "其他人" -> "others";
            case "动物" -> "animal";
            case "敌人", "怪物", "敌对生物", "怪", "敌怪" -> "hostile";
            default -> {
                if (name.startsWith("玩家")) yield "@" + name.substring(2).strip();
                if (name.startsWith("@")) yield name;
                String id = StoryDictionary.exactId("生灵", name);
                yield id.contains(":") ? id : "minecraft:" + id.toLowerCase(Locale.ROOT);
            }
        };
        return new FootstepClause(who, match.group(2).strip());
    }
}
