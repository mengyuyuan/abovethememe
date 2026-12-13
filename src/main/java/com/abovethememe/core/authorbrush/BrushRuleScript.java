package com.abovethememe.core.authorbrush;

import com.abovethememe.core.authorbrush.StoryScriptCompiler.ActionKind;
import com.abovethememe.core.authorbrush.StoryScriptCompiler.StoryAction;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Registry-independent parsing for both the client preview and authoritative story execution. */
public final class BrushRuleScript {
    private static final String NS = "[a-z0-9_.-]{1,64}";
    private static final String ID = NS + ":[a-z0-9_./-]{1,128}";
    private static final Pattern EFFECT_ID = Pattern.compile(ID);
    private static final Pattern NS_FILTER = Pattern.compile(NS + ":\\*");
    private static final Pattern EFFECT_COMMAND = Pattern.compile(
            "(施加|赋予|清除|解除|移除)(?:我的|自己(?:的)?|目标的|其)?(?:状态|效果)\\s*[:：]?\\s*(" + ID + ")"
            + "(?:\\s*([0-9]{1,4})\\s*级)?(?:\\s*(?:持续)?\\s*([0-9]{1,5})\\s*秒)?\\s*$");
    private static final Pattern RESERVED = Pattern.compile(
            "(?:施加|赋予|清除|解除|移除)(?:我的|自己(?:的)?|目标的|其)?(?:状态|效果)\\s*[:：]?\\s*[a-zA-Z0-9_.-]+:");
    private static final Pattern SPAWN_COMMAND = Pattern.compile(
            "^(?:从此|以后)?(?:让)?\\s*(?:模组\\s*)?(" + NS + ")(?:\\s*模组)?\\s*(不再|恢复)(?:于此界|自然)?(?:刷怪|生成|滋生|诞生)$");

    private BrushRuleScript() {}

    public static boolean validEffectId(String id) {
        return id != null && EFFECT_ID.matcher(id).matches();
    }

    public static boolean validFilter(String filter) {
        return filter != null && ("*".equals(filter) || "@mods".equals(filter)
                || NS_FILTER.matcher(filter).matches() || validEffectId(filter));
    }

    public static boolean matchesFilter(String filter, String id) {
        if (filter == null || id == null) return false;
        if ("*".equals(filter)) return true;
        if ("@mods".equals(filter)) return !id.startsWith("minecraft:") && !id.startsWith("abovethememe:");
        if (filter.endsWith(":*")) {
            int colon = id.indexOf(':');
            return colon > 0 && colon == filter.length() - 2 && filter.regionMatches(0, id, 0, colon);
        }
        return filter.equals(id);
    }

    // null means the legacy compiler should handle this clause. An empty list is invalid
    // explicit syntax: do not let it fall through to a broader world law or unrelated buff.
    static List<StoryAction> parse(String clause) {
        String law = switch (clause.trim()) {
            case "马騳骉只迁往伤过马的生物", "徽章只能选择伤害过马的生物", "撤销马騳骉迁徙律" -> "马騳骉迁徙律";
            case "苦闷马铃薯只能在无人注视的农田里重生", "撤销苦闷寻根律" -> "苦闷寻根律";
            case "善良之剑的最后一次奉献由世界承担", "让世界替他承担这次奉献", "撤销善良代偿律" -> "善良代偿律";
            default -> "";
        };
        if (!law.isEmpty()) return List.of(new StoryAction(ActionKind.ANOMALY_RULE, law, "", 0,
                !clause.trim().startsWith("撤销")));
        if (clause.contains("复写招式") || clause.contains("复写技能")) {
            return List.of(StoryAction.simple(ActionKind.REPLAY_BRUSH_SKILL, ""));
        }
        if (clause.contains("复写增益") || clause.contains("复写减益")) {
            return List.of(new StoryAction(ActionKind.REPLAY_BRUSH_EFFECTS, "", "", 0, clause.contains("复写增益")));
        }
        Matcher effect = EFFECT_COMMAND.matcher(clause);
        if (effect.find()) {
            boolean grant = "施加".equals(effect.group(1)) || "赋予".equals(effect.group(1));
            int tier = limited(effect.group(3), 1, 10);
            int seconds = limited(effect.group(4), 30, 300);
            return List.of(new StoryAction(ActionKind.WRITE_REGISTRY_EFFECT, effect.group(2),
                    Integer.toString(seconds), tier, grant));
        }
        if (RESERVED.matcher(clause).find()) return List.of();
        Matcher spawn = SPAWN_COMMAND.matcher(clause);
        if (spawn.matches() && !"all_hostile".equals(spawn.group(1))) {
            return List.of(new StoryAction(ActionKind.MOD_SPAWN_RULE, spawn.group(1), "", 0, "恢复".equals(spawn.group(2))));
        }
        if (clause.contains("模组") && (clause.contains("不再") || clause.contains("恢复"))
                && (clause.contains("刷怪") || clause.contains("生成") || clause.contains("滋生") || clause.contains("诞生"))) {
            return List.of();
        }
        return null;
    }

    private static int limited(String text, int fallback, int max) {
        return text == null ? fallback : Math.max(1, Math.min(max, Integer.parseInt(text)));
    }
}
