package com.abovethememe.core.authorbrush;

import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Omnipotent 3-stage Chinese Natural-Language Story & Command Compiler ("言出法随 · 万象中文编译器"):
 * Stage 1: Multi-clause segmentation + time delay extraction ("三秒后", "随后", "立刻").
 * Stage 2: Pronoun inheritance ("它/它们/他/她/其") + Subject binding across 37 real actions spanning:
 *          Items & Gear Sets, Item Rain, Enchant/Annotation, Flight/Invul/Buffs/XP,
 *          Explosions/Elemental Storms/HP Rewrite/Kill, Structures/Excavation/Terrain Rollback,
 *          Cross-Dimension/Structure/Blink Teleport, Species Rules, Causality Rules,
 *          Dynamic Recipes & Drops, and GameRules / World Laws.
 */
public final class StoryScriptCompiler {

    public enum SubjectSelector {
        LAST_SUBJECT,
        AIMED_OR_NEAREST,
        NEARBY_HOSTILES,
        SELF
    }

    public enum ActionKind {
        SET_WEATHER,
        SET_TIME,
        SUMMON_LIGHTNING,
        MORPH_ENTITY,
        SUMMON_ENTITY,
        MAKE_FRAGILE,
        TIME_FREEZE,
        PACIFY_SLEEP,
        FULL_HEAL,
        LEVITATE_LAUNCH,
        NARRATIVE_KILL,
        BUILD_WALL,
        BUILD_INK_BRIDGE,
        TRANSFORM_BLOCKS,
        SPAWN_TREASURE_CHEST,
        TELEPORT,
        CREATE_REALITY_ZONE,
        SET_WORLD_LAW,
        NARRATION_ONLY,
        // Omnipotent everyday natural-language actions
        GIVE_ITEM,
        RAIN_ITEMS,
        ENCHANT_OR_ANNOTATE_ITEM,
        APPLY_BUFF,
        TOGGLE_FLIGHT,
        SET_INVULNERABLE,
        GIVE_XP,
        EXPLOSION,
        ELEMENTAL_STORM,
        SET_ENTITY_HP,
        EXCAVATE_AREA,
        BUILD_STRUCTURE,
        TELEPORT_DIMENSION,
        TELEPORT_STRUCTURE,
        BLINK_FORWARD,
        SET_SPECIES_RULE_NL,
        ADD_CAUSALITY_NL,
        ADD_ECONOMY_NL,
        REWRITE_VILLAGER_TRADE,
        SET_GAMERULE_NL,
        ROLLBACK_TERRAIN,
        REPLAY_BRUSH_SKILL,
        REPLAY_BRUSH_EFFECTS,
        WRITE_REGISTRY_EFFECT,
        MOD_SPAWN_RULE, ANOMALY_RULE
    }

    public record StoryAction(
            ActionKind kind,
            String paramA,
            String paramB,
            int intParam,
            boolean boolParam
    ) {
        public static StoryAction simple(ActionKind k, String a) {
            return new StoryAction(k, a, "", 0, false);
        }
    }

    public record StoryBeat(
            int beatIndex,
            int delayTicksFromPrev,
            String clause,
            SubjectSelector subject,
            List<StoryAction> actions,
            String previewSummary,
            boolean understood
    ) {}

    public record StoryTemplate(String title, String script) {}

    public static final List<StoryTemplate> TEMPLATES = List.of(
            new StoryTemplate("院落 · 钟响候晓", DawnClause.SAMPLE),
            new StoryTemplate("法则 · 撤回本人修改", AuthoredLaws.RECALL),
            new StoryTemplate("立律 · 归责", "马騳骉只迁往伤过马的生物"),
            new StoryTemplate("立律 · 背光", "苦闷马铃薯只能在无人注视的农田里重生"),
            new StoryTemplate("立律 · 代偿", "善良之剑的最后一次奉献由世界承担"),
            new StoryTemplate("撤律 · 还原三项异常", "撤销马騳骉迁徙律。撤销苦闷寻根律。撤销善良代偿律"),
            new StoryTemplate("神装降临·钻石暴雨", "给我全套下界合金装备和64个金苹果，天上下起钻石雨"),
            new StoryTemplate("天道附魔·朱批神兵", "给副手加上锋利10和抢夺5和经验修补和引雷烈焰吸血破甲不朽"),
            new StoryTemplate("飞行无敌·全能增益", "让我飞行且开启无敌，给我力量5和速度3和急迫5和夜视，升到50级"),
            new StoryTemplate("黑洞雷劫·清场轰炸", "黑洞吞噬周围怪物，降下三道天雷随后前方大爆炸，秒杀周围所有敌人"),
            new StoryTemplate("全服僵尸归顺（改生物法则）", "让僵尸变成友军且不再怕太阳且必掉钻石"),
            new StoryTemplate("苦力怕改烟花+反伤因果律", "以后苦力怕爆炸就变成烟花掉钻石，以后怪打我都反伤回自身"),
            new StoryTemplate("泥土合成钻石+挖石暴富", "以后两个泥土可以合成钻石，以后挖石头必掉钻石"),
            new StoryTemplate("瞬建安全屋·地狱门·宝箱", "在我面前建个黑曜石小屋并造个地狱门，片刻后身前浮现黄金宝箱"),
            new StoryTemplate("寻访村庄 / 跨界远行", "开启死亡不掉落，带我去最近的村庄"),
            new StoryTemplate("夷为平地·抽干水域", "把前方夷为平地并抽干周围的水，给我急迫10"),
            new StoryTemplate("净界安宁·禁Mod破坏（全局）", "从此真菌与幽匿不再于此界滋生，大地拒绝一切吞噬与侵蚀，天空永驻朗日晴空"),
            new StoryTemplate("时光倒流·战后复苏", "撤回刚才破坏的地形，我身上的伤势完全痊愈"),
            new StoryTemplate("摹 · 复写已收录的招式", "复写招式"),
            new StoryTemplate("赋与印 · 复写已收录的状态", "给我复写增益，给周围敌人复写减益"),
            new StoryTemplate("按状态 ID 施加与解除", "给我施加状态 minecraft:speed 2级 30秒，三秒后清除我的状态 minecraft:speed")
    );

    private static final Pattern DELAY_SEC_PATTERN = Pattern.compile("([一二三四五六七八九十\\d]+)\\s*(?:秒|息)后");
    private static final Pattern COORDS_PATTERN = Pattern.compile("(-?\\d+)\\s*[,，\\s]+\\s*(-?\\d+)\\s*[,，\\s]+\\s*(-?\\d+)");

    private StoryScriptCompiler() {
    }

    public static List<StoryBeat> compile(String script) {
        List<StoryBeat> beats = new ArrayList<>();
        if (script == null || script.isBlank()) {
            return beats;
        }
        if (script.trim().startsWith(AuthoredLaws.RECALL))
            return List.of(new StoryBeat(1, 0, script, SubjectSelector.SELF,
                    List.of(StoryAction.simple(ActionKind.NARRATION_ONLY, script)), "校对本人法则 · 查看原值和撤回结果", false));
        var dawn = DawnClause.read(script);
        if (dawn != null) {
            String note = dawn.problem().isEmpty() ? "待圈定钟和院界 · " + dawn.strikes() + " 响后候晓" : dawn.problem();
            return List.of(new StoryBeat(1, 0, script, SubjectSelector.SELF,
                    List.of(StoryAction.simple(ActionKind.NARRATION_ONLY, script)), note, false));
        }
        String normalized = script.replace("\r\n", "\n")
                .replace("然后", "，随后")
                .replace("紧接着", "，接着");
        String[] rawChunks = normalized.split("[。！？；，\\n]+");
        List<String> rawClauses = new ArrayList<>();
        for (String chunk : rawChunks) {
            expandCompoundClauses(chunk.trim(), rawClauses);
        }

        SubjectSelector prevSubject = SubjectSelector.AIMED_OR_NEAREST;
        int idx = 1;
        for (String raw : rawClauses) {
            String clause = raw.trim();
            if (clause.isEmpty()) {
                continue;
            }
            int delayTicks = idx == 1 ? 0 : 25;
            Matcher dm = DELAY_SEC_PATTERN.matcher(clause);
            if (dm.find()) {
                int sec = Math.max(1, Math.min(10, StoryDictionary.parseChineseNumber(dm.group(1), 2)));
                delayTicks = sec * 20;
            } else if (clause.startsWith("立刻") || clause.startsWith("瞬间") || clause.startsWith("同时") || clause.startsWith("马上")) {
                delayTicks = idx == 1 ? 0 : 5;
            } else if (clause.startsWith("片刻后")) {
                delayTicks = 30;
            }

            SubjectSelector subj = detectSubject(clause, prevSubject);
            if (subj != SubjectSelector.LAST_SUBJECT && subj != SubjectSelector.SELF) {
                prevSubject = subj;
            }

            List<StoryAction> actions = compileActionsForClause(clause);
            boolean understood = !actions.isEmpty();
            String preview;
            if (understood) {
                StringBuilder pb = new StringBuilder();
                for (int i = 0; i < actions.size(); i++) {
                    if (i > 0) pb.append(" + ");
                    pb.append(describeAction(actions.get(i)));
                }
                preview = String.format(Locale.ROOT, "✓ 第%d幕：%s", idx, pb);
            } else {
                actions = List.of(StoryAction.simple(ActionKind.NARRATION_ONLY, clause));
                preview = String.format(Locale.ROOT, "· 第%d幕：[仅作旁白] 未识别「%s」", idx, clause);
            }
            beats.add(new StoryBeat(idx, delayTicks, clause, subj, actions, preview, understood));
            idx++;
        }
        return beats;
    }

    private static SubjectSelector detectSubject(String c, SubjectSelector prevSubject) {
        if (c.contains("它") || c.contains("它们") || c.contains("其") || c.contains("那只") || c.contains("该目标")) {
            return SubjectSelector.LAST_SUBJECT;
        }
        if (c.contains("周围敌怪") || c.contains("周围怪物") || c.contains("所有怪物") || c.contains("周围敌人")
                || c.contains("所有敌人") || c.contains("群魔") || c.contains("敌人") || c.contains("清怪") || c.contains("团灭")) {
            if (c.contains("面前") && !c.contains("所有") && !c.contains("周围")) {
                return SubjectSelector.AIMED_OR_NEAREST;
            }
            return (c.contains("周围") || c.contains("所有") || c.contains("清怪") || c.contains("团灭"))
                    ? SubjectSelector.NEARBY_HOSTILES : SubjectSelector.AIMED_OR_NEAREST;
        }
        if (c.contains("面前") || c.contains("眼前") || c.contains("准星") || c.contains("前方这只")) {
            return SubjectSelector.AIMED_OR_NEAREST;
        }
        if (c.contains("我") || c.contains("自己") || c.contains("执笔人") || c.contains("自身")) {
            return SubjectSelector.SELF;
        }
        return prevSubject;
    }

    private static void expandCompoundClauses(String clause, List<String> out) {
        if (clause.isEmpty()) {
            return;
        }
        // Keep enchant/annotation lists ("锋利10和抢夺5..."), recipes ("泥土和石头合成"), rules ("以后...") intact
        boolean skipSplit = clause.contains("副手") || clause.contains("手上") || clause.contains("手里")
                || clause.contains("附魔") || clause.contains("朱批") || clause.contains("合成")
                || clause.contains("以后") || clause.contains("每当") || clause.contains("只要")
                || clause.contains("让") || clause.contains("村民");
        if (skipSplit) {
            out.add(clause);
            return;
        }
        if (clause.contains("并")) {
            String[] byBing = clause.split("并且|并");
            for (String sub : byBing) {
                expandCompoundClauses(sub.trim(), out);
            }
            return;
        }
        String giveVerb = null;
        if (clause.startsWith("给我")) giveVerb = "给我";
        else if (clause.startsWith("赐予我")) giveVerb = "赐予我";
        else if (clause.startsWith("赐予")) giveVerb = "赐予";
        if (giveVerb != null && clause.contains("和")) {
            String[] parts = clause.split("和");
            if (parts.length >= 2) {
                boolean allItemOrSet = true;
                for (int i = 1; i < parts.length; i++) {
                    String p = parts[i].trim();
                    if (!p.contains("全套") && !p.contains("神装") && StoryDictionary.resolveItemId(p) == null) {
                        allItemOrSet = false;
                        break;
                    }
                }
                if (allItemOrSet) {
                    for (int i = 0; i < parts.length; i++) {
                        String p = parts[i].trim();
                        if (p.isEmpty()) continue;
                        if (i > 0 && !p.startsWith("给") && !p.startsWith("来") && !p.startsWith("赐予")) {
                            p = giveVerb + p;
                        }
                        out.add(p);
                    }
                    return;
                }
            }
        }
        out.add(clause);
    }

    private static List<StoryAction> compileActionsForClause(String c) {
        List<StoryAction> registryActions = BrushRuleScript.parse(c);
        if (registryActions != null) return registryActions;
        List<StoryAction> out = new ArrayList<>();

        // 0. Villager Trade Rewrite ("把面前的村民交易改为1个泥土换64个钻石")
        StoryAction villagerTrade = tryCompileVillagerTradeNl(c);
        if (villagerTrade != null) {
            out.add(villagerTrade);
            return out;
        }

        // 1. Terrain Rollback ("撤回刚才破坏的地形")
        if ((c.contains("撤回") || c.contains("复原") || c.contains("还原") || c.contains("倒流"))
                && (c.contains("破坏") || c.contains("地形") || c.contains("爆炸") || c.contains("刚才") || c.contains("炸"))) {
            int radius = Math.max(8, Math.min(32, StoryDictionary.parseChineseNumber(c, 16)));
            out.add(new StoryAction(ActionKind.ROLLBACK_TERRAIN, "UNDO", "", radius, false));
            return out;
        }

        // 2. Natural-Language Causality Rules ("以后...") — check BEFORE explosion/heal/morph!
        StoryAction causality = tryCompileCausalityNl(c);
        if (causality != null) {
            out.add(causality);
            return out;
        }

        // 3. Natural-Language Dynamic Economy (Recipes / Block Drops)
        StoryAction economy = tryCompileEconomyNl(c);
        if (economy != null) {
            out.add(economy);
            return out;
        }

        // 4. Natural-Language Species Rules ("让僵尸变成友军且不再怕太阳...")
        StoryAction speciesRule = tryCompileSpeciesRuleNl(c);
        if (speciesRule != null) {
            out.add(speciesRule);
            return out;
        }

        // 5. Natural-Language GameRules & Global World Laws
        boolean addedRule = tryCompileGameRuleOrWorldLaw(c, out);
        if (addedRule) {
            return out;
        }

        // 6. Local Reality Zone ("此处 / 这片区域 / 建立...法则")
        if (c.contains("此处") || c.contains("这片区域") || c.contains("此地") || c.contains("法则区") || c.contains("建立")) {
            String zoneRule = detectZoneRule(c);
            if (zoneRule != null) {
                out.add(new StoryAction(ActionKind.CREATE_REALITY_ZONE, zoneRule, "", 24, false));
                return out;
            }
        }

        // 7. Offhand Item Enchantment + Vermilion Annotation ("给副手加上锋利10和引雷不朽")
        if (c.contains("副手") || c.contains("手上") || c.contains("手里") || c.contains("附魔") || c.contains("朱批")) {
            Map<String, Integer> ench = StoryDictionary.extractEnchantmentsWithLevels(c);
            int noteFlags = AuthorAnnotationManager.parseFlags(c);
            if (!ench.isEmpty() || noteFlags != 0) {
                StringBuilder eb = new StringBuilder();
                for (var e : ench.entrySet()) {
                    if (eb.length() > 0) eb.append(';');
                    eb.append(e.getKey()).append('=').append(e.getValue());
                }
                out.add(new StoryAction(ActionKind.ENCHANT_OR_ANNOTATE_ITEM, eb.toString(), c, noteFlags, false));
                return out;
            }
        }

        // 8. Self Powers: Flight, Invulnerability, XP, Buffs
        boolean matchedSelfPower = false;
        if (c.contains("飞行") || c.contains("能飞") || c.contains("飞起来")) {
            boolean disable = c.contains("取消") || c.contains("关闭") || c.contains("禁");
            out.add(new StoryAction(ActionKind.TOGGLE_FLIGHT, disable ? "OFF" : "ON", "", 0, !disable));
            matchedSelfPower = true;
        }
        if (c.contains("无敌") || c.contains("锁血") || c.contains("不死之身")) {
            boolean disable = c.contains("取消") || c.contains("关闭");
            int sec = Math.max(10, Math.min(600, StoryDictionary.parseChineseNumber(c, 120)));
            out.add(new StoryAction(ActionKind.SET_INVULNERABLE, disable ? "OFF" : "ON", "", sec, !disable));
            matchedSelfPower = true;
        }
        if ((c.contains("经验") && !c.contains("经验瓶") && !c.contains("经验修补")) || c.contains("升到") || c.contains("升级")) {
            int lv = Math.max(1, Math.min(500, StoryDictionary.parseChineseNumber(c, 30)));
            out.add(new StoryAction(ActionKind.GIVE_XP, "LEVELS", "", lv, false));
            matchedSelfPower = true;
        }
        if (!c.contains("失去") && !c.contains("失去了")) {
            Map<String, Integer> buffs = StoryDictionary.extractEffectsWithLevels(c);
            if (!buffs.isEmpty()) {
                for (var e : buffs.entrySet()) {
                    out.add(new StoryAction(ActionKind.APPLY_BUFF, e.getKey(), "", e.getValue(), false));
                }
                matchedSelfPower = true;
            }
        }

        // 9. Rain Items / Meteor / Fireball / TNT Rain ("天上下起钻石雨")
        boolean rainMatched = false;
        if ((c.contains("天上") || c.contains("天空") || c.contains("天降") || c.contains("下起") || c.contains("降下"))
                && (c.contains("雨") || c.contains("掉下") || c.contains("落下") || c.contains("砸") || c.contains("流星"))) {
            String rainTarget = null;
            if (c.contains("火球") || c.contains("流星") || c.contains("陨石")) rainTarget = "FIREBALL";
            else if (c.contains("TNT") || c.contains("tnt") || c.contains("炸弹")) rainTarget = "TNT";
            else if (c.contains("箭")) rainTarget = "ARROW";
            else {
                String itemId = StoryDictionary.resolveItemId(c);
                if (itemId != null) rainTarget = itemId;
            }
            if (rainTarget != null) {
                int cnt = Math.max(6, Math.min(48, StoryDictionary.parseChineseNumber(c, 18)));
                out.add(new StoryAction(ActionKind.RAIN_ITEMS, rainTarget, "", cnt, false));
                rainMatched = true;
            }
        }

        // 10. Sky / Weather / Time / Lightning
        if (!rainMatched) {
            if (c.contains("雷暴") || c.contains("雷雨") || c.contains("狂风暴雨")) {
                out.add(StoryAction.simple(ActionKind.SET_WEATHER, "THUNDER"));
            } else if (c.contains("下雨") || c.contains("大雨") || c.contains("阴雨") || c.contains("雨天")) {
                out.add(StoryAction.simple(ActionKind.SET_WEATHER, "RAIN"));
            } else if (c.contains("晴空") || c.contains("放晴") || c.contains("朗日") || c.contains("雨停") || c.contains("晴天") || c.contains("天晴")) {
                out.add(StoryAction.simple(ActionKind.SET_WEATHER, "CLEAR"));
            }
        }
        if (c.contains("清晨") || c.contains("黎明") || c.contains("日出") || c.contains("早上")) {
            out.add(StoryAction.simple(ActionKind.SET_TIME, "1000"));
        } else if (c.contains("正午") || c.contains("白昼") || c.contains("白天") || c.contains("中午")) {
            out.add(StoryAction.simple(ActionKind.SET_TIME, "6000"));
        } else if (c.contains("黄昏") || c.contains("日落") || c.contains("傍晚")) {
            out.add(StoryAction.simple(ActionKind.SET_TIME, "12500"));
        } else if (c.contains("午夜") || c.contains("深夜") || c.contains("骤暗") || c.contains("黑夜") || c.contains("夜晚") || c.contains("晚上")) {
            out.add(StoryAction.simple(ActionKind.SET_TIME, "18000"));
        }
        if (c.contains("天雷") || c.contains("闪电") || c.contains("雷击") || c.contains("劈下") || c.contains("落雷") || c.contains("打雷")) {
            int cnt = Math.max(1, Math.min(16, StoryDictionary.parseChineseNumber(c, 1)));
            out.add(new StoryAction(ActionKind.SUMMON_LIGHTNING, "", "", cnt, false));
        }

        // 11. Nearest Structure / Cross-Dimension / Blink / Home / Coords Teleport
        String structKey = StoryDictionary.resolveStructureKey(c);
        boolean wantsVisit = c.contains("找") || c.contains("去") || c.contains("前往") || c.contains("传送") || c.contains("带我");
        if (structKey != null && wantsVisit && !c.contains("建") && !c.contains("造") && !c.contains("盖")) {
            out.add(new StoryAction(ActionKind.TELEPORT_STRUCTURE, structKey, StoryDictionary.structureLabel(structKey), 0, false));
            return out;
        }
        if ((c.contains("去") || c.contains("前往") || c.contains("进入") || c.contains("传送") || c.contains("回"))
                && (c.contains("下界") || c.contains("地狱") || c.contains("末地") || c.contains("主世界"))
                && !c.contains("下界合金") && !c.contains("下界之星") && !c.contains("下界石英") && !c.contains("地狱岩")) {
            String dim = c.contains("末地") ? "minecraft:the_end" : (c.contains("主世界") ? "minecraft:overworld" : "minecraft:the_nether");
            out.add(StoryAction.simple(ActionKind.TELEPORT_DIMENSION, dim));
            return out;
        }
        if (c.contains("瞬移") || c.contains("闪现")) {
            int dist = Math.max(4, Math.min(64, StoryDictionary.parseChineseNumber(c, 20)));
            out.add(new StoryAction(ActionKind.BLINK_FORWARD, "FORWARD", "", dist, false));
            return out;
        }
        if (c.contains("回到家") || c.contains("回家") || c.contains("重生点") || c.contains("传送到")) {
            Matcher cm = COORDS_PATTERN.matcher(c);
            if (cm.find()) {
                out.add(new StoryAction(ActionKind.TELEPORT, "COORDS",
                        cm.group(1) + "," + cm.group(2) + "," + cm.group(3), 0, false));
            } else {
                out.add(StoryAction.simple(ActionKind.TELEPORT, "HOME"));
            }
            return out;
        }

        // 12. Instant Structures & Excavation
        if (c.contains("夷为平地") || c.contains("铲平") || c.contains("推平") || c.contains("开山")) {
            int r = Math.max(4, Math.min(12, StoryDictionary.parseChineseNumber(c, 7)));
            out.add(new StoryAction(ActionKind.EXCAVATE_AREA, "FLAT", "", r, false));
        } else if (c.contains("矿道") || c.contains("隧道") || c.contains("通道")) {
            int len = Math.max(6, Math.min(24, StoryDictionary.parseChineseNumber(c, 12)));
            out.add(new StoryAction(ActionKind.EXCAVATE_AREA, "TUNNEL", "", len, false));
        }
        if ((c.contains("抽干") || c.contains("排干") || c.contains("清除") || c.contains("清掉"))
                && (c.contains("水") || c.contains("岩浆") || c.contains("液体"))) {
            int r = Math.max(4, Math.min(12, StoryDictionary.parseChineseNumber(c, 8)));
            out.add(new StoryAction(ActionKind.EXCAVATE_AREA, "DRAIN_LIQUID", "", r, false));
        }

        if (c.contains("小屋") || c.contains("避难所") || c.contains("房子") || c.contains("安全屋") || c.contains("建家")) {
            String mat = StoryDictionary.resolveBlockId(c);
            out.add(new StoryAction(ActionKind.BUILD_STRUCTURE, "HOUSE", mat != null ? mat : "minecraft:oak_planks", 0, false));
        }
        if (c.contains("地狱门") || c.contains("下界传送门") || c.contains("传送门")) {
            out.add(new StoryAction(ActionKind.BUILD_STRUCTURE, "NETHER_PORTAL", "minecraft:obsidian", 0, false));
        }
        if (c.contains("穹顶") || c.contains("圆顶") || c.contains("保护罩") || c.contains("罩子")) {
            String mat = StoryDictionary.resolveBlockId(c);
            out.add(new StoryAction(ActionKind.BUILD_STRUCTURE, "DOME", mat != null ? mat : "minecraft:glass", 5, false));
        } else if ((c.contains("建") || c.contains("造") || c.contains("盖") || c.contains("修"))
                && (c.contains("碉堡") || c.contains("堡垒") || c.contains("高塔") || c.contains("瞭望塔"))) {
            String mat = StoryDictionary.resolveBlockId(c);
            out.add(new StoryAction(ActionKind.BUILD_STRUCTURE, "FORTRESS", mat != null ? mat : "minecraft:stone_bricks", 0, false));
        }

        // 13. Wall / Bridge / Block Transform / Chest (existing behaviors preserved)
        if (c.contains("筑墙") || c.contains("城墙") || c.contains("屏障") || c.contains("升起一道")) {
            String bId = StoryDictionary.resolveBlockId(c);
            out.add(new StoryAction(ActionKind.BUILD_WALL, bId != null ? bId : "minecraft:stone_bricks", "", 0, false));
        }
        if (c.contains("水墨桥") || c.contains("水墨长桥") || c.contains("搭桥") || c.contains("铺开一条")) {
            out.add(new StoryAction(ActionKind.BUILD_INK_BRIDGE, "minecraft:tinted_glass", "", 12, false));
        }
        if ((c.contains("化作") || c.contains("变成") || c.contains("变作"))
                && (c.contains("方块") || c.contains("石头") || c.contains("泥土") || c.contains("尽数")
                || c.contains("周围") || c.contains("脚下") || StoryDictionary.resolveBlockId(c) != null)
                && !c.contains("宝箱") && !c.contains("城墙") && !c.contains("桥") && !c.contains("小屋")) {
            String[] split = c.split("化作|变成|变作", 2);
            String fromId = split.length > 0 ? StoryDictionary.resolveBlockId(split[0]) : null;
            String toId = split.length > 1 ? StoryDictionary.resolveBlockId(split[1]) : null;
            if (toId != null) {
                out.add(new StoryAction(ActionKind.TRANSFORM_BLOCKS,
                        fromId != null ? fromId : "*", toId, 6, false));
            }
        }
        if (c.contains("宝箱") || c.contains("宝藏")) {
            String theme = "MYSTERY";
            if (c.contains("黄金") || c.contains("金")) theme = "GOLD";
            else if (c.contains("钻石")) theme = "DIAMOND";
            else if (c.contains("武器") || c.contains("剑")) theme = "WEAPON";
            else if (c.contains("食物") || c.contains("粮")) theme = "FOOD";
            out.add(StoryAction.simple(ActionKind.SPAWN_TREASURE_CHEST, theme));
        }

        // 14. Combat, Elemental Storms, Explosions, HP Rewrite, Morph, Summon
        if (c.contains("黑洞") || c.contains("吸过来") || c.contains("漩涡")) {
            out.add(new StoryAction(ActionKind.ELEMENTAL_STORM, "VORTEX", "", 16, false));
        }
        if (c.contains("冰封") || c.contains("冰霜") || c.contains("极寒")) {
            out.add(new StoryAction(ActionKind.ELEMENTAL_STORM, "ICE", "", 14, false));
        }
        if (c.contains("火海") || c.contains("烈焰吞没") || c.contains("全烧死")) {
            out.add(new StoryAction(ActionKind.ELEMENTAL_STORM, "FIRE", "", 14, false));
        }
        if (c.contains("爆炸") || c.contains("大爆炸") || c.contains("核爆") || c.contains("引爆") || c.contains("轰炸")) {
            float pow = c.contains("核爆") || c.contains("大爆炸") ? 8.0f : 4.5f;
            out.add(new StoryAction(ActionKind.EXPLOSION, c.contains("不毁") ? "SAFE" : "DESTROY", "", Math.round(pow * 10), false));
        }
        if (c.contains("血量改成") || c.contains("生命改成") || c.contains("血量设为") || c.contains("只剩")) {
            float hp = Math.max(1.0f, (float) StoryDictionary.parseChineseNumber(c, 1));
            out.add(new StoryAction(ActionKind.SET_ENTITY_HP, Float.toString(hp), "", Math.round(hp), false));
        }

        // Morph & Summon Entities
        if ((c.contains("化作") || c.contains("变成") || c.contains("变作"))
                && !c.contains("方块") && !c.contains("宝箱") && !c.contains("城墙") && !c.contains("桥")
                && StoryDictionary.resolveBlockId(c.substring(Math.max(0, Math.max(c.indexOf("化作"), Math.max(c.indexOf("变成"), c.indexOf("变作")))))) == null) {
            boolean isSummon = c.contains("召唤") || c.contains("水墨翻涌") || c.contains("凭空") || c.contains("守护") || c.contains("忠诚");
            String etId = extractEntityIdInSentence(c, "化作", "变成", "变作");
            if (etId != null) {
                String label = resolveEntityLabel(etId);
                if (isSummon) {
                    int cnt = Math.max(1, Math.min(8, StoryDictionary.parseChineseNumber(c, 1)));
                    boolean loyal = c.contains("忠诚") || c.contains("守护") || c.contains("友军") || c.contains("护在");
                    out.add(new StoryAction(ActionKind.SUMMON_ENTITY, etId, label, cnt, loyal));
                } else {
                    out.add(new StoryAction(ActionKind.MORPH_ENTITY, etId, label, 1, false));
                }
            }
        } else if (c.contains("召唤") || c.contains("走出") || c.contains("出现") || c.contains("降临") || c.contains("刷出")) {
            String etId = extractEntityIdInSentence(c, "召唤", "走出", "出现", "降临", "刷出");
            if (etId != null) {
                String label = resolveEntityLabel(etId);
                int cnt = Math.max(1, Math.min(8, StoryDictionary.parseChineseNumber(c, 1)));
                boolean loyal = c.contains("忠诚") || c.contains("守护") || c.contains("友军") || c.contains("护在");
                out.add(new StoryAction(ActionKind.SUMMON_ENTITY, etId, label, cnt, loyal));
            }
        }

        if (c.contains("失去所有力量") || c.contains("失去了所有力量") || c.contains("脆弱") || c.contains("碎裂") || c.contains("破防")) {
            out.add(StoryAction.simple(ActionKind.MAKE_FRAGILE, ""));
        }
        if (c.contains("静止") || c.contains("冻结") || c.contains("时间凝固") || c.contains("定住")) {
            out.add(new StoryAction(ActionKind.TIME_FREEZE, "", "", 120, false));
        }
        if (c.contains("沉睡") || c.contains("失忆") || c.contains("放下敌意") || c.contains("停战")) {
            out.add(StoryAction.simple(ActionKind.PACIFY_SLEEP, ""));
        }
        if (c.contains("痊愈") || c.contains("恢复") || c.contains("满血") || c.contains("愈合")
                || c.contains("回血") || c.contains("加血") || c.contains("补血") || c.contains("治疗") || c.contains("吃饱") || c.contains("奶我")) {
            out.add(StoryAction.simple(ActionKind.FULL_HEAL, ""));
        }
        if (c.contains("浮空") || c.contains("击飞") || c.contains("升空") || c.contains("坠落")) {
            int h = Math.max(4, Math.min(32, StoryDictionary.parseChineseNumber(c, 10)));
            out.add(new StoryAction(ActionKind.LEVITATE_LAUNCH, c.contains("坠落") ? "SLAM" : "LIFT", "", h, false));
        }
        if (c.contains("倒下") || c.contains("终章") || c.contains("陨落") || c.contains("死去") || c.contains("抹杀")
                || c.contains("杀死") || c.contains("秒杀") || c.contains("干掉") || c.contains("消灭")
                || c.contains("清怪") || c.contains("团灭") || c.contains("去死")) {
            out.add(StoryAction.simple(ActionKind.NARRATIVE_KILL, ""));
        }

        // 15. Give Items / Full Gear Sets ("给我64个钻石 / 来一套下界合金 / 给我把概念刀")
        if (!matchedSelfPower && (c.contains("给我") || c.contains("来一") || c.contains("来把") || c.contains("来个")
                || c.contains("赐予") || c.contains("拿到") || c.contains("获得") || c.contains("生成"))) {
            if (c.contains("神装")) {
                out.add(new StoryAction(ActionKind.GIVE_ITEM, "SET_GOD", "神级下界合金套装", 1, true));
            } else if (c.contains("全套下界合金") || c.contains("下界合金套") || c.contains("一套下界合金")) {
                out.add(new StoryAction(ActionKind.GIVE_ITEM, "SET_NETHERITE", "全套下界合金装备", 1, false));
            } else if (c.contains("全套钻石") || c.contains("钻石套") || c.contains("一套钻石")) {
                out.add(new StoryAction(ActionKind.GIVE_ITEM, "SET_DIAMOND", "全套钻石装备", 1, false));
            } else {
                String itemId = StoryDictionary.resolveItemId(c);
                if (itemId != null) {
                    int cnt = Math.max(1, Math.min(512, StoryDictionary.parseChineseNumber(c, 1)));
                    out.add(new StoryAction(ActionKind.GIVE_ITEM, itemId, itemId, cnt, false));
                }
            }
        }

        return out;
    }

    @Nullable
    private static StoryAction tryCompileVillagerTradeNl(String c) {
        if (!c.contains("村民")) {
            return null;
        }
        if (!(c.contains("交易") || c.contains("换成") || c.contains("改为") || c.contains("改成") || c.contains("换"))) {
            return null;
        }
        String body = c;
        for (String marker : new String[]{"交易改为", "交易改成", "交易变成", "交易换为", "交易换成", "改为", "改成", "换为", "换成"}) {
            int idx = c.indexOf(marker);
            if (idx >= 0) {
                body = c.substring(idx + marker.length()).trim();
                break;
            }
        }
        String[] sides = body.split("兑换|交换|换|->|→", 2);
        if (sides.length != 2) {
            return null;
        }
        String costId = StoryDictionary.resolveItemId(sides[0]);
        String resId = StoryDictionary.resolveItemId(sides[1]);
        if (costId == null || resId == null) {
            return null;
        }
        int costCnt = Math.max(1, Math.min(64, StoryDictionary.parseChineseNumber(sides[0], 1)));
        int resCnt = Math.max(1, Math.min(64, StoryDictionary.parseChineseNumber(sides[1], 1)));
        boolean replaceAll = !c.contains("追加") && !c.contains("新增") && !c.contains("添加");
        return new StoryAction(ActionKind.REWRITE_VILLAGER_TRADE,
                costId + ":" + costCnt, resId + ":" + resCnt, 0, replaceAll);
    }

    @Nullable
    private static StoryAction tryCompileCausalityNl(String c) {
        if (c.contains("受击天雷")) {
            return new StoryAction(ActionKind.ADD_CAUSALITY_NL, "MOB_HURT_PLAYER|hostile", "LIGHTNING_STRIKE|", 0, false);
        }
        if (c.contains("击杀回血")) {
            return new StoryAction(ActionKind.ADD_CAUSALITY_NL, "ENTITY_DEATH|hostile", "KILL_HEAL|6", 0, false);
        }
        if (c.contains("安全回家")) {
            return new StoryAction(ActionKind.ADD_CAUSALITY_NL, "MOB_HURT_PLAYER|hostile", "TELEPORT_SAFE_HOME|", 0, false);
        }
        boolean hasRuleMarker = c.contains("以后") || c.contains("每当") || c.contains("只要") || (c.contains("当") && c.contains("就"));
        if (!hasRuleMarker) {
            return null;
        }
        if (c.contains("苦力怕") && (c.contains("爆") || c.contains("炸"))) {
            String dropId = StoryDictionary.resolveItemId(c);
            return new StoryAction(ActionKind.ADD_CAUSALITY_NL, "EXPLOSION|minecraft:creeper",
                    "CANCEL_FIREWORK_LOOT|" + (dropId != null ? dropId : "minecraft:diamond"), 0, false);
        }
        if (c.contains("弹幕") || c.contains("投射物") || (c.contains("射") && (c.contains("变") || c.contains("化作")))) {
            String itemId = StoryDictionary.resolveItemId(c);
            if (itemId != null) {
                return new StoryAction(ActionKind.ADD_CAUSALITY_NL, "PROJECTILE_LAUNCH|hostile",
                        "REPLACE_PROJECTILE|" + itemId, 0, false);
            }
        }
        if ((c.contains("杀") || c.contains("击杀") || c.contains("消灭")) && (c.contains("回血") || c.contains("治疗") || c.contains("加血"))) {
            int amt = Math.max(2, Math.min(100, StoryDictionary.parseChineseNumber(c, 6)));
            return new StoryAction(ActionKind.ADD_CAUSALITY_NL, "ENTITY_DEATH|hostile", "KILL_HEAL|" + amt, 0, false);
        }
        if ((c.contains("怪") || c.contains("敌") || c.contains("Boss") || c.contains("受击"))
                && (c.contains("打我") || c.contains("攻击") || c.contains("受伤") || c.contains("受击"))) {
            if (c.contains("回家") || c.contains("重生点")) {
                return new StoryAction(ActionKind.ADD_CAUSALITY_NL, "MOB_HURT_PLAYER|hostile", "TELEPORT_SAFE_HOME|", 0, false);
            }
            if (c.contains("雷") || c.contains("劈")) {
                return new StoryAction(ActionKind.ADD_CAUSALITY_NL, "MOB_HURT_PLAYER|hostile", "LIGHTNING_STRIKE|", 0, false);
            }
            if (c.contains("回血") || c.contains("治疗") || c.contains("加血")) {
                return new StoryAction(ActionKind.ADD_CAUSALITY_NL, "MOB_HURT_PLAYER|hostile", "DAMAGE_TO_HEAL|", 0, false);
            }
            if (c.contains("反伤") || c.contains("反弹") || c.contains("死")) {
                return new StoryAction(ActionKind.ADD_CAUSALITY_NL, "MOB_HURT_PLAYER|hostile", "THORNS_REFLECT|", 0, false);
            }
        }
        if ((c.contains("禁止") || c.contains("不准") || c.contains("无法")) && (c.contains("回血") || c.contains("治疗"))) {
            return new StoryAction(ActionKind.ADD_CAUSALITY_NL, "ENTITY_HEAL|hostile", "CANCEL_DENY|", 0, false);
        }
        return null;
    }

    @Nullable
    private static StoryAction tryCompileEconomyNl(String c) {
        if (c.contains("合成")) {
            String[] sides = c.split("可以合成|能够合成|能合成|合成", 2);
            if (sides.length == 2) {
                String left = sides[0].replaceFirst("^以后|^只要", "").trim();
                String right = sides[1].trim();
                String[] parts = left.split("[和与+加、]+");
                List<String> ings = new ArrayList<>();
                for (String p : parts) {
                    String iid = StoryDictionary.resolveItemId(p);
                    if (iid != null) {
                        int count = Math.max(1, Math.min(9, StoryDictionary.parseChineseNumber(p, 1)));
                        for (int k = 0; k < count && ings.size() < 9; k++) {
                            ings.add(iid);
                        }
                    }
                }
                String resId = StoryDictionary.resolveItemId(right);
                if (!ings.isEmpty() && resId != null) {
                    int outCnt = Math.max(1, Math.min(64, StoryDictionary.parseChineseNumber(right, 1)));
                    boolean shapeless = !c.contains("有序") && !c.contains("按形状");
                    return new StoryAction(ActionKind.ADD_ECONOMY_NL, "RECIPE",
                            String.join("+", ings) + "->" + resId + ":" + outCnt, outCnt, shapeless);
                }
            }
        }
        if ((c.contains("挖") || c.contains("破坏") || c.contains("撸"))
                && (c.contains("掉") || c.contains("爆"))) {
            String[] sides = c.split("必掉|掉落|掉|爆出|爆", 2);
            if (sides.length == 2) {
                String blockId = StoryDictionary.resolveBlockId(sides[0]);
                String itemId = StoryDictionary.resolveItemId(sides[1]);
                if (blockId != null && itemId != null) {
                    int chancePct = 100;
                    Matcher pm = Pattern.compile("(\\d{1,3})\\s*%").matcher(c);
                    if (pm.find()) {
                        chancePct = Math.max(1, Math.min(100, Integer.parseInt(pm.group(1))));
                    } else if (c.contains("一半概率") || c.contains("半概率")) {
                        chancePct = 50;
                    }
                    int cnt = Math.max(1, Math.min(64, StoryDictionary.parseChineseNumber(sides[1], 1)));
                    return new StoryAction(ActionKind.ADD_ECONOMY_NL, "BLOCK_DROP",
                            blockId + "->" + itemId + ":" + cnt, chancePct, true);
                }
            }
        }
        return null;
    }

    @Nullable
    private static StoryAction tryCompileSpeciesRuleNl(String c) {
        boolean hasSpeciesIntent = c.contains("友军") || c.contains("盟友") || c.contains("友好")
                || c.contains("怕太阳") || c.contains("自燃") || c.contains("不爆炸") || c.contains("不再爆炸")
                || c.contains("必掉") || c.contains("固定掉落") || c.contains("不再回血") || c.contains("禁止回血")
                || ((c.contains("全服") || c.contains("所有") || c.contains("让")) && (c.contains("血量") || c.contains("攻击力") || c.contains("掉落")));
        if (!hasSpeciesIntent) {
            return null;
        }
        String entityId = StoryDictionary.resolveEntityId(c);
        if (entityId == null) {
            return null;
        }
        List<String> patches = new ArrayList<>();
        if (c.contains("友军") || c.contains("盟友") || c.contains("友好") || c.contains("不再攻击")) {
            patches.add("role=ALLY");
        } else if (c.contains("背景板") || c.contains("无害")) {
            patches.add("role=BACKGROUND");
        }
        if ((c.contains("不") || c.contains("免疫") || c.contains("无惧"))
                && (c.contains("怕太阳") || c.contains("自燃") || c.contains("燃烧") || c.contains("阳光") || c.contains("晒"))) {
            patches.add("sunBurn=OFF");
        }
        if (c.contains("不爆炸") || c.contains("不再爆炸") || c.contains("禁爆")) {
            patches.add("explosion=CANCEL");
        }
        if (c.contains("不再回血") || c.contains("禁止回血")) {
            patches.add("blockHeal=true");
        }
        if (c.contains("必掉") || c.contains("掉落")) {
            int idx = c.contains("必掉") ? c.indexOf("必掉") : c.indexOf("掉落");
            String itemId = StoryDictionary.resolveItemId(c.substring(idx));
            if (itemId != null) {
                patches.add("drop=" + itemId);
            }
        }
        if (c.contains("血量改成") || c.contains("生命改成") || c.contains("血量设为")) {
            int hp = Math.max(1, StoryDictionary.parseChineseNumber(c, 100));
            patches.add("maxHp=" + hp);
        }
        if (c.contains("攻击力改成") || c.contains("伤害改成")) {
            int atk = Math.max(0, StoryDictionary.parseChineseNumber(c, 10));
            patches.add("attack=" + atk);
        }
        if (patches.isEmpty()) {
            return null;
        }
        return new StoryAction(ActionKind.SET_SPECIES_RULE_NL, entityId, String.join(";", patches), 0, false);
    }

    private static boolean tryCompileGameRuleOrWorldLaw(String c, List<StoryAction> out) {
        // Everyday Chinese GameRules
        if (c.contains("死亡不掉落") || c.contains("死亡保留背包")) {
            boolean disable = c.contains("关闭") || c.contains("取消");
            out.add(new StoryAction(ActionKind.SET_GAMERULE_NL, "keepInventory", disable ? "false" : "true", 0, !disable));
            return true;
        }
        if (c.contains("死亡掉落") && (c.contains("开启") || c.contains("打开"))) {
            out.add(new StoryAction(ActionKind.SET_GAMERULE_NL, "keepInventory", "false", 0, false));
            return true;
        }
        if (c.contains("摔落伤害")) {
            boolean off = c.contains("关闭") || c.contains("禁止") || c.contains("免疫") || c.contains("无");
            out.add(new StoryAction(ActionKind.SET_GAMERULE_NL, "fallDamage", off ? "false" : "true", 0, !off));
            return true;
        }
        if (c.contains("火焰蔓延") || c.contains("火势蔓延")) {
            boolean off = c.contains("关闭") || c.contains("禁止") || c.contains("不");
            out.add(new StoryAction(ActionKind.SET_GAMERULE_NL, "doFireTick", off ? "false" : "true", 0, !off));
            return true;
        }
        if (c.contains("自然刷怪")) {
            boolean off = c.contains("关闭") || c.contains("禁止") || c.contains("停");
            out.add(new StoryAction(ActionKind.SET_GAMERULE_NL, "doMobSpawning", off ? "false" : "true", 0, !off));
            return true;
        }

        // Global gravity
        if ((c.contains("低重力") || c.contains("失重") || c.contains("重力")) && !c.contains("此处") && !c.contains("此地")) {
            if (c.contains("恢复") || c.contains("正常重力")) {
                out.add(new StoryAction(ActionKind.SET_WORLD_LAW, "global_gravity_scale", "1.0", 0, false));
                return true;
            }
            if (c.contains("低重力") || c.contains("失重") || c.contains("月球")) {
                out.add(new StoryAction(ActionKind.SET_WORLD_LAW, "global_gravity_scale", "0.25", 0, false));
                return true;
            }
        }

        // Classic Global World Laws (exact preservation!)
        boolean isGlobalLawSentence = c.contains("从此") || c.contains("不再") || c.contains("拒绝")
                || c.contains("禁止") || c.contains("阻止") || c.contains("阻断") || c.contains("停止")
                || c.contains("永驻") || c.contains("永夜") || c.contains("全域") || c.contains("全界")
                || c.contains("世间") || c.contains("互相攻伐") || c.contains("混战")
                || c.contains("伤害翻倍") || c.contains("双倍伤害") || c.contains("伤害减半")
                || c.contains("锁定演化") || c.contains("冻结演化");
        if (c.contains("不再") && (c.contains("滋生") || c.contains("生成") || c.contains("刷怪") || c.contains("诞生"))) {
            List<String> mods = StoryDictionary.resolveModNamespacesInText(c);
            if (mods.isEmpty()) {
                out.add(new StoryAction(ActionKind.SET_WORLD_LAW, "mod_spawn:all_hostile", "false", 0, false));
            } else {
                for (String ns : mods) {
                    out.add(new StoryAction(ActionKind.SET_WORLD_LAW, "mod_spawn:" + ns, "false", 0, false));
                }
            }
        }
        if (c.contains("拒绝") && (c.contains("吞噬") || c.contains("侵蚀") || c.contains("破坏"))
                || c.contains("禁止地形破坏") || c.contains("禁止一切破坏") || c.contains("怪物破坏方块")) {
            out.add(new StoryAction(ActionKind.SET_WORLD_LAW, "mod_terrain_grief", "false", 0, false));
        }
        if (c.contains("阻断感染") || c.contains("停止感染") || c.contains("禁止传染")) {
            out.add(new StoryAction(ActionKind.SET_WORLD_LAW, "mod_infection_spread", "false", 0, false));
        }
        if (c.contains("锁定演化") || c.contains("冻结演化") || c.contains("休眠")) {
            out.add(new StoryAction(ActionKind.SET_WORLD_LAW, "mod_evolution_lock", "true", 0, false));
        }
        if (c.contains("互相攻伐") || c.contains("混战") || c.contains("大乱斗") || c.contains("陷入混乱")) {
            out.add(new StoryAction(ActionKind.SET_WORLD_LAW, "mod_ai_aggression", "CHAOS", 0, false));
        }
        if (c.contains("伤害翻倍") || c.contains("双倍伤害")) {
            out.add(new StoryAction(ActionKind.SET_WORLD_LAW, "global_damage_scale", "2.0", 0, false));
        } else if (c.contains("伤害减半")) {
            out.add(new StoryAction(ActionKind.SET_WORLD_LAW, "global_damage_scale", "0.5", 0, false));
        } else if (c.contains("全界和平") || c.contains("绝对和平")) {
            out.add(new StoryAction(ActionKind.SET_WORLD_LAW, "mod_ai_aggression", "PEACEFUL", 0, false));
            out.add(new StoryAction(ActionKind.SET_WORLD_LAW, "global_damage_scale", "0.0", 0, false));
        }
        if (c.contains("永驻") && (c.contains("晴") || c.contains("朗日"))) {
            out.add(new StoryAction(ActionKind.SET_WORLD_LAW, "lock_weather", "CLEAR", 0, false));
            out.add(new StoryAction(ActionKind.SET_WORLD_LAW, "lock_time", "DAY", 0, false));
        } else if (c.contains("永夜") || c.contains("永驻黑夜")) {
            out.add(new StoryAction(ActionKind.SET_WORLD_LAW, "lock_time", "NIGHT", 0, false));
        }
        return !out.isEmpty() && isGlobalLawSentence;
    }

    @Nullable
    private static String detectZoneRule(String c) {
        if (c.contains("失重") || c.contains("低重力") || c.contains("漂浮")) return "LOW_GRAVITY";
        if (c.contains("超重") || c.contains("沉重")) return "HIGH_GRAVITY";
        if (c.contains("禁火") || c.contains("灭火") || c.contains("无火")) return "NO_FIRE";
        if (c.contains("禁刷怪") || c.contains("无怪") || c.contains("驱散生成")) return "NO_MOB_SPAWN";
        if (c.contains("禁爆炸") || c.contains("防爆")) return "NO_EXPLOSION";
        if (c.contains("和平") || c.contains("无敌意") || c.contains("休战")) return "PEACEFUL";
        if (c.contains("加速") || c.contains("疾行")) return "HASTE";
        if (c.contains("迟缓") || c.contains("泥沼")) return "SLOW";
        return null;
    }

    @Nullable
    private static String extractEntityIdInSentence(String clause, String... verbs) {
        for (String v : verbs) {
            int pos = clause.indexOf(v);
            if (pos >= 0) {
                String after = StoryDictionary.resolveEntityId(clause.substring(pos + v.length()));
                if (after != null) return after;
            }
        }
        return StoryDictionary.resolveEntityId(clause);
    }

    private static String resolveEntityLabel(String entityId) {
        EntityType<?> et = StoryDictionary.resolveEntityType(entityId);
        if (et != null) {
            try {
                return et.getDescription().getString();
            } catch (Throwable ignored) {
            }
        }
        int colon = entityId.indexOf(':');
        return colon >= 0 ? entityId.substring(colon + 1) : entityId;
    }

    private static String describeAction(StoryAction a) {
        return switch (a.kind()) {
            case SET_WEATHER -> "[天气→" + a.paramA() + "]";
            case SET_TIME -> "[时间→" + a.paramA() + "]";
            case SUMMON_LIGHTNING -> "[真天雷×" + a.intParam() + "]";
            case MORPH_ENTITY -> "[变形→" + a.paramB() + "]";
            case SUMMON_ENTITY -> (a.boolParam() ? "[忠诚召唤 " : "[召唤 ") + a.paramB() + "×" + a.intParam() + "]";
            case MAKE_FRAGILE -> "[破防脆弱+破锁血]";
            case TIME_FREEZE -> "[真实时间冻结]";
            case PACIFY_SLEEP -> "[清空仇恨/沉睡]";
            case FULL_HEAL -> "[痊愈回满]";
            case LEVITATE_LAUNCH -> "[御空" + ("SLAM".equals(a.paramA()) ? "坠击]" : "升空]");
            case NARRATIVE_KILL -> "[叙事终章判死]";
            case BUILD_WALL -> "[水墨筑墙(" + a.paramA() + ")]";
            case BUILD_INK_BRIDGE -> "[12格水墨长桥(30s)]";
            case TRANSFORM_BLOCKS -> "[方块替换 " + a.paramA() + "→" + a.paramB() + "]";
            case SPAWN_TREASURE_CHEST -> "[浮现战利品宝箱(" + a.paramA() + ")]";
            case TELEPORT -> "[空间传送→" + a.paramA() + "]";
            case CREATE_REALITY_ZONE -> "[局部法则区:" + a.paramA() + "]";
            case SET_WORLD_LAW -> "[世界法 " + a.paramA() + "=" + a.paramB() + "]";
            case NARRATION_ONLY -> "[旁白]";
            case GIVE_ITEM -> a.paramA().startsWith("SET_")
                    ? "[赐予套装:" + a.paramB() + "]"
                    : "[赐予 " + a.paramA() + "×" + a.intParam() + "]";
            case RAIN_ITEMS -> "[天降奇雨:" + a.paramA() + "×" + a.intParam() + "]";
            case ENCHANT_OR_ANNOTATE_ITEM -> "[副手天道附魔/朱批]";
            case APPLY_BUFF -> "[赋予增益 " + a.paramA() + " Lv." + a.intParam() + "]";
            case TOGGLE_FLIGHT -> a.boolParam() ? "[开启苍穹飞行]" : "[关闭飞行]";
            case SET_INVULNERABLE -> a.boolParam() ? "[开启不灭无敌(" + a.intParam() + "s)]" : "[关闭无敌]";
            case GIVE_XP -> "[赐予经验+" + a.intParam() + "级]";
            case EXPLOSION -> "[叙事爆轰]";
            case ELEMENTAL_STORM -> "[元素领域:" + a.paramA() + "]";
            case SET_ENTITY_HP -> "[锁定生命→" + a.paramA() + "]";
            case EXCAVATE_AREA -> "[地貌重塑:" + a.paramA() + "]";
            case BUILD_STRUCTURE -> "[瞬建奇观:" + a.paramA() + "]";
            case TELEPORT_DIMENSION -> "[跨界传送→" + a.paramA() + "]";
            case TELEPORT_STRUCTURE -> "[瞬移最近" + a.paramB() + "]";
            case BLINK_FORWARD -> "[前向瞬移" + a.intParam() + "格]";
            case SET_SPECIES_RULE_NL -> "[全服族群改写 " + a.paramA() + "]";
            case ADD_CAUSALITY_NL -> "[新增因果律:" + a.paramA() + "→" + a.paramB() + "]";
            case ADD_ECONOMY_NL -> "[改写" + ("RECIPE".equals(a.paramA()) ? "合成表" : "掉落表") + ":" + a.paramB() + "]";
            case REWRITE_VILLAGER_TRADE -> "[改写村民交易 " + a.paramA() + "→" + a.paramB() + "]";
            case SET_GAMERULE_NL -> "[GameRule " + a.paramA() + "=" + a.paramB() + "]";
            case ROLLBACK_TERRAIN -> "[回溯附近" + a.intParam() + "格地形]";
            case REPLAY_BRUSH_SKILL -> "[摹 · 复写已收录招式]";
            case REPLAY_BRUSH_EFFECTS -> a.boolParam() ? "[赋 · 复写增益]" : "[印 · 复写减益]";
            case WRITE_REGISTRY_EFFECT -> a.boolParam()
                    ? "[施加 " + a.paramA() + " " + a.intParam() + "级 " + a.paramB() + "秒]"
                    : "[涤 · 清除 " + a.paramA() + "]";
            case ANOMALY_RULE -> "[异常法 · " + (a.boolParam() ? "设立" : "撤销") + a.paramA() + "]";
            case MOD_SPAWN_RULE -> "[" + a.paramA() + (a.boolParam() ? " 恢复生成]" : " 禁止生成]");
        };
    }
}
