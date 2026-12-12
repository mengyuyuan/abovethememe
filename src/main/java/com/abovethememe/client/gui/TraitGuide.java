package com.abovethememe.client.gui;

import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;

import java.util.ArrayList;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** Client hints for actual inspection rows. A source icon alone says nothing about a graft's behavior. */
record TraitGuide(Route route, String use, String limit) {
    enum Route {
        ORIGINAL("原件", 0xFF79E7D1), OBSERVED("实战", 0xFFFFD28B),
        SKILL("战技", 0xFF9DCBFF), PART("单项", 0xFFC2B8FF),
        CONDITIONAL("待判定", 0xFFFFAB9D), NONE("", 0xFF9AC8E8);

        final String label;
        final int color;

        Route(String label, int color) {
            this.label = label;
            this.color = color;
        }
    }

    static final TraitGuide NONE = new TraitGuide(Route.NONE, "", "");
    private static final Pattern KEY_HINT = Pattern.compile("(?<=按| |按 \\[)[GV](?= |\\]|$)");
    private static final String REPLAY = "保留原模组与本世界存档。仅客户端播放的特效可能缺失。";
    private static final String EFFECT_USE = "贴给食物由吃完的人获得，贴给武器可在命中时触发。";
    private static final String EFFECT_LIMIT = "原有免疫和触发条件仍有效。";

    boolean matches(String query) {
        return route.label.contains(query) || use.contains(query) || limit.contains(query);
    }

    static String mappedKeys(String text, String castKey, String cycleKey) {
        if ("G".equals(castKey) && "V".equals(cycleKey)) return text;
        return KEY_HINT.matcher(text).replaceAll(m -> Matcher.quoteReplacement(
                "G".equals(m.group()) ? castKey : cycleKey));
    }

    // mod_proj and summon_ally also occur as inferred skills. Only the sniffer stamps these labels.
    static boolean sampled(TraitEntry entry) {
        String key = entry.keyId();
        if (key == null) return false;
        if (entry.kind() == KIND_ACTIVE_EFFECT) return key.startsWith("obs_eff:");
        return entry.kind() == KIND_NATIVE_ACTIVE_SKILL && (key.startsWith("observed_volley|")
                || key.startsWith("observed_strike|") || key.startsWith("observed_cloud|")
                || key.startsWith("observed_native_effect|")
                || key.startsWith("mod_proj|") && key.contains("|实战捕获弹幕:")
                || key.startsWith("summon_ally|") && key.contains("|实战捕获召唤:"));
    }

    static TraitGuide describe(TraitEntry entry, Set<String> hooks) {
        String key = entry.keyId();
        if (key == null || key.isEmpty() || entry.severed()) return NONE;
        if (sampled(entry)) {
            if (entry.kind() == KIND_ACTIVE_EFFECT) return new TraitGuide(Route.OBSERVED, EFFECT_USE, EFFECT_LIMIT);
            String action = switch (key.substring(0, key.indexOf('|'))) {
                case "observed_volley" -> "瞄准后施放，按记录的时序和弹道发射。";
                case "observed_strike" -> "瞄准 32 格内可见的非友方目标，沿用记录的伤害类型。";
                case "observed_cloud" -> "施放记录下的范围云，按原间隔重新施加效果。";
                case "observed_native_effect" -> "朝瞄准方向展开记录下的阵形，按原延迟启动。";
                case "mod_proj" -> "发射此物种曾施放的弹种，未记录整组弹道。";
                default -> "召唤记录中的同类随从。";
            };
            return new TraitGuide(Route.OBSERVED, action, REPLAY);
        }
        return switch (entry.kind()) {
            case KIND_NATIVE_ACTIVE_SKILL -> {
                if (key.startsWith("transfer_skill|")) yield NONE;
                if (key.startsWith("player_melee|")) yield new TraitGuide(Route.SKILL,
                        "贴给自己或装备，瞄准近处目标施放徒手攻击。", "切下后原主失去普通攻击。不会复制装备。");
                if (key.startsWith("ranged|")) yield original("瞄准后施放，尝试调用原生物的远程攻击。",
                        "原生物可能需要特定目标、武器或状态。");
                yield new TraitGuide(Route.SKILL, "贴给自己或装备后切换并施放。",
                        "部分招式需要有效目标。原模组的专属动画可能缺失。");
            }
            case KIND_NATIVE_ON_HIT -> original("贴给自己或武器，近战命中时尝试触发原生物的攻击效果。",
                    "仅在原攻击逻辑满足条件时生效。");
            case KIND_MOD_AI_GOAL -> new TraitGuide(Route.CONDITIONAL,
                    "切下会剥离这项行为。只有可识别的招式才可能得到战技纸。", "可先让目标出招，再查看捕获记录。");
            case KIND_ITEM_SPECIAL, KIND_BLOCK_TRAIT -> special(entry, hooks);
            case KIND_ACTIVE_EFFECT -> new TraitGuide(Route.PART, EFFECT_USE, EFFECT_LIMIT);
            case KIND_ITEM_FOOD -> new TraitGuide(Route.PART, "贴给物品后可食用，转移营养值。",
                    "想保留整份食物的动作与返还物，请先切「原生食用」。");
            case KIND_ITEM_ENCHANT -> new TraitGuide(Route.PART, "贴给物品或生物，或贴给方块后站上借用。",
                    "仍需对应的攻击、采集或穿戴动作。");
            default -> NONE;
        };
    }

    private static TraitGuide original(String use, String limit) {
        return new TraitGuide(Route.ORIGINAL, use, limit);
    }

    private static TraitGuide special(TraitEntry entry, Set<String> hooks) {
        String key = entry.keyId();
        if (key.equals("redstone") && entry.kind()==KIND_BLOCK_TRAIT)
            return new TraitGuide(Route.PART,"化身电流 · 学习后空主手右键红石线。沿线移动，跳跃键通断，潜行还原。",
                    "中继器只能顺向通过，按档位等待，锁定时止步。退出后恢复随身供电。");
        if (key.equals("block_ui") || key.equals("ui_graft"))
            return original("持纸潜行右键安装到方块，或贴到物品上随身使用。", "界面、库存和自动运行能力取决于来源机器。");
        int separator = key.indexOf(':');
        if (separator <= 0 || separator == key.length() - 1) return NONE;
        String family = key.substring(0, separator);
        return switch (family) {
            case "item_power" -> itemPower(hooks);
            case "placement" -> original("物品右键放置，自己学会或站上方块借用时潜行右键。",
                    "先清空容器。成功放置一次后耗尽。");
            case "native_meal" -> original("贴给物品，对空长按右键吃完。直接对生物用纸会喂食。",
                    "保留宿主，餐点按原规则消耗。与单切营养、食物效果互斥。");
            case "armor_shell" -> original("贴给生物、物品或脚下方块，借用穿戴属性与受伤判定。",
                    "实穿护甲优先，沿用剩余耐久。附魔与可单切的主动权能另取。");
            case "mount_armor" -> original("贴给单件物品，装入对应坐骑的原护甲槽。",
                    "须匹配坐骑与部位。贴给自身或脚下方块可借防御。");
            case "ingredient" -> original("把贴好的物品放进原材料对应的配方格。",
                    "按配方消耗宿主。原材料的标签与数据条件仍有效。");
            case "loom_pattern" -> original("把宿主放入织布机图案槽，或学给自己后留空该槽。",
                    "仍需旗帜和染料。图案可重复使用。");
            case "upgrade_part" -> original("贴给单件物品，按原组件用途升级。", "消耗或返还规则见原组件说明。");
            case "fluid_body" -> original("贴给自己或生物可液化，用空桶舀起再倒出。物品靠主手近战，方块靠踩踏，船靠乘坐。",
                    (entry.kind() == KIND_BLOCK_TRAIT ? "抽走一格源液。" : "消耗一桶原液，返还空桶。")
                            + "沿用原液的触发时机，单次命中可能错过。依赖真实液体格的效果可能无效。");
            case "native_block" -> {
                if (key.startsWith("native_block:ambient:")) yield original("贴给方块播放环境音效与粒子，手持或穿戴也可显现。",
                        "沿用来源方块的环境条件与概率。");
                if (key.startsWith("native_block:contact:")) yield original("踩踏或进入方块、手持命中时触发接触行为。",
                        "伤害和效果仍受来源方块状态与目标免疫影响。");
                if (key.startsWith("native_block:music:")) yield original("给方块通电或空手潜行右键，手持或穿戴也可演奏。",
                        "曲目、音色取决于原方块和唱片。");
                if (key.startsWith("native_block:switch:")) yield original("空手潜行右键操作开关，感应器自动输出红石信号。",
                        "触发条件与持续时间依来源而定。");
                yield NONE;
            }
            case "food_effect", "stew_effect", "potion" -> new TraitGuide(Route.PART, EFFECT_USE, EFFECT_LIMIT);
            default -> NONE;
        };
    }

    // Hook names come from ItemCallbacks' inspected descriptors. Never call a donor to probe a hint.
    private static TraitGuide itemPower(Set<String> hooks) {
        var triggers = new ArrayList<String>();
        if (hooks.contains("CAN_FLY")) triggers.add("空中再按跳跃滑翔");
        if (hooks.contains("USE")) triggers.add(hooks.contains("RELEASE") || hooks.contains("USE_TICK")
                ? "长按右键蓄力" : "手持右键使用");
        if (hooks.contains("USE_ON") || hooks.contains("FIRST")) triggers.add("右键方块，借用时潜行");
        if (hooks.contains("INTERACT")) triggers.add("右键生物");
        if (hooks.contains("LEFT_CLICK")) triggers.add("左键攻击");
        if (hooks.contains("SWING")) triggers.add("挥动");
        if (hooks.contains("HIT")) triggers.add("近战命中");
        if (hooks.contains("MINE") || hooks.contains("SPEED") || hooks.contains("START_BREAK")
                || hooks.contains("CORRECT") || hooks.contains("FORGE_CORRECT")) triggers.add("主手挖掘采集");
        if (hooks.contains("INVENTORY") || hooks.contains("FORGE_INVENTORY")) triggers.add("背包被动");
        if (hooks.contains("ARMOR")) triggers.add("玩家穿戴被动");
        String use = triggers.isEmpty() ? "按来源物品的使用或穿戴条件触发。" : String.join(" · ", triggers);
        return original(use, "耐久、冷却和消耗按原物品结算。绑定或带库存的物品可能无法切取，专属按键与特效可能缺失。");
    }
}
