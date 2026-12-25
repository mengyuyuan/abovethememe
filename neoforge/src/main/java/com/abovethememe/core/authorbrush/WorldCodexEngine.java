package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.network.AuthorBrushNetworkHelper;
import com.abovethememe.world.AuthorManuscriptWorldData;
import com.abovethememe.world.AuthorManuscriptWorldData.CausalityRule;
import com.abovethememe.world.AuthorManuscriptWorldData.CustomAuthorRecipe;
import com.abovethememe.world.AuthorManuscriptWorldData.DropOverrideRule;
import com.abovethememe.world.AuthorManuscriptWorldData.SpeciesRule;
import com.abovethememe.world.AuthorRealityWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bidirectional World-to-Text Engine ("宇宙法典 · 规则文本化双向引擎"):
 * Renders the live state of MC & all loaded mods into 6 human-editable Chinese text chapters,
 * and compiles edits/additions/deletions (with live validation & 10-step undo) back into game reality.
 */
public final class WorldCodexEngine {

    public static final int CHAPTER_COUNT = 6;
    public static final String[] CHAPTER_TITLES = {
            "第壹章 · 物理与自然定律",
            "第贰章 · 生物族群与准心个体",
            "第叁章 · 物品、合成与方块法则",
            "第肆章 · 模组与 GameRules 总账",
            "第伍章 · 因果剧本律",
            "第陆章 · 实时世界实录"
    };

    public record CodexSnippet(String label, String line, String tooltip) {}

    public record ValidationResult(int validRules, int unknownLines, List<String> hints) {}

    public record ApplyResult(int applied, int errors, List<String> messages) {}

    private record CodexUndoSnapshot(
            CompoundTag realityTag,
            CompoundTag manuscriptTag,
            Map<String, String> gameRulesSnapshot
    ) {}

    private static final int MAX_UNDO = 10;
    private static final Deque<CodexUndoSnapshot> UNDO_STACK = new ArrayDeque<>();
    private static final Pattern LOG_ID_PATTERN = Pattern.compile("^\\[#(\\d+)]");
    private static final Pattern EVENT_ID_PATTERN = Pattern.compile("^\\[实录事件\\s*#(\\d+)]");
    private static final Pattern CHAPTER_HDR_PATTERN = Pattern.compile("^===\\s*第.+章.+===$");

    private WorldCodexEngine() {
    }

    public static synchronized void clearUndoHistory() {
        UNDO_STACK.clear();
    }

    public static synchronized void pushUndoSnapshot(MinecraftServer server) {
        AuthorRealityWorldData real = AuthorRealityWorldData.get(server);
        AuthorManuscriptWorldData man = AuthorManuscriptWorldData.get(server);
        Map<String, String> grMap = new LinkedHashMap<>();
        for (var e : AuthorWorldLawManager.collectAllGameRules(server)) {
            grMap.put(e.name(), e.value());
        }
        while (UNDO_STACK.size() >= MAX_UNDO) {
            UNDO_STACK.removeFirst();
        }
        UNDO_STACK.addLast(new CodexUndoSnapshot(real.save(new CompoundTag(),com.abovethememe.port.Port.registries()), man.save(new CompoundTag(),com.abovethememe.port.Port.registries()), grMap));
    }

    public static synchronized boolean undoLastCodexEdit(MinecraftServer server, @Nullable ServerPlayer actor) {
        if (UNDO_STACK.isEmpty()) {
            if (actor != null) {
                actor.displayClientMessage(Component.literal("⚠ 宇宙法典暂无可撤回的上一版快照。").withStyle(ChatFormatting.YELLOW), true);
            }
            return false;
        }
        CodexUndoSnapshot snap = UNDO_STACK.removeLast();
        AuthorRealityWorldData.get(server).restoreFromTag(snap.realityTag());
        AuthorManuscriptWorldData.get(server).restoreFromTag(snap.manuscriptTag());
        for (var entry : snap.gameRulesSnapshot().entrySet()) {
            AuthorWorldLawManager.setGameRule(server, entry.getKey(), entry.getValue());
        }
        for (var rule : AuthorManuscriptWorldData.get(server).getSpeciesRules().values()) {
            AuthorSpeciesRuleManager.putAndApplySpeciesRule(server, rule);
        }
        WorldCodexFileSync.markDirty();
        com.abovethememe.network.AuthorBrushNetworkHelper.broadcastWorldFeatures(server);
        if (actor != null) {
            actor.displayClientMessage(Component.literal("✦ [法典撤回] 已还原至上一版宇宙法典状态！").withStyle(ChatFormatting.GOLD), true);
        }
        return true;
    }

    public static String[] renderAllChapters(ServerLevel level, @Nullable ServerPlayer actor,
                                             @Nullable LivingEntity inspectedEntity, @Nullable BlockPos inspectedBlock) {
        String[] out = new String[CHAPTER_COUNT];
        for (int i = 0; i < CHAPTER_COUNT; i++) {
            out[i] = renderChapter(level, actor, i, inspectedEntity, inspectedBlock);
        }
        return out;
    }

    public static String renderFullCodex(ServerLevel level, @Nullable ServerPlayer actor) {
        StringBuilder sb = new StringBuilder(8192);
        sb.append("# =========================================================\n");
        sb.append("# OOB-宇宙法典 (MEME-005 作者之笔 · 现实规则文本镜像)\n");
        sb.append("# 直接编辑任意有效规则行并 Ctrl+S 保存，游戏内将实时差分编译生效。\n");
        sb.append("# 提示：# 开头为注释；删除整行规则或实录事件即从现实抹除。\n");
        sb.append("# =========================================================\n\n");
        for (int i = 0; i < CHAPTER_COUNT; i++) {
            sb.append("=== ").append(CHAPTER_TITLES[i]).append(" ===\n");
            sb.append(renderChapter(level, actor, i, null, null)).append("\n\n");
        }
        return sb.toString();
    }

    public static String renderChapter(ServerLevel level, @Nullable ServerPlayer actor, int chapterIdx,
                                       @Nullable LivingEntity inspectedEntity, @Nullable BlockPos inspectedBlock) {
        MinecraftServer server = level.getServer();
        AuthorRealityWorldData real = AuthorRealityWorldData.get(server);
        AuthorManuscriptWorldData man = AuthorManuscriptWorldData.get(server);
        GameRules gr = level.getGameRules();
        StringBuilder sb = new StringBuilder();

        switch (chapterIdx) {
            case 0 -> {
                sb.append("# 直接修改“=”右侧的值即可改写宇宙物理与自然法则：\n");
                sb.append("重力系数 = ").append(String.format(Locale.ROOT, "%.2f", real.getGlobalGravityScale())).append('\n');
                sb.append("全局伤害倍率 = ").append(String.format(Locale.ROOT, "%.2f", real.getGlobalDamageScale())).append('\n');
                sb.append("昼夜锁定 = ").append(real.getLockTime().name()).append("   # 可选: NONE / DAY / NIGHT\n");
                sb.append("天气锁定 = ").append(real.getLockWeather().name()).append("   # 可选: NONE / CLEAR / RAIN / THUNDER\n");
                sb.append("世界时间 = ").append(level.getDayTime() % 24000L).append('\n');
                sb.append("当前天气 = ").append(level.isThundering() ? "THUNDER" : (level.isRaining() ? "RAIN" : "CLEAR")).append('\n');
                sb.append("非玩家破坏地形 = ").append(real.isModTerrainGriefDisabled() ? "禁止" : "允许").append('\n');
                sb.append("感染传播 = ").append(real.isModInfectionSpreadDisabled() ? "禁止" : "允许").append('\n');
                sb.append("大模组演化锁定 = ").append(real.isModEvolutionLocked() ? "开启" : "关闭").append('\n');
                sb.append("全界AI阵营 = ").append(real.getAiAggressionMode().name()).append("   # 可选: NORMAL / PEACEFUL / CHAOS\n");
                sb.append("摔落伤害 = ").append(gr.getBoolean(GameRules.RULE_FALL_DAMAGE) ? "开启" : "关闭").append('\n');
                sb.append("火焰伤害 = ").append(gr.getBoolean(GameRules.RULE_FIRE_DAMAGE) ? "开启" : "关闭").append('\n');
                sb.append("溺水伤害 = ").append(gr.getBoolean(GameRules.RULE_DROWNING_DAMAGE) ? "开启" : "关闭").append('\n');
                sb.append("冻伤伤害 = ").append(gr.getBoolean(GameRules.RULE_FREEZE_DAMAGE) ? "开启" : "关闭").append('\n');
                sb.append("火焰蔓延 = ").append(gr.getBoolean(GameRules.RULE_DOFIRETICK) ? "开启" : "关闭").append('\n');
                sb.append("死亡保留背包 = ").append(gr.getBoolean(GameRules.RULE_KEEPINVENTORY) ? "开启" : "关闭").append('\n');
                sb.append("自然刷怪 = ").append(gr.getBoolean(GameRules.RULE_DOMOBSPAWNING) ? "开启" : "关闭").append('\n');
                sb.append("随机刻速率 = ").append(gr.getInt(GameRules.RULE_RANDOMTICKING));
            }
            case 1 -> {
                BrushImprint.appendCodex(sb, actor, inspectedEntity);
                sb.append("# 全服生物族群法则 (删除整行即还原默认；点右侧模板可直接插入)：\n");
                if (man.getSpeciesRules().isEmpty()) {
                    sb.append("# 示例: [生物] 僵尸 | 生命上限=100 | 阵营=盟友 | 日晒自燃=关 | 掉落=钻石\n");
                } else {
                    for (SpeciesRule sr : man.getSpeciesRules().values()) {
                        sb.append(formatSpeciesRule(sr)).append('\n');
                    }
                }
                if (inspectedEntity != null) {
                    sb.append("\n# 当前锁定准心个体：\n");
                    var prof = AuthorEntityProfileManager.readProfile(inspectedEntity);
                    sb.append(String.format(Locale.ROOT,
                            "[个体] %s (%s) | 生命=%.1f/%.1f | 阵营=%s | 掉落=%s | 弹幕=%s | 结局=%s | 称号=%s\n",
                            inspectedEntity.getUUID(), inspectedEntity.getName().getString(),
                            inspectedEntity.getHealth(), inspectedEntity.getMaxHealth(),
                            prof.role(), prof.customDrops(), prof.projectileOverride(),
                            prof.deathOutcome(), prof.customTitle()));
                    var fields = AuthorNbtAndAnomalyManager.inspectEntity(inspectedEntity);
                    for (int i = 0; i < Math.min(20, fields.size()); i++) {
                        var fv = fields.get(i);
                        sb.append("[NBT] ").append(fv.path()).append(" = ").append(fv.value()).append('\n');
                    }
                }
            }
            case 2 -> {
                sb.append("# 实时合成配方 & 全局掉落 & 副手物品 & 方块设定：\n");
                for (CustomAuthorRecipe r : man.getCustomRecipes()) {
                    ItemStack out = StackData.load(r.resultStackTag());
                    String resId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(out.getItem()) != null
                            ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(out.getItem()).toString() : "minecraft:air";
                    List<String> displayIngs = new ArrayList<>(r.ingredients().size());
                    for (String ing : r.ingredients()) {
                        if (!r.shapeless() && isBlankRecipeSlotToken(ing)) {
                            displayIngs.add("_");
                        } else if (ing != null && !ing.isBlank()) {
                            displayIngs.add(ing.trim());
                        }
                    }
                    sb.append("[合成] ").append(String.join(" + ", displayIngs))
                            .append(" -> ").append(resId).append(" x").append(Math.max(1, out.getCount()))
                            .append(" | 名称=").append(r.name());
                    if (!r.shapeless()) {
                        sb.append(" | 有序=是");
                    }
                    sb.append('\n');
                }
                for (DropOverrideRule dr : man.getDropOverrides()) {
                    ItemStack drop = StackData.load(dr.dropStackTag());
                    String dropId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(drop.getItem()) != null
                            ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(drop.getItem()).toString() : "minecraft:air";
                    String kind = "BLOCK".equalsIgnoreCase(dr.targetType()) ? "方块" : "生物";
                    sb.append("[掉落:").append(kind).append("] ").append(dr.targetId())
                            .append(" -> ").append(dropId).append(" x").append(Math.max(1, drop.getCount()))
                            .append(" | 替换原掉落=").append(dr.replaceExisting() ? "是" : "否");
                    if (dr.chance() < 0.999f) {
                        sb.append(String.format(Locale.ROOT, " | 概率=%.2f", dr.chance()));
                    }
                    sb.append('\n');
                }
                if (inspectedEntity instanceof net.minecraft.world.entity.npc.AbstractVillager villager) {
                    var offers = villager.getOffers();
                    for (int i = 0; i < Math.min(8, offers.size()); i++) {
                        var offer = offers.get(i);
                        ItemStack a = offer.getBaseCostA();
                        ItemStack b = offer.getCostB();
                        ItemStack res = offer.getResult();
                        String aId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(a.getItem()) != null
                                ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(a.getItem()).toString() : "minecraft:emerald";
                        String rId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(res.getItem()) != null
                                ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(res.getItem()).toString() : "minecraft:diamond";
                        sb.append("[村民交易] ").append(aId).append(" x").append(Math.max(1, a.getCount()));
                        if (!b.isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(b.getItem()) != null) {
                            sb.append(" + ").append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(b.getItem())).append(" x").append(Math.max(1, b.getCount()));
                        }
                        sb.append(" -> ").append(rId).append(" x").append(Math.max(1, res.getCount())).append('\n');
                    }
                }
                ItemStack offStack = findNonBrushHandItem(actor);
                if (!offStack.isEmpty()) {
                    int f = AuthorAnnotationManager.getAnnotationFlags(offStack);
                    List<String> extra = new ArrayList<>();
                    for (String lbl : AuthorAnnotationManager.describeFlags(f)) {
                        if (!"万物可食".equals(lbl) && !"永不消耗".equals(lbl) && !"归位防毁".equals(lbl) && !"在案收容物".equals(lbl)) {
                            extra.add(lbl);
                        }
                    }
                    String customCode = StackData.hasTag(offStack) && StackData.getTag(offStack).contains(AuthorAnnotationManager.TAG_CUSTOM_ANOMALY)
                            ? StackData.getTag(offStack).getCompound(AuthorAnnotationManager.TAG_CUSTOM_ANOMALY).getString("code") : "";
                    String surfDesc = "", truthDesc = "";
                    if (!customCode.isEmpty()) {
                        for (var anom : man.getCustomAnomalies()) {
                            if (customCode.equalsIgnoreCase(anom.code())) {
                                surfDesc = anom.surfaceText();
                                truthDesc = anom.truthText();
                                break;
                            }
                        }
                    }
                    sb.append("[副手物品] ").append(offStack.getHoverName().getString())
                            .append(" | 可食用=").append((f & AuthorAnnotationManager.FLAG_EDIBLE) != 0 ? "是" : "否")
                            .append(" | 永不消耗=").append((f & AuthorAnnotationManager.FLAG_INFINITE) != 0 ? "是" : "否")
                            .append(" | 归位防毁=").append((f & AuthorAnnotationManager.FLAG_SOULBOUND) != 0 ? "是" : "否")
                            .append(" | 词条=").append(String.join(",", extra))
                            .append(" | 剧本=").append(AuthorAnnotationManager.getBoundScript(offStack))
                            .append(" | 收容物编号=").append(customCode);
                    if (!surfDesc.isEmpty()) sb.append(" | 表面=").append(surfDesc);
                    if (!truthDesc.isEmpty()) sb.append(" | 真相=").append(truthDesc);
                    sb.append('\n');
                }
                String dim = level.dimension().location().toString();
                if (inspectedBlock != null && man.getBlockAnnotation(dim, inspectedBlock) == null) {
                    String bn = level.getBlockState(inspectedBlock).getBlock().getName().getString();
                    sb.append(String.format(Locale.ROOT, "[方块] %d,%d,%d | 模式=正常 | 参数=%s\n",
                            inspectedBlock.getX(), inspectedBlock.getY(), inspectedBlock.getZ(), bn));
                }
                for (var ba : man.getBlockAnnotations().values()) {
                    if (dim.equals(ba.dim())) {
                        sb.append(String.format(Locale.ROOT, "[方块] %d,%d,%d | 模式=%s | 参数=%s\n",
                                ba.pos().getX(), ba.pos().getY(), ba.pos().getZ(),
                                modeToZh(ba.mode()), ba.scriptOrLabel()));
                    }
                }
            }
            case 3 -> {
                sb.append("# 禁刷怪模组、局部法域与全部原版 / Mod GameRules 总账：\n");
                for (var z : real.getZones()) {
                    sb.append(String.format(Locale.ROOT, "[法域] %s | 类型=%s | 标签=%s | 坐标=%d,%d,%d\n",
                            z.id(), z.ruleType(), z.label(), (int) Math.round(z.x()), (int) Math.round(z.y()), (int) Math.round(z.z())));
                }
                for (String ns : real.getBlockedSpawnNamespaces()) {
                    sb.append("[禁刷怪] ").append(ns).append('\n');
                }
                for (var grEntry : AuthorWorldLawManager.collectAllGameRules(server)) {
                    sb.append("[规则] ").append(grEntry.name()).append(" = ").append(grEntry.value()).append('\n');
                }
            }
            case 4 -> {
                sb.append("# 全服因果律 (删除行即移除，可复制右侧预设模板)：\n");
                sb.append("# 玩家负面状态可匹配单个 ID、模组名:*、@mods（所有外部模组）或 *（含原版）。仅影响新施加的负面状态。\n");
                sb.append("# 状态替换只接受已注册的非瞬时增益，持续最多 30 秒，强度最高 3 级。\n");
                BrushImprint.appendWardExamples(sb, actor);
                if (man.getCausalityRules().isEmpty()) {
                    sb.append("# 示例: [因果] 苦力怕爆改烟花 | 当 EXPLOSION(minecraft:creeper) -> CANCEL_FIREWORK_LOOT(minecraft:diamond) | 启用=是\n");
                } else {
                    for (CausalityRule cr : man.getCausalityRules()) {
                        sb.append(String.format(Locale.ROOT, "[因果] %s | 当 %s(%s) -> %s(%s) | 启用=%s\n",
                                cr.name(), cr.triggerType(), cr.targetFilter(),
                                cr.actionType(), cr.actionParam(), cr.enabled() ? "是" : "否"));
                    }
                }
            }
            case 5 -> {
                sb.append("# 实录修订指南：把死亡行改为 survived / 存活，或直接删掉整行，落笔即回溯现实！\n");
                var views = RealityLogLedger.getClientViews(actor);
                for (var v : views) {
                    sb.append(v.formattedLine()).append('\n');
                }
                var deaths = AuthorRollbackManager.getRecentDeathsSnapshot();
                for (var d : deaths) {
                    if (!d.redacted) {
                        sb.append(String.format(Locale.ROOT, "[实录事件 #%d] %s 死亡 (%s)\n",
                                d.eventId, d.displayName, d.cause));
                    }
                }
            }
        }
        return sb.toString().trim();
    }

    public static ApplyResult applyFullCodexDiff(MinecraftServer server, @Nullable ServerPlayer actor,
                                                 String previousFullText, String newFullText) {
        Map<Integer, String> prevSections = splitFullCodexSections(previousFullText);
        Map<Integer, String> nextSections = splitFullCodexSections(newFullText);
        int totalApplied = 0;
        int totalErrors = 0;
        List<String> msgs = new ArrayList<>();
        ServerLevel sl = actor != null ? actor.serverLevel() : server.overworld();

        pushUndoSnapshot(server);
        boolean anyChange = false;
        for (int ch = 0; ch < CHAPTER_COUNT; ch++) {
            String prevCh = prevSections.getOrDefault(ch, "");
            String nextCh = nextSections.getOrDefault(ch, "");
            if (prevCh.equals(nextCh) || nextCh.isEmpty()) {
                continue;
            }
            ApplyResult sub = applyChapterInternal(sl, actor, ch, prevCh, nextCh, null, false);
            totalApplied += sub.applied();
            totalErrors += sub.errors();
            msgs.addAll(sub.messages());
            if (sub.applied() > 0) anyChange = true;
        }
        if (!anyChange && !UNDO_STACK.isEmpty()) {
            UNDO_STACK.removeLast();
        }
        if (anyChange) {
            WorldCodexFileSync.markDirty();
            com.abovethememe.network.AuthorBrushNetworkHelper.broadcastWorldFeatures(server);
        }
        return new ApplyResult(totalApplied, totalErrors, msgs);
    }

    public static ApplyResult applyChapterText(ServerLevel sl, @Nullable ServerPlayer actor, int chapterIdx,
                                               @Nullable String prevChapterText, String newChapterText,
                                               @Nullable LivingEntity inspectedEntity) {
        MinecraftServer server = sl.getServer();
        pushUndoSnapshot(server);
        ApplyResult res = applyChapterInternal(sl, actor, chapterIdx, prevChapterText, newChapterText, inspectedEntity, true);
        if (res.applied() <= 0 && !UNDO_STACK.isEmpty()) {
            UNDO_STACK.removeLast();
        } else if (res.applied() > 0) {
            WorldCodexFileSync.markDirty();
        }
        return res;
    }

    private static ApplyResult applyChapterInternal(ServerLevel sl, @Nullable ServerPlayer actor, int chapterIdx,
                                                    @Nullable String prevChapterText, String newChapterText,
                                                    @Nullable LivingEntity inspectedEntity, boolean syncAfter) {
        MinecraftServer server = sl.getServer();
        AuthorRealityWorldData real = AuthorRealityWorldData.get(server);
        AuthorManuscriptWorldData man = AuthorManuscriptWorldData.get(server);
        int applied = 0;
        int errors = 0;
        List<String> msgs = new ArrayList<>();
        List<String> lines = nonCommentLines(newChapterText);

        switch (chapterIdx) {
            case 0 -> {
                for (String line : lines) {
                    String[] kv = splitKv(line);
                    if (kv == null) {
                        errors++;
                        msgs.add("无法解析行: " + line);
                        continue;
                    }
                    String k = kv[0];
                    String v = stripTrailingComment(kv[1]);
                    boolean ok = applyPhysicsKeyVal(sl, server, real, k, v);
                    if (ok) applied++;
                    else {
                        errors++;
                        msgs.add("未知或无效参数: " + k + " = " + v);
                    }
                }
            }
            case 1 -> {
                Map<String, SpeciesRule> parsedRules = new LinkedHashMap<>();
                for (String line : lines) {
                    if (line.startsWith("[生物]")) {
                        SpeciesRule sr = parseSpeciesRuleLine(line);
                        if (sr != null) {
                            parsedRules.put(sr.entityTypeId(), sr);
                        } else {
                            errors++;
                            msgs.add("生物规则格式有误: " + line);
                        }
                    } else if (line.startsWith("[个体]") && inspectedEntity != null) {
                        if (applyIndividualProfileLine(inspectedEntity, line, actor)) {
                            applied++;
                        }
                    } else if (line.startsWith("[NBT]") && inspectedEntity != null) {
                        String[] kv = splitKv(line.substring("[NBT]".length()).trim());
                        if (kv != null && AuthorNbtAndAnomalyManager.editEntityNbtField(sl, inspectedEntity, kv[0], kv[1], actor)) {
                            applied++;
                        }
                    } else if (!line.isEmpty()) {
                        errors++;
                        msgs.add("未识别生物章节行: " + line);
                    }
                }
                // Reconcile SpeciesRule additions/updates/removals
                List<String> toRemove = new ArrayList<>();
                for (String oldId : man.getSpeciesRules().keySet()) {
                    if (!parsedRules.containsKey(oldId)) {
                        toRemove.add(oldId);
                    }
                }
                for (String rId : toRemove) {
                    man.removeSpeciesRule(rId);
                    applied++;
                }
                for (SpeciesRule sr : parsedRules.values()) {
                    SpeciesRule existing = man.getSpeciesRule(sr.entityTypeId());
                    if (!sr.equals(existing)) {
                        AuthorSpeciesRuleManager.putAndApplySpeciesRule(server, sr);
                        applied++;
                    }
                }
            }
            case 2 -> {
                List<CustomAuthorRecipe> existingRecipes = man.getCustomRecipes();
                boolean[] claimedRecipes = new boolean[existingRecipes.size()];
                List<CustomAuthorRecipe> newRecipes = new ArrayList<>();
                List<DropOverrideRule> existingDrops = man.getDropOverrides();
                boolean[] claimedDrops = new boolean[existingDrops.size()];
                List<DropOverrideRule> newDrops = new ArrayList<>();
                Set<Long> keptBlockPositions = new LinkedHashSet<>();
                List<net.minecraft.world.item.trading.MerchantOffer> parsedOffers = new ArrayList<>();
                boolean sawTradeLine = false;
                String dimStr = sl.dimension().location().toString();
                for (String line : lines) {
                    if (line.startsWith("[合成]")) {
                        CustomAuthorRecipe rec = parseRecipeLine(line);
                        if (rec != null) {
                            newRecipes.add(preserveUnchangedRecipeMeta(rec, existingRecipes, claimedRecipes));
                        } else {
                            errors++;
                            msgs.add("合成行格式有误: " + line);
                        }
                    } else if (line.startsWith("[掉落:")) {
                        DropOverrideRule dr = parseDropLine(line);
                        if (dr != null) {
                            newDrops.add(preserveUnchangedDropMeta(dr, existingDrops, claimedDrops));
                        } else {
                            errors++;
                            msgs.add("掉落行格式有误: " + line);
                        }
                    } else if (line.startsWith("[村民交易]")) {
                        sawTradeLine = true;
                        net.minecraft.world.item.trading.MerchantOffer offer = parseVillagerTradeLine(line);
                        if (offer != null) {
                            parsedOffers.add(offer);
                        } else {
                            errors++;
                            msgs.add("村民交易格式错误: " + line);
                        }
                    } else if (line.startsWith("[副手物品]")) {
                        if (applyOffhandItemLine(server, actor, line)) applied++;
                        else {
                            errors++;
                            msgs.add("副手无可用物品或格式错误: " + line);
                        }
                    } else if (line.startsWith("[方块]")) {
                        BlockLineResult blkRes = applyBlockLineTracked(sl, actor, line);
                        if (blkRes.valid()) {
                            if (blkRes.keptPosLong() != null) {
                                keptBlockPositions.add(blkRes.keptPosLong());
                            }
                            if (blkRes.changed()) {
                                applied++;
                            }
                        } else {
                            errors++;
                            msgs.add("方块批注格式错误: " + line);
                        }
                    } else {
                        errors++;
                        msgs.add("未识别章节三指令: " + line);
                    }
                }
                List<BlockPos> removedBlockPos = new ArrayList<>();
                for (var ba : man.getBlockAnnotations().values()) {
                    if (dimStr.equals(ba.dim()) && !keptBlockPositions.contains(ba.pos().asLong())) {
                        removedBlockPos.add(ba.pos());
                    }
                }
                for (BlockPos rp : removedBlockPos) {
                    man.removeBlockAnnotation(dimStr, rp);
                    applied++;
                }
                if (!removedBlockPos.isEmpty()) {
                    com.abovethememe.network.AuthorBrushNetworkHelper.broadcastWorldFeatures(server);
                }
                if (inspectedEntity instanceof net.minecraft.world.entity.npc.AbstractVillager villager
                        && (sawTradeLine || (prevChapterText != null && prevChapterText.contains("[村民交易]")))) {
                    var offers = villager.getOffers();
                    offers.clear();
                    offers.addAll(parsedOffers);
                    applied++;
                }
                if (man.getCustomRecipes().size() != newRecipes.size() || !recipesMatch(man.getCustomRecipes(), newRecipes)) {
                    man.getCustomRecipes().clear();
                    for (var r : newRecipes) man.addCustomRecipe(r);
                    applied++;
                }
                if (man.getDropOverrides().size() != newDrops.size() || !dropsMatch(man.getDropOverrides(), newDrops)) {
                    man.getDropOverrides().clear();
                    for (var d : newDrops) man.addDropOverride(d);
                    applied++;
                }
            }
            case 3 -> {
                Set<String> newBlocked = new LinkedHashSet<>();
                Set<String> keptZones = new LinkedHashSet<>();
                boolean hasPrevZones = !real.getZones().isEmpty();
                for (String line : lines) {
                    if (line.startsWith("[法域]")) {
                        String zid = line.substring("[法域]".length()).split("\\|")[0].trim();
                        if (!zid.isEmpty()) keptZones.add(zid);
                    } else if (line.startsWith("[禁刷怪]")) {
                        String ns = line.substring("[禁刷怪]".length()).trim().toLowerCase(Locale.ROOT);
                        if (!ns.isEmpty()) newBlocked.add(ns);
                    } else if (line.startsWith("[规则]")) {
                        String[] kv = splitKv(line.substring("[规则]".length()).trim());
                        if (kv != null && setGameRuleIfChanged(server, kv[0], stripTrailingComment(kv[1]))) {
                            applied++;
                        }
                    } else {
                        errors++;
                        msgs.add("未识别章节四规则: " + line);
                    }
                }
                if (hasPrevZones) {
                    List<String> toRemoveZ = new ArrayList<>();
                    for (var z : real.getZones()) {
                        if (!keptZones.contains(z.id())) {
                            toRemoveZ.add(z.id());
                        }
                    }
                    for (String zid : toRemoveZ) {
                        real.removeZone(zid);
                        applied++;
                    }
                }
                if (!newBlocked.equals(real.getBlockedSpawnNamespaces())) {
                    List<String> old = new ArrayList<>(real.getBlockedSpawnNamespaces());
                    for (String ns : old) real.setSpawnNamespaceBlocked(ns, false);
                    for (String ns : newBlocked) real.setSpawnNamespaceBlocked(ns, true);
                    applied++;
                }
            }
            case 4 -> {
                List<CausalityRule> parsed = new ArrayList<>();
                for (String line : lines) {
                    if (line.startsWith("[因果]")) {
                        CausalityRule cr = parseCausalityLine(line);
                        if (cr != null) parsed.add(cr);
                        else {
                            errors++;
                            msgs.add("因果律语法有误: " + line);
                        }
                    } else {
                        errors++;
                        msgs.add("未识别因果行: " + line);
                    }
                }
                // Reject a malformed chapter as a unit instead of dropping existing laws on a typo.
                if (errors == 0 && !causalityMatch(man.getCausalityRules(), parsed)) {
                    man.getCausalityRules().clear();
                    for (var c : parsed) man.addCausalityRule(c);
                    man.setDirty();
                    applied++;
                }
            }
            case 5 -> {
                String baseline = prevChapterText != null ? prevChapterText : renderChapter(sl, actor, 5, null, null);
                List<String> prevLines = nonCommentLines(baseline);
                Set<String> nextSet = new LinkedHashSet<>(lines);

                // Deleted [实录事件 #id] or [#id] lines -> redact!
                for (String pl : prevLines) {
                    if (!nextSet.contains(pl)) {
                        Matcher em = EVENT_ID_PATTERN.matcher(pl);
                        if (em.find()) {
                            int eid = parsePositiveIntOrMinusOne(em.group(1));
                            if (eid > 0 && actor != null && AuthorRollbackManager.redactChatEvent(actor, eid)) {
                                applied++;
                            }
                            continue;
                        }
                        Matcher lm = LOG_ID_PATTERN.matcher(pl);
                        if (lm.find()) {
                            int logId = parsePositiveIntOrMinusOne(lm.group(1));
                            if (logId > 0) {
                                String sameIdModified = findLineByLogId(lines, logId);
                                if (sameIdModified == null) {
                                    if (RealityLogRewriter.applyRedact(server, actor, logId)) applied++;
                                } else {
                                    if (RealityLogRewriter.applyEdit(server, actor, logId, sameIdModified)) applied++;
                                }
                            }
                        }
                    }
                }
                // Also support edited [#id] lines even if baseline didn't match formatting
                for (String nl : lines) {
                    Matcher lm = LOG_ID_PATTERN.matcher(nl);
                    if (lm.find()) {
                        int logId = parsePositiveIntOrMinusOne(lm.group(1));
                        if (logId > 0) {
                            var entry = RealityLogLedger.findById(logId);
                            if (entry != null && !entry.formattedLine().trim().equals(nl.trim())) {
                                if (RealityLogRewriter.applyEdit(server, actor, logId, nl)) applied++;
                            }
                        }
                    }
                }
            }
        }

        if (syncAfter && applied > 0 && server != null) {
            AuthorBrushNetworkHelper.broadcastWorldFeatures(server);
        }
        return new ApplyResult(applied, errors, msgs);
    }

    private static int parsePositiveIntOrMinusOne(String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    // ==================== Forward/Reverse Helpers ====================

    private static boolean applyPhysicsKeyVal(ServerLevel sl, MinecraftServer server, AuthorRealityWorldData real,
                                              String k, String v) {
        GameRules gr = sl.getGameRules();
        switch (k) {
            case "重力系数" -> {
                double d = parseDouble(v, -1.0);
                if (d >= 0.05 && d <= 4.0) { real.setGlobalGravityScale(d); return true; }
                return false;
            }
            case "全局伤害倍率" -> {
                double d = parseDouble(v, -1.0);
                if (d >= 0.0 && d <= 10.0) { real.setGlobalDamageScale(d); return true; }
                return false;
            }
            case "昼夜锁定" -> { real.setLockTime(AuthorRealityWorldData.TimeLock.parse(v)); return true; }
            case "天气锁定" -> { real.setLockWeather(AuthorRealityWorldData.WeatherLock.parse(v)); return true; }
            case "世界时间" -> {
                long t = (long) parseDouble(v, -1);
                if (t >= 0) {
                    long baseDay = (sl.getDayTime() / 24000L) * 24000L;
                    sl.setDayTime(baseDay + Math.floorMod(t, 24000L));
                    return true;
                }
                return false;
            }
            case "当前天气" -> {
                String up = v.toUpperCase(Locale.ROOT);
                if (up.contains("CLEAR") || v.contains("晴")) { sl.setWeatherParameters(6000, 0, false, false); return true; }
                if (up.contains("RAIN") || v.contains("雨")) { sl.setWeatherParameters(0, 6000, true, false); return true; }
                if (up.contains("THUNDER") || v.contains("雷")) { sl.setWeatherParameters(0, 6000, true, true); return true; }
                return false;
            }
            case "非玩家破坏地形" -> { real.setModTerrainGriefDisabled(!parseBool(v, true)); return true; }
            case "感染传播" -> { real.setModInfectionSpreadDisabled(!parseBool(v, true)); return true; }
            case "大模组演化锁定" -> { real.setModEvolutionLocked(parseBool(v, false)); return true; }
            case "全界AI阵营" -> { real.setAiAggressionMode(AuthorRealityWorldData.AiAggressionMode.parse(v)); return true; }
            case "摔落伤害" -> { gr.getRule(GameRules.RULE_FALL_DAMAGE).set(parseBool(v, true), server); return true; }
            case "火焰伤害" -> { gr.getRule(GameRules.RULE_FIRE_DAMAGE).set(parseBool(v, true), server); return true; }
            case "溺水伤害" -> { gr.getRule(GameRules.RULE_DROWNING_DAMAGE).set(parseBool(v, true), server); return true; }
            case "冻伤伤害" -> { gr.getRule(GameRules.RULE_FREEZE_DAMAGE).set(parseBool(v, true), server); return true; }
            case "火焰蔓延" -> { gr.getRule(GameRules.RULE_DOFIRETICK).set(parseBool(v, true), server); return true; }
            case "死亡保留背包" -> { gr.getRule(GameRules.RULE_KEEPINVENTORY).set(parseBool(v, false), server); return true; }
            case "自然刷怪" -> { gr.getRule(GameRules.RULE_DOMOBSPAWNING).set(parseBool(v, true), server); return true; }
            case "随机刻速率" -> {
                int r = (int) parseDouble(v, -1);
                if (r >= 0 && r <= 4096) { gr.getRule(GameRules.RULE_RANDOMTICKING).set(r, server); return true; }
                return false;
            }
            default -> { return false; }
        }
    }

    private static String formatSpeciesRule(SpeciesRule sr) {
        List<String> parts = new ArrayList<>();
        parts.add("[生物] " + sr.entityTypeId());
        if (sr.maxHpOverride() > 0) parts.add("生命上限=" + trimNum(sr.maxHpOverride()));
        if (sr.speedOverride() > 0) parts.add("移速=" + trimNum(sr.speedOverride()));
        if (sr.attackOverride() > 0) parts.add("攻击=" + trimNum(sr.attackOverride()));
        if (!"DEFAULT".equals(sr.role()) && !sr.role().isBlank()) {
            parts.add("阵营=" + ("ALLY".equals(sr.role()) ? "盟友" : ("BACKGROUND".equals(sr.role()) ? "背景板" : sr.role())));
        }
        if (!"DEFAULT".equals(sr.sunBurn()) && !sr.sunBurn().isBlank()) {
            parts.add("日晒自燃=" + ("OFF".equals(sr.sunBurn()) ? "关" : "开"));
        }
        if (!"DEFAULT".equals(sr.explosionMode()) && !sr.explosionMode().isBlank()) {
            parts.add("爆炸=" + ("DISABLE".equals(sr.explosionMode()) ? "禁爆" : ("FIREWORK_LOOT".equals(sr.explosionMode()) ? "烟花掉钻" : sr.explosionMode())));
        }
        if (!sr.projectileOverride().isBlank()) parts.add("弹幕=" + sr.projectileOverride());
        if (!sr.dropOverride().isBlank()) parts.add("掉落=" + sr.dropOverride());
        if (sr.blockHeal()) parts.add("禁回血=是");
        return String.join(" | ", parts);
    }

    @Nullable
    public static SpeciesRule parseSpeciesRuleLine(String line) {
        if (!line.startsWith("[生物]")) return null;
        String body = line.substring("[生物]".length()).trim();
        String[] segs = body.split("\\|");
        if (segs.length == 0 || segs[0].trim().isEmpty()) return null;

        String rawMob = segs[0].trim();
        EntityType<?> et = StoryDictionary.resolveEntityType(rawMob);
        if (et == null) return null;
        ResourceLocation rl = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(et);
        if (rl == null) return null;

        float maxHp = -1.0f;
        double speed = -1.0, atk = -1.0;
        String role = "DEFAULT", sunBurn = "DEFAULT", exp = "DEFAULT", proj = "", drop = "";
        boolean blockHeal = false;

        for (int i = 1; i < segs.length; i++) {
            String[] kv = splitKv(segs[i].trim());
            if (kv == null) continue;
            String k = kv[0], v = kv[1];
            switch (k) {
                case "生命上限", "生命" -> {
                    double raw = parseDouble(v, -1);
                    if (Double.isFinite(raw) && raw > 0.0) maxHp = (float) Math.min(Float.MAX_VALUE, raw);
                }
                case "移速", "速度" -> {
                    double raw = parseDouble(v, -1);
                    if (Double.isFinite(raw) && raw > 0.0) speed = raw;
                }
                case "攻击", "伤害" -> {
                    double raw = parseDouble(v, -1);
                    if (Double.isFinite(raw) && raw >= 0.0) atk = raw;
                }
                case "阵营" -> {
                    if (v.contains("盟友") || "ALLY".equalsIgnoreCase(v)) role = "ALLY";
                    else if (v.contains("背景") || v.contains("和平") || "BACKGROUND".equalsIgnoreCase(v)) role = "BACKGROUND";
                    else role = "DEFAULT";
                }
                case "日晒自燃", "自燃" -> sunBurn = parseBool(v, true) ? "DEFAULT" : "OFF";
                case "爆炸" -> {
                    String uv = v.trim().toUpperCase(java.util.Locale.ROOT);
                    if (v.contains("禁") || "DISABLE".equals(uv) || "CANCEL".equals(uv)) exp = "DISABLE";
                    else if (v.contains("烟花") || "FIREWORK_LOOT".equals(uv)) exp = "FIREWORK_LOOT";
                    else exp = "DEFAULT";
                }
                case "弹幕" -> proj = v.trim();
                case "掉落" -> drop = v.trim();
                case "禁回血" -> blockHeal = parseBool(v, false);
            }
        }
        return new SpeciesRule(rl.toString(), maxHp, speed, atk, role, sunBurn, exp, proj, drop, blockHeal);
    }

    private static boolean applyIndividualProfileLine(LivingEntity entity, String line, @Nullable ServerPlayer actor) {
        String[] segs = line.substring("[个体]".length()).split("\\|");
        String role = "DEFAULT", drops = "", proj = "", outcome = "", title = "";
        for (int i = 1; i < segs.length; i++) {
            String[] kv = splitKv(segs[i].trim());
            if (kv == null) continue;
            switch (kv[0]) {
                case "生命" -> {
                    String[] hpParts = kv[1].split("/");
                    if (hpParts.length == 0) break;
                    double rawHp = parseDouble(hpParts[0], -1);
                    float newHp = Double.isFinite(rawHp) ? (float) Math.min(Float.MAX_VALUE, rawHp) : -1.0f;
                    if (hpParts.length >= 2 && entity.getAttribute(Attributes.MAX_HEALTH) != null) {
                        double max = parseDouble(hpParts[1], -1);
                        if (Double.isFinite(max) && max > 0.0) {
                            WrittenAttributes.write(entity, entity.getAttribute(Attributes.MAX_HEALTH), Math.min(Float.MAX_VALUE, max));
                        }
                    }
                    if (Float.isFinite(newHp) && newHp > 0.0f) {
                        if (hpParts.length == 1) SceneBody.makeRoom(entity, newHp);
                        entity.setHealth(Math.min(entity.getMaxHealth(), newHp));
                    }
                }
                case "阵营" -> role = (kv[1].contains("盟友") || "ALLY".equalsIgnoreCase(kv[1])) ? "ALLY"
                        : (kv[1].contains("背景") || "BACKGROUND".equalsIgnoreCase(kv[1]) ? "BACKGROUND" : "DEFAULT");
                case "掉落" -> drops = kv[1];
                case "弹幕" -> proj = kv[1];
                case "结局" -> outcome = kv[1];
                case "称号" -> title = kv[1];
            }
        }
        AuthorEntityProfileManager.applyProfile(entity, role, drops, proj, outcome, title, actor != null ? actor.getUUID() : null);
        return true;
    }

    public static boolean isBlankRecipeSlotToken(@Nullable String tok) {
        if (tok == null) return true;
        String t = tok.trim();
        return t.isEmpty()
                || "_".equals(t)
                || "空".equals(t)
                || "none".equalsIgnoreCase(t)
                || "air".equalsIgnoreCase(t)
                || "minecraft:air".equalsIgnoreCase(t);
    }

    @Nullable
    public static CustomAuthorRecipe parseRecipeLine(String line) {
        if (!line.startsWith("[合成]")) return null;
        String body = line.substring("[合成]".length()).trim();
        String[] mainAndMeta = body.split("\\|");
        if (mainAndMeta.length == 0) return null;
        String core = mainAndMeta[0].trim();
        int arrow = core.indexOf("->");
        if (arrow < 0) return null;
        String left = core.substring(0, arrow).trim();
        String right = core.substring(arrow + 2).trim();
        ItemStack res = AuthorEconomyManager.resolveStackFromText(right);
        if (res.isEmpty()) return null;

        String name = res.getHoverName().getString();
        boolean shapeless = true;
        for (int i = 1; i < mainAndMeta.length; i++) {
            String[] kv = splitKv(mainAndMeta[i].trim());
            if (kv == null) continue;
            if ("名称".equals(kv[0]) && !kv[1].isEmpty()) {
                name = kv[1];
            } else if ("有序".equals(kv[0]) || "shaped".equalsIgnoreCase(kv[0])) {
                shapeless = !parseBool(kv[1], false);
            } else if ("无序".equals(kv[0]) || "shapeless".equalsIgnoreCase(kv[0])) {
                shapeless = parseBool(kv[1], true);
            }
        }

        List<String> ings = new ArrayList<>();
        boolean hasRealIngredient = false;
        for (String tok : left.split("[+,，]+")) {
            String t = tok.trim();
            if (isBlankRecipeSlotToken(t)) {
                if (!shapeless) {
                    ings.add("");
                }
            } else {
                ings.add(t);
                hasRealIngredient = true;
            }
        }
        if (ings.isEmpty() || !hasRealIngredient) return null;

        CompoundTag outTag = new CompoundTag();
        StackData.save(res, outTag);
        return new CustomAuthorRecipe("rec_" + Math.abs((left + "->" + right).hashCode()), name, shapeless, ings, outTag);
    }

    @Nullable
    public static DropOverrideRule parseDropLine(String line) {
        if (!line.startsWith("[掉落:")) return null;
        int endBracket = line.indexOf(']');
        if (endBracket < 0) return null;
        String kindRaw = line.substring("[掉落:".length(), endBracket).trim();
        String targetType = (kindRaw.contains("块") || "BLOCK".equalsIgnoreCase(kindRaw)) ? "BLOCK" : "ENTITY";

        String body = line.substring(endBracket + 1).trim();
        String[] mainAndMeta = body.split("\\|");
        if (mainAndMeta.length == 0) return null;
        int arrow = mainAndMeta[0].indexOf("->");
        if (arrow < 0) return null;
        String target = mainAndMeta[0].substring(0, arrow).trim();
        String dropTxt = mainAndMeta[0].substring(arrow + 2).trim();
        ItemStack drop = AuthorEconomyManager.resolveStackFromText(dropTxt);
        if (target.isEmpty() || drop.isEmpty()) return null;

        boolean replace = true;
        float chance = 1.0f;
        for (int i = 1; i < mainAndMeta.length; i++) {
            String[] kv = splitKv(mainAndMeta[i].trim());
            if (kv == null) continue;
            if (kv[0].contains("替换")) {
                replace = parseBool(kv[1], true);
            } else if (kv[0].contains("概率") || "chance".equalsIgnoreCase(kv[0])) {
                String val = kv[1].trim();
                boolean pct = val.endsWith("%");
                double parsedChance = parseDouble(pct ? val.substring(0, val.length() - 1) : val, 1.0);
                if (Double.isFinite(parsedChance)) {
                    if (pct || parsedChance > 1.0) parsedChance /= 100.0;
                    chance = (float) Math.max(0.01, Math.min(1.0, parsedChance));
                }
            }
        }
        CompoundTag dropTag = new CompoundTag();
        StackData.save(drop, dropTag);
        return new DropOverrideRule("drop_" + Math.abs((targetType + target + dropTxt).hashCode()),
                targetType, target, dropTag, chance, replace);
    }

    @Nullable
    public static net.minecraft.world.item.trading.MerchantOffer parseVillagerTradeLine(String line) {
        if (!line.startsWith("[村民交易]")) return null;
        String body = line.substring("[村民交易]".length()).trim();
        int arrow = body.indexOf("->");
        if (arrow < 0) return null;
        String left = body.substring(0, arrow).trim();
        String right = body.substring(arrow + 2).trim();
        String[] costs = left.split("\\+", 2);
        ItemStack costA = AuthorEconomyManager.resolveStackFromText(costs[0].trim());
        ItemStack costB = costs.length > 1 ? AuthorEconomyManager.resolveStackFromText(costs[1].trim()) : ItemStack.EMPTY;
        ItemStack result = AuthorEconomyManager.resolveStackFromText(right);
        if (costA.isEmpty() || result.isEmpty()) {
            return null;
        }
        return com.abovethememe.port.Port.offer(costA, costB, result, 64, 5, 0.05f);
    }

    private static boolean applyOffhandItemLine(MinecraftServer server, @Nullable ServerPlayer actor, String line) {
        ServerPlayer sp = actor;
        if (sp == null && !server.getPlayerList().getPlayers().isEmpty()) {
            sp = server.getPlayerList().getPlayers().get(0);
        }
        if (sp == null) return false;
        ItemStack target = findNonBrushHandItem(sp);
        if (target.isEmpty()) return false;

        String[] segs = line.substring("[副手物品]".length()).split("\\|");
        boolean edible = false, infinite = false, soulbound = false;
        String extraNotes = "", script = "", anomCode = "", surfaceDesc = "", truthDesc = "";
        for (int i = 1; i < segs.length; i++) {
            String[] kv = splitKv(segs[i].trim());
            if (kv == null) continue;
            switch (kv[0]) {
                case "可食用" -> edible = parseBool(kv[1], false);
                case "永不消耗" -> infinite = parseBool(kv[1], false);
                case "归位防毁" -> soulbound = parseBool(kv[1], false);
                case "词条" -> extraNotes = kv[1];
                case "剧本" -> script = kv[1];
                case "收容物编号" -> anomCode = kv[1];
                case "表面", "表面描述" -> surfaceDesc = kv[1];
                case "真相", "真相描述" -> truthDesc = kv[1];
            }
        }
        List<String> noteParts = new ArrayList<>();
        if (!extraNotes.isBlank()) noteParts.add(extraNotes);
        if (edible) noteParts.add("可食用");
        if (infinite) noteParts.add("永不消耗");
        if (soulbound) noteParts.add("归位防毁");
        String combined = String.join(" ", noteParts);

        if (!anomCode.isBlank()) {
            AuthorNbtAndAnomalyManager.forgeCustomAnomaly(sp, anomCode, target.getHoverName().getString(),
                    "元理级", combined, script, surfaceDesc, truthDesc);
        } else {
            AuthorAnnotationManager.applyExtendedAnnotation(target, combined, script, sp.getUUID());
        }
        return true;
    }

    private record BlockLineResult(boolean valid, @Nullable Long keptPosLong, boolean changed) {}

    private static BlockLineResult applyBlockLineTracked(ServerLevel sl, @Nullable ServerPlayer actor, String line) {
        String[] segs = line.substring("[方块]".length()).split("\\|");
        if (segs.length == 0) return new BlockLineResult(false, null, false);
        String[] coords = segs[0].trim().split(",");
        if (coords.length != 3) return new BlockLineResult(false, null, false);
        BlockPos pos;
        try {
            pos = new BlockPos(Integer.parseInt(coords[0].trim()), Integer.parseInt(coords[1].trim()), Integer.parseInt(coords[2].trim()));
        } catch (NumberFormatException e) {
            return new BlockLineResult(false, null, false);
        }
        if (!sl.isInWorldBounds(pos)) {
            return new BlockLineResult(false, null, false);
        }
        String mode = "正常", param = "";
        for (int i = 1; i < segs.length; i++) {
            String[] kv = splitKv(segs[i].trim());
            if (kv == null) continue;
            if ("模式".equals(kv[0])) mode = kv[1];
            else if ("参数".equals(kv[0])) param = kv[1];
        }
        String dim = sl.dimension().location().toString();
        AuthorManuscriptWorldData man = AuthorManuscriptWorldData.get(sl.getServer());
        var existing = man.getBlockAnnotation(dim, pos);
        if (mode.contains("正常") || "NORMAL".equalsIgnoreCase(mode) || "CLEAR".equalsIgnoreCase(mode) || mode.contains("清除")) {
            if (existing != null) {
                man.removeBlockAnnotation(dim, pos);
                com.abovethememe.network.AuthorBrushNetworkHelper.broadcastWorldFeatures(sl.getServer());
                return new BlockLineResult(true, null, true);
            }
            return new BlockLineResult(true, null, false);
        }
        String normMode = AuthorBlockAnnotationManager.MODE_INDESTRUCTIBLE;
        if (mode.contains("剧本") || AuthorBlockAnnotationManager.MODE_SCRIPT_TRIGGER.equalsIgnoreCase(mode)) {
            normMode = AuthorBlockAnnotationManager.MODE_SCRIPT_TRIGGER;
        } else if (mode.contains("无限") || mode.contains("补货") || AuthorBlockAnnotationManager.MODE_INFINITE_CONTAINER.equalsIgnoreCase(mode)) {
            normMode = AuthorBlockAnnotationManager.MODE_INFINITE_CONTAINER;
        }
        boolean unchanged = existing != null
                && normMode.equals(existing.mode())
                && Objects.equals(param, existing.scriptOrLabel());
        if (!sl.isLoaded(pos)) {
            return new BlockLineResult(true, pos.asLong(), false);
        }
        if (unchanged) {
            return new BlockLineResult(true, pos.asLong(), false);
        }
        AuthorBlockAnnotationManager.annotateBlock(sl, pos, normMode, param, actor);
        com.abovethememe.network.AuthorBrushNetworkHelper.broadcastWorldFeatures(sl.getServer());
        return new BlockLineResult(true, pos.asLong(), true);
    }

    @Nullable
    public static CausalityRule parseCausalityLine(String line) {
        if (!line.startsWith("[因果]")) return null;
        String[] segs = line.substring("[因果]".length()).split("\\|");
        if (segs.length < 2) return null;
        String name = segs[0].trim();
        String body = segs[1].trim();
        if (body.startsWith("当")) body = body.substring(1).trim();
        int arrow = body.indexOf("->");
        if (arrow < 0) return null;

        String left = body.substring(0, arrow).trim();
        String right = body.substring(arrow + 2).trim();
        String[] trigPair = parseFuncCall(left);
        String[] actPair = parseFuncCall(right);
        if (trigPair == null || actPair == null) return null;

        boolean enabled = true;
        if (segs.length >= 3) {
            String[] kv = splitKv(segs[2].trim());
            if (kv != null) enabled = parseBool(kv[1], true);
        }
        String trig = mapTriggerAlias(trigPair[0]);
        String act = mapActionAlias(actPair[0]);
        if (AuthorCausalityEngine.TRIG_PLAYER_HARMFUL_EFFECT.equals(trig)) {
            if (!BrushRuleScript.validFilter(trigPair[1])) return null;
            if (AuthorCausalityEngine.ACT_REPLACE_EFFECT.equals(act)) {
                if (!BrushRuleScript.validEffectId(actPair[1])) return null;
            } else if (!AuthorCausalityEngine.ACT_CANCEL_DENY.equals(act) || !actPair[1].isEmpty()) {
                return null;
            }
        }
        return new CausalityRule("cause_" + Math.abs((name + trig + act).hashCode()),
                name.isEmpty() ? (trig + "->" + act) : name,
                trig, trigPair[1].isEmpty() ? "*" : trigPair[1], act, actPair[1], enabled);
    }

    // ==================== Client-Safe Live Validator & Snippets ====================

    public static ValidationResult validateChapterText(int chapterIdx, String text) {
        int valid = 0;
        int unknown = 0;
        List<String> hints = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return new ValidationResult(0, 0, List.of("空文本"));
        }
        List<String> lines = Arrays.asList(text.replace("\r\n", "\n").split("\n"));
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).trim();
            if (line.isEmpty() || line.startsWith("#") || CHAPTER_HDR_PATTERN.matcher(line).matches()) {
                continue;
            }
            boolean ok = switch (chapterIdx) {
                case 0 -> splitKv(line) != null;
                case 1 -> line.startsWith("[生物]") || line.startsWith("[个体]") || line.startsWith("[NBT]");
                case 2 -> line.startsWith("[合成]") || line.startsWith("[掉落:")
                        || line.startsWith("[村民交易]") || line.startsWith("[副手物品]") || line.startsWith("[方块]");
                case 3 -> line.startsWith("[法域]") || line.startsWith("[禁刷怪]") || line.startsWith("[规则]");
                case 4 -> parseCausalityLine(line) != null;
                case 5 -> LOG_ID_PATTERN.matcher(line).find() || EVENT_ID_PATTERN.matcher(line).find();
                default -> false;
            };
            if (ok) valid++;
            else {
                unknown++;
                if (hints.size() < 3) hints.add("第" + (i + 1) + "行语法未识别");
            }
        }
        return new ValidationResult(valid, unknown, hints);
    }

    public static List<CodexSnippet> getSnippetsForChapter(int chapterIdx) {
        return switch (chapterIdx) {
            case 0 -> List.of(
                    new CodexSnippet("低重力失重世界", "重力系数 = 0.25", "修改全服重力为 0.25 倍"),
                    new CodexSnippet("防怪物毁块/爆炸", "非玩家破坏地形 = 禁止", "禁止苦力怕/凋灵等破坏方块"),
                    new CodexSnippet("全界怪物混战", "全界AI阵营 = CHAOS", "所有异界与敌对生物互相残杀"),
                    new CodexSnippet("禁寄生/感染扩散", "感染传播 = 禁止", "封锁跨模组感染效果与扩散"),
                    new CodexSnippet("永昼晴空", "昼夜锁定 = DAY\n天气锁定 = CLEAR", "永远停在白天并锁定晴天")
            );
            case 1 -> List.of(
                    new CodexSnippet("僵尸变百血盟友不自燃", "[生物] 僵尸 | 生命上限=100 | 阵营=盟友 | 日晒自燃=关 | 掉落=钻石", "全世界所有僵尸立即改写为盟友且掉钻石"),
                    new CodexSnippet("苦力怕爆改烟花送钻", "[生物] 苦力怕 | 爆炸=烟花掉钻", "苦力怕不再炸坏地形"),
                    new CodexSnippet("骷髅射鸡蛋改掉落", "[生物] 骷髅 | 弹幕=鸡蛋 | 掉落=绿宝石 x2", "骷髅发出的箭全部变为鸡蛋"),
                    new CodexSnippet("封禁高难怪回血", "[生物] 监守者 | 禁回血=是 | 攻击=2.0", "削弱或禁用指定模组/原版怪回血")
            );
            case 2 -> List.of(
                    new CodexSnippet("自定义合成：土变钻", "[合成] minecraft:dirt + minecraft:dirt -> minecraft:diamond x2 | 名称=点土成钻 | 有序=否", "工作台 2 个泥土立刻合出 2 颗钻石"),
                    new CodexSnippet("石头改掉金粒", "[掉落:方块] 石头 -> 金粒 x2 | 替换原掉落=否 | 概率=0.50", "挖石头 50% 概率额外掉落金粒"),
                    new CodexSnippet("改写锁定的村民交易", "[村民交易] minecraft:dirt x1 -> minecraft:diamond x64", "直接重写当前查看村民的交易条目"),
                    new CodexSnippet("副手万物可吃+不消耗", "[副手物品] 改写 | 可食用=是 | 永不消耗=是 | 归位防毁=是 | 词条=引雷 吸血", "直接赋予副手物品吃下/无限/防毁与战斗词条"),
                    new CodexSnippet("签发新在案收容物", "[副手物品] 自创 | 可食用=是 | 归位防毁=是 | 词条=不朽 | 剧本=三道天雷劈下 | 收容物编号=OOB-999 | 表面=平平无奇的奇物 | 真相=其实只是作者批注", "将副手物品签发为新收容物并登录档案书")
            );
            case 3 -> List.of(
                    new CodexSnippet("禁止 Spore 孢子刷怪", "[禁刷怪] spore", "全局禁刷特定 Mod 生物"),
                    new CodexSnippet("禁止幽匿军团刷怪", "[禁刷怪] sculkhorde", "禁止 sculkhorde 刷新"),
                    new CodexSnippet("死亡不掉落", "[规则] keepInventory = true", "启用死亡保留物品")
            );
            case 4 -> List.of(
                    new CodexSnippet("驳回模组负面状态", "[因果] 百毒不侵 | 当 玩家负面状态(@mods) -> 强行驳回() | 启用=是", "自动识别所有外部模组注册的负面状态，只对玩家生效"),
                    new CodexSnippet("将中毒转为再生", "[因果] 化毒为生 | 当 玩家负面状态(minecraft:poison) -> 替换状态(minecraft:regeneration) | 启用=是", "可将中毒 ID 改为模组名:* 或任意已注册的负面状态 ID"),
                    new CodexSnippet("怪打我反而回血", "[因果] 受伤转治疗 | 当 怪打我(hostile) -> 改为治疗() | 启用=是", "任何敌怪打玩家改为治疗"),
                    new CodexSnippet("敌怪全额反伤", "[因果] 绝对反伤 | 当 怪打我(hostile) -> 全额反伤() | 启用=是", "受击反弹 150% 伤害给攻击者"),
                    new CodexSnippet("受击天雷反劈攻击者", "[因果] 受击天雷 | 当 怪打我(hostile) -> 受击天雷() | 启用=是", "攻击你的敌怪立刻被天雷劈下"),
                    new CodexSnippet("击杀敌怪自动回血", "[因果] 击杀回血 | 当 死亡(hostile) -> 击杀回血(6) | 启用=是", "每击杀一只敌怪自动回复 6 点生命"),
                    new CodexSnippet("受击自动安全回家", "[因果] 受击归巢 | 当 怪打我(hostile) -> 安全回家() | 启用=是", "被敌怪打到时立刻传送回安全重生点"),
                    new CodexSnippet("禁止一切怪物回血", "[因果] 禁怪自愈 | 当 怪回血(hostile) -> 强行驳回() | 启用=是", "所有敌怪 Boss 无法回血"),
                    new CodexSnippet("敌弹幕全变鸡蛋", "[因果] 弹幕化蛋 | 当 发弹幕(hostile) -> 替换弹幕(minecraft:egg) | 启用=是", "远程弹幕全转为鸡蛋")
            );
            default -> List.of(
                    new CodexSnippet("改写事件说明", "# 删掉死亡/爆炸事件整行，或把 died 改为 survived 后落笔即可回溯！", "删行=浓墨涂黑抹除")
            );
        };
    }

    // ==================== Tiny Pure Helpers ====================

    private static Map<Integer, String> splitFullCodexSections(String fullText) {
        Map<Integer, String> map = new LinkedHashMap<>();
        if (fullText == null || fullText.isEmpty()) return map;
        int curCh = -1;
        StringBuilder buf = new StringBuilder();
        for (String line : fullText.replace("\r\n", "\n").split("\n")) {
            Matcher m = CHAPTER_HDR_PATTERN.matcher(line.trim());
            if (m.matches()) {
                if (curCh >= 0) map.put(curCh, buf.toString());
                buf.setLength(0);
                curCh = matchChapterTitle(line.trim());
            } else if (curCh >= 0) {
                buf.append(line).append('\n');
            }
        }
        if (curCh >= 0) map.put(curCh, buf.toString());
        return map;
    }

    private static int matchChapterTitle(String hdr) {
        for (int i = 0; i < CHAPTER_TITLES.length; i++) {
            if (hdr.contains(CHAPTER_TITLES[i])) return i;
        }
        if (hdr.contains("第壹章")) return 0;
        if (hdr.contains("第贰章")) return 1;
        if (hdr.contains("第叁章")) return 2;
        if (hdr.contains("第肆章")) return 3;
        if (hdr.contains("第伍章")) return 4;
        if (hdr.contains("第陆章")) return 5;
        return -1;
    }

    private static List<String> nonCommentLines(String text) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isBlank()) return out;
        for (String raw : text.replace("\r\n", "\n").split("\n")) {
            String t = raw.trim();
            if (!t.isEmpty() && !t.startsWith("#")) out.add(t);
        }
        return out;
    }

    @Nullable
    private static String findLineByLogId(List<String> lines, int logId) {
        String prefix = String.format(Locale.ROOT, "[#%04d]", logId);
        for (String l : lines) {
            if (l.startsWith(prefix)) return l;
        }
        return null;
    }

    @Nullable
    private static String[] splitKv(String s) {
        int eq = s.indexOf('=');
        if (eq <= 0) return null;
        return new String[]{s.substring(0, eq).trim(), s.substring(eq + 1).trim()};
    }

    private static String stripTrailingComment(String s) {
        int hash = s.indexOf('#');
        return (hash >= 0 ? s.substring(0, hash) : s).trim();
    }

    @Nullable
    private static String[] parseFuncCall(String s) {
        int open = s.indexOf('(');
        int close = s.lastIndexOf(')');
        if (open > 0 && close > open) {
            return new String[]{s.substring(0, open).trim(), s.substring(open + 1, close).trim()};
        }
        int openCn = s.indexOf('（');
        int closeCn = s.lastIndexOf('）');
        if (openCn > 0 && closeCn > openCn) {
            return new String[]{s.substring(0, openCn).trim(), s.substring(openCn + 1, closeCn).trim()};
        }
        return new String[]{s.trim(), ""};
    }

    private static String mapTriggerAlias(String t) {
        return switch (t) {
            case "爆炸", "爆炸时" -> AuthorCausalityEngine.TRIG_EXPLOSION;
            case "怪打我", "怪打我时" -> AuthorCausalityEngine.TRIG_MOB_HURT_PLAYER;
            case "玩家负面状态" -> AuthorCausalityEngine.TRIG_PLAYER_HARMFUL_EFFECT;
            case "怪回血", "怪回血时" -> AuthorCausalityEngine.TRIG_ENTITY_HEAL;
            case "挖方块", "挖方块时" -> AuthorCausalityEngine.TRIG_BLOCK_BREAK;
            case "发弹幕", "发弹幕时" -> AuthorCausalityEngine.TRIG_PROJECTILE_LAUNCH;
            case "死亡", "死亡时" -> AuthorCausalityEngine.TRIG_ENTITY_DEATH;
            default -> t.toUpperCase(Locale.ROOT);
        };
    }

    private static String mapActionAlias(String a) {
        return switch (a) {
            case "改烟花掉物" -> AuthorCausalityEngine.ACT_CANCEL_FIREWORK_LOOT;
            case "改为治疗" -> AuthorCausalityEngine.ACT_DAMAGE_TO_HEAL;
            case "全额反伤" -> AuthorCausalityEngine.ACT_THORNS_REFLECT;
            case "强行驳回" -> AuthorCausalityEngine.ACT_CANCEL_DENY;
            case "替换状态" -> AuthorCausalityEngine.ACT_REPLACE_EFFECT;
            case "追加掉落" -> AuthorCausalityEngine.ACT_BONUS_DROP;
            case "替换弹幕" -> AuthorCausalityEngine.ACT_REPLACE_PROJECTILE;
            case "改死后变形" -> AuthorCausalityEngine.ACT_MORPH_ENTITY;
            case "受击天雷" -> AuthorCausalityEngine.ACT_LIGHTNING_STRIKE;
            case "击杀回血" -> AuthorCausalityEngine.ACT_KILL_HEAL;
            case "安全回家" -> AuthorCausalityEngine.ACT_TELEPORT_SAFE_HOME;
            default -> a.toUpperCase(Locale.ROOT);
        };
    }

    private static ItemStack findNonBrushHandItem(@Nullable ServerPlayer sp) {
        if (sp == null) return ItemStack.EMPTY;
        if (!(sp.getMainHandItem().getItem() instanceof AuthorBrushItem) && !sp.getMainHandItem().isEmpty()) {
            return sp.getMainHandItem();
        }
        if (!(sp.getOffhandItem().getItem() instanceof AuthorBrushItem) && !sp.getOffhandItem().isEmpty()) {
            return sp.getOffhandItem();
        }
        return ItemStack.EMPTY;
    }

    private static String modeToZh(String mode) {
        return switch (mode) {
            case AuthorBlockAnnotationManager.MODE_INDESTRUCTIBLE -> "不可破坏";
            case AuthorBlockAnnotationManager.MODE_SCRIPT_TRIGGER -> "踏入剧本";
            case AuthorBlockAnnotationManager.MODE_INFINITE_CONTAINER -> "无限补货";
            default -> mode;
        };
    }

    private static boolean setGameRuleIfChanged(MinecraftServer server, String ruleName, String nextVal) {
        for (var e : AuthorWorldLawManager.collectAllGameRules(server)) {
            if (e.name().equals(ruleName)) {
                if (!e.value().equals(nextVal)) {
                    return AuthorWorldLawManager.setGameRule(server, ruleName, nextVal);
                }
                return false;
            }
        }
        return false;
    }

    private static CustomAuthorRecipe preserveUnchangedRecipeMeta(CustomAuthorRecipe parsed,
                                                                    List<CustomAuthorRecipe> existing,
                                                                    boolean[] claimed) {
        ItemStack parsedOut = StackData.load(parsed.resultStackTag());
        for (int i = 0; i < existing.size(); i++) {
            if (claimed[i]) continue;
            CustomAuthorRecipe old = existing.get(i);
            if (!old.ingredients().equals(parsed.ingredients()) || !old.name().equals(parsed.name())) {
                continue;
            }
            ItemStack oldOut = StackData.load(old.resultStackTag());
            if (oldOut.getItem() == parsedOut.getItem() && oldOut.getCount() == parsedOut.getCount()) {
                claimed[i] = true;
                return new CustomAuthorRecipe(
                        old.id(), parsed.name(), parsed.shapeless(), parsed.ingredients(), old.resultStackTag().copy());
            }
        }
        return parsed;
    }

    private static DropOverrideRule preserveUnchangedDropMeta(DropOverrideRule parsed,
                                                              List<DropOverrideRule> existing,
                                                              boolean[] claimed) {
        ItemStack parsedDrop = StackData.load(parsed.dropStackTag());
        for (int i = 0; i < existing.size(); i++) {
            if (claimed[i]) continue;
            DropOverrideRule old = existing.get(i);
            if (!old.targetType().equalsIgnoreCase(parsed.targetType())
                    || !old.targetId().equals(parsed.targetId())
                    || old.replaceExisting() != parsed.replaceExisting()) {
                continue;
            }
            ItemStack oldDrop = StackData.load(old.dropStackTag());
            if (oldDrop.getItem() == parsedDrop.getItem() && oldDrop.getCount() == parsedDrop.getCount()) {
                claimed[i] = true;
                return new DropOverrideRule(
                        old.id(), parsed.targetType(), parsed.targetId(),
                        old.dropStackTag().copy(), parsed.chance(), parsed.replaceExisting());
            }
        }
        return parsed;
    }

    private static boolean recipesMatch(List<CustomAuthorRecipe> a, List<CustomAuthorRecipe> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (!a.get(i).name().equals(b.get(i).name())
                    || a.get(i).shapeless() != b.get(i).shapeless()
                    || !a.get(i).ingredients().equals(b.get(i).ingredients())
                    || !a.get(i).resultStackTag().equals(b.get(i).resultStackTag())) return false;
        }
        return true;
    }

    private static boolean dropsMatch(List<DropOverrideRule> a, List<DropOverrideRule> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (!a.get(i).targetType().equalsIgnoreCase(b.get(i).targetType())
                    || !a.get(i).targetId().equals(b.get(i).targetId())
                    || !a.get(i).dropStackTag().equals(b.get(i).dropStackTag())
                    || Float.compare(a.get(i).chance(), b.get(i).chance()) != 0
                    || a.get(i).replaceExisting() != b.get(i).replaceExisting()) return false;
        }
        return true;
    }

    private static boolean causalityMatch(List<CausalityRule> a, List<CausalityRule> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            var x = a.get(i);
            var y = b.get(i);
            if (!x.name().equals(y.name()) || !x.triggerType().equals(y.triggerType())
                    || !x.targetFilter().equals(y.targetFilter()) || !x.actionType().equals(y.actionType())
                    || !x.actionParam().equals(y.actionParam()) || x.enabled() != y.enabled()) return false;
        }
        return true;
    }

    private static String trimNum(double d) {
        return Math.abs(d - Math.rint(d)) < 1e-4 ? String.valueOf(Math.round(d)) : String.format(Locale.ROOT, "%.2f", d);
    }

    private static boolean parseBool(String s, boolean fallback) {
        String low = s.trim().toLowerCase(Locale.ROOT);
        if ("false".equals(low) || "0".equals(low) || "off".equals(low) || "关".equals(low) || "关闭".equals(low)
                || "否".equals(low) || "禁止".equals(low)) return false;
        if ("true".equals(low) || "1".equals(low) || "on".equals(low) || "开".equals(low) || "开启".equals(low)
                || "是".equals(low) || "允许".equals(low)) return true;
        return fallback;
    }

    private static double parseDouble(String s, double fallback) {
        if (s == null) return fallback;
        try {
            Matcher m = Pattern.compile("(-?\\d+(?:\\.\\d+)?)").matcher(s);
            if (m.find()) {
                double parsed = Double.parseDouble(m.group(1));
                return Double.isFinite(parsed) ? parsed : fallback;
            }
        } catch (NumberFormatException ignored) {
        }
        return fallback;
    }
}
