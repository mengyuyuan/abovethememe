package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.AuthorCausalityEngine;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import com.abovethememe.core.authorbrush.StoryScriptCompiler;
import com.abovethememe.core.authorbrush.WorldCodexEngine;
import com.abovethememe.network.AuthorBrushActionPacket;
import com.abovethememe.network.AuthorFeatureActionPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.WorldCodexActionPacket;
import com.abovethememe.network.WorldCodexActionPacket.Action;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** One live manuscript. Every edit, including the source text, belongs to the same world-space folio. */
public class AuthorManuscriptScreen extends Screen {
    static final List<StoryScriptCompiler.StoryTemplate> sentences;
    static {
        var choices=new ArrayList<>(StoryScriptCompiler.TEMPLATES);
        choices.add(new StoryScriptCompiler.StoryTemplate("64个钻石", "给我64个钻石"));
        choices.add(new StoryScriptCompiler.StoryTemplate("飞行无敌", "让我飞行且开启无敌"));
        choices.add(new StoryScriptCompiler.StoryTemplate("秒杀周围怪", "秒杀周围怪物"));
        choices.add(new StoryScriptCompiler.StoryTemplate("前方大爆炸", "前方引爆大爆炸"));
        choices.add(new StoryScriptCompiler.StoryTemplate("传最近村庄", "带我去最近的村庄"));
        choices.add(new StoryScriptCompiler.StoryTemplate("去下界", "带我去下界"));
        choices.add(new StoryScriptCompiler.StoryTemplate("僵尸变友军", "让僵尸变成友军且不再怕太阳"));
        choices.add(new StoryScriptCompiler.StoryTemplate("泥土合钻石", "以后两个泥土可以合成钻石"));
        choices.add(new StoryScriptCompiler.StoryTemplate("副手神级附魔", "给副手加上锋利10和抢夺5和经验修补和引雷不朽"));
        choices.add(new StoryScriptCompiler.StoryTemplate("建避难所", "在我面前建个黑曜石小屋"));
        choices.add(new StoryScriptCompiler.StoryTemplate("开死亡不掉落", "开启死亡不掉落"));
        choices.add(new StoryScriptCompiler.StoryTemplate("夷为平地", "把前方夷为平地"));
        choices.add(new StoryScriptCompiler.StoryTemplate("改写村民交易", "把面前的村民交易改为1个泥土换64个钻石"));
        sentences=choices.stream().distinct().toList();
    }

    record ActiveEntry(String title, String sub, Runnable toggleAct, Runnable delAct, boolean isEnabled) {}

    static List<ActiveEntry> activeEntries() {
        List<ActiveEntry> actives = new ArrayList<>();
        for (var cr : AuthorBrushClientCache.getCausalityRules()) {
            actives.add(new ActiveEntry("因果·" + cr.name(), cr.triggerType() + " -> " + cr.actionType(),
                    () -> ModNetwork.sendToServer(new AuthorFeatureActionPacket(AuthorFeatureActionPacket.Action.TOGGLE_CAUSALITY, 0, cr.id(), "")),
                    () -> ModNetwork.sendToServer(new AuthorFeatureActionPacket(AuthorFeatureActionPacket.Action.DELETE_CAUSALITY, 0, cr.id(), "")),
                    cr.enabled()));
        }
        for (var rec : AuthorBrushClientCache.getCustomRecipes()) {
            actives.add(new ActiveEntry("配方·" + rec.name(), String.join("+", rec.ingredients()),
                    null,
                    () -> ModNetwork.sendToServer(new AuthorFeatureActionPacket(AuthorFeatureActionPacket.Action.DELETE_CUSTOM_RECIPE, 0, rec.id(), "")),
                    true));
        }
        for (var dr : AuthorBrushClientCache.getDropRules()) {
            actives.add(new ActiveEntry("掉落·" + dr.targetId() + " -> " + dr.dropDisplay(), dr.targetType(),
                    null,
                    () -> ModNetwork.sendToServer(new AuthorFeatureActionPacket(AuthorFeatureActionPacket.Action.DELETE_DROP_OVERRIDE, 0, dr.id(), "")),
                    true));
        }
        for (var z : AuthorBrushClientCache.getZones()) {
            actives.add(new ActiveEntry("法域·" + z.label(),
                    z.ruleType() + " (" + z.x() + "," + z.y() + "," + z.z() + ")",
                    null,
                    () -> ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.REMOVE_ZONE, 0, z.id(), "")),
                    true));
        }
        return actives;
    }

    void enact(LawPreset lp) {
        if (lp.isCausality()) {
            var preset = resolveCausalityPreset(lp);
            ModNetwork.sendToServer(new AuthorFeatureActionPacket(
                    AuthorFeatureActionPacket.Action.ADD_CAUSALITY, 0,
                    preset.name(), preset.triggerType(), preset.targetFilter(),
                    preset.actionType(), preset.actionParam()));
        } else {
            minecraft.setScreen(new StoryProofScreen(this, lp.storyScript()));
        }
    }

    record LawPreset(String label, String hint, boolean isCausality, int causalityIdx,
                             String triggerType, String actionType, String storyScript) {}

    static final List<LawPreset> LAW_PRESETS = List.of(
            new LawPreset("苦力怕自爆 → 放烟花掉钻石", "取消爆炸破坏，改为烟花与钻石掉落", true, 0,
                    AuthorCausalityEngine.TRIG_EXPLOSION, AuthorCausalityEngine.ACT_CANCEL_FIREWORK_LOOT, ""),
            new LawPreset("怪物打我 → 变成回血", "敌怪攻击玩家时反向治疗玩家", true, 1,
                    AuthorCausalityEngine.TRIG_MOB_HURT_PLAYER, AuthorCausalityEngine.ACT_DAMAGE_TO_HEAL, ""),
            new LawPreset("怪物打我 → 100%反伤回自身", "敌怪对玩家的伤害全额反弹给自身", true, 2,
                    AuthorCausalityEngine.TRIG_MOB_HURT_PLAYER, AuthorCausalityEngine.ACT_THORNS_REFLECT, ""),
            new LawPreset("禁止一切怪物 / Boss 回血", "锁死敌对生物治疗再生机制", true, 6,
                    AuthorCausalityEngine.TRIG_ENTITY_HEAL, AuthorCausalityEngine.ACT_CANCEL_DENY, ""),
            new LawPreset("全服僵尸 → 友军 + 不怕太阳 + 掉钻石", "修改全服僵尸族群设定（可在源码第贰章查看）", false, -1, "", "", "让僵尸变成友军且不再怕太阳且必掉钻石"),
            new LawPreset("两个泥土 → 合成一颗钻石", "动态新增工作台合成配方", false, -1, "", "", "以后两个泥土可以合成钻石"),
            new LawPreset("挖掘石头 → 必掉钻石", "改写全服石头掉落表", false, -1, "", "", "以后挖石头必掉钻石"),
            new LawPreset("禁止真菌与幽匿刷怪", "封锁 Spore / SculkHorde 模组刷怪", false, -1, "", "", "从此真菌与幽匿不再于此界滋生")
    );

    private static AuthorCausalityEngine.CausalityPreset resolveCausalityPreset(LawPreset lp) {
        for (var p : AuthorCausalityEngine.PRESETS) {
            if (p.triggerType().equals(lp.triggerType()) && p.actionType().equals(lp.actionType())) {
                return p;
            }
        }
        int safeIdx = Math.max(0, Math.min(AuthorCausalityEngine.PRESETS.size() - 1, lp.causalityIdx()));
        return AuthorCausalityEngine.PRESETS.get(safeIdx);
    }

    private AuthorUiStyle.CodexTextArea storyBox;
    private String storyDraft = "";
    private int activeChapter = 0;
    private final String[] baselineChapters = new String[WorldCodexEngine.CHAPTER_COUNT];
    private final String[] workingChapters = new String[WorldCodexEngine.CHAPTER_COUNT];
    private AuthorUiStyle.CodexTextArea codexBox;
    private EditBox searchBox;
    private String searchQuery = "";
    private final List<Integer> matchedLines = new ArrayList<>();
    private int matchCursor = 0;
    private WorldCodexEngine.ValidationResult liveValidation = new WorldCodexEngine.ValidationResult(0, 0, List.of());
    private final AuthorFolio folio=new AuthorFolio(this);
    private final String[] submittedChapters=new String[WorldCodexEngine.CHAPTER_COUNT];
    public boolean inFolio() { return folio != null; }
    void confirmStroke(com.abovethememe.core.authorbrush.AuthorInk stroke) {
        folio.confirm(stroke);
    }

    void bindFolio() {
        saveCurrentBoxToWorking();
        clearWidgets();
        setFocused(null);
        storyBox=null;
        codexBox=null;
        searchBox=null;
        activeChapter=folio.currentChapter();
        folio.bind(width,height);
    }

    void chapterEditor(int x,int y,int w,int h) {
        int part=activeChapter;
        codexBox=new AuthorUiStyle.CodexTextArea(font,x,y,w,h,Component.literal("起草本卷"),
                Component.literal(WorldCodexEngine.CHAPTER_TITLES[part])).ink();
        codexBox.setCharacterLimit(28000);
        codexBox.setValue(chapterText(part));
        codexBox.setValueListener(value->{
            workingChapters[part]=value;
            recomputeSearchMatches(false);
            liveValidation=WorldCodexEngine.validateChapterText(part,value);
        });
        liveValidation=WorldCodexEngine.validateChapterText(part,chapterText(part));
        recomputeSearchMatches(false);
        addRenderableWidget(codexBox);
        setInitialFocus(codexBox);
    }

    WorldCodexEngine.ValidationResult validation() { return liveValidation; }

    void undoEdition() {
        ModNetwork.sendToServer(new WorldCodexActionPacket(
                Action.UNDO_CODEX, activeChapter, AuthorBrushClientCache.getInspectedEntityId(), "", ""));
    }

    void inkEditor(int x,int y,int w,int h) {
        storyBox=new AuthorUiStyle.CodexTextArea(font,x,y,w,h,
                Component.literal("在这里落笔"),Component.literal("手稿"));
        storyBox.setCharacterLimit(1000);
        storyBox.setValue(storyDraft);
        storyBox.setValueListener(text->storyDraft=text);
        addRenderableWidget(storyBox);
        setInitialFocus(storyBox);
    }

    EditBox inkField(int x,int y,int w,String value,int limit,java.util.function.Consumer<String> listener) {
        EditBox field=new EditBox(font,x,y,w,12,Component.literal("批注"));
        field.setBordered(false);
        field.setMaxLength(limit);
        field.setTextColor(0xFFFFF7DB);
        field.setValue(value);
        field.setResponder(listener);
        return addRenderableWidget(field);
    }

    void focusInk(EditBox field) {
        setFocused(field);
        field.setFocused(true);
    }

    String draft() { return storyBox==null?storyDraft:storyBox.getValue(); }

    String chapterText(int chapter) {
        String text=workingChapters[chapter];
        return text==null?"":text;
    }

    List<RealityLogEntry.ClientView> folioLogs(int filter) {
        List<RealityLogEntry.ClientView> all = AuthorBrushClientCache.getLogEntries();
        List<RealityLogEntry.ClientView> out = new ArrayList<>();
        for (int i = all.size() - 1; i >= 0; i--) {
            var e = all.get(i);
            String cat = e.categoryName();
            boolean match = switch (filter) {
                case 1 -> "ENTITY".equals(cat) || "SPAWN".equals(cat);
                case 2 -> "DEATH".equals(cat);
                case 3 -> "EXPLOSION".equals(cat) || "TERRAIN".equals(cat);
                case 4 -> "DAMAGE".equals(cat) || "ITEM".equals(cat) || "ANOMALY".equals(cat) || "TARGET".equals(cat);
                default -> true;
            };
            if (match) out.add(e);
        }
        return out;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button==0 && folio.drag(mouseX,mouseY)) return true;
        return super.mouseDragged(mouseX,mouseY,button,dragX,dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (folio.release(mouseX,mouseY,button)) return true;
        return super.mouseReleased(mouseX,mouseY,button);
    }

    public AuthorManuscriptScreen(int focusChapter, boolean codexMode) {
        super(Component.translatable("gui.abovethememe.author_brush.title"));
        int ch = Math.max(0, Math.min(WorldCodexEngine.CHAPTER_COUNT - 1, focusChapter));
        this.activeChapter = ch;
        folio.focus(ch);
        syncChaptersFromCache(true);
    }

    public AuthorManuscriptScreen(int focusEntryId) {
        this(0, true);
        folio.selectRecord(focusEntryId);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public void reloadCodexFromCache(int focusChapter) {
        // A late response must not write a chapter into the page the writer has since turned to.
        for (int part=0;part<WorldCodexEngine.CHAPTER_COUNT;part++) {
            boolean accept=!isChapterDirty(part) || (part==focusChapter
                    && Objects.equals(workingChapters[part],submittedChapters[part])
                    && !AuthorBrushClientCache.getCodexStatusFeedback().startsWith("⚠"));
            baselineChapters[part]=AuthorBrushClientCache.getCodexChapter(part);
            if (accept) workingChapters[part]=baselineChapters[part];
        }
        if (focusChapter>=0 && focusChapter<submittedChapters.length) submittedChapters[focusChapter]=null;
        if (codexBox!=null && !Objects.equals(codexBox.getValue(),chapterText(activeChapter)))
            codexBox.setValue(chapterText(activeChapter));
        folio.receive(AuthorBrushClientCache.getCodexStatusFeedback());
        recomputeSearchMatches(false);
    }

    public void focusTabFromServer(int focus) {
        folio.focus(focus);
        bindFolio();
    }

    public void refreshFromCache(int focusEntryId) {
        folio.selectRecord(focusEntryId);
        syncChaptersFromCache(false);
    }

    public void refreshFeatureFields() {
        syncChaptersFromCache(false);
    }

    private void syncChaptersFromCache(boolean overwriteWorking) {
        for (int i = 0; i < WorldCodexEngine.CHAPTER_COUNT; i++) {
            String latest = AuthorBrushClientCache.getCodexChapter(i);
            boolean accept=overwriteWorking || workingChapters[i]==null || !isChapterDirty(i);
            baselineChapters[i] = latest;
            if (accept) {
                workingChapters[i] = latest;
            }
        }
    }

    boolean isChapterDirty(int ch) {
        String a = baselineChapters[ch] != null ? baselineChapters[ch] : "";
        String b = workingChapters[ch] != null ? workingChapters[ch] : "";
        return !Objects.equals(a, b);
    }

    @Override protected void init() { bindFolio(); }

    @Override public void tick() {
        super.tick();
        if (folio.page.finished()) { onClose(); return; }
        if (codexBox!=null) codexBox.tick();
        if (searchBox!=null) searchBox.tick();
        if (storyBox!=null) storyBox.tick();
    }

    static String categoryLabelZh(String cat) {
        return switch (cat) {
            case "ENTITY" -> "生物";
            case "DEATH" -> "死亡";
            case "EXPLOSION" -> "爆炸";
            case "TERRAIN" -> "地形";
            case "DAMAGE" -> "伤害";
            case "SPAWN" -> "生成";
            case "ITEM" -> "物品";
            case "TARGET" -> "锁定";
            case "ANOMALY" -> "异常";
            case "LAW_OVERRIDE" -> "拦截";
            default -> "实录";
        };
    }

    static String formatFriendlyLogTitle(RealityLogEntry.ClientView e) {
        String t = e.text();
        if ("ENTITY".equals(e.categoryName())) {
            t = t.replace("hp=", "生命=").replace("pos=", "坐标=")
                    .replace("faction=ALLY", "阵营=友军")
                    .replace("faction=HOSTILE", "阵营=敌对")
                    .replace("faction=NEUTRAL", "阵营=中立")
                    .replace("frozen=true", "已定身")
                    .replace("frozen=false", "");
        } else if ("ANOMALY".equals(e.categoryName())) {
            t = t.replace("[DAYUN_2D_FLATTEN] ", "").replace(" afflicted by ", " · ")
                    .replace("OOB-Kindness", "善良之剑").replace("OOB-Madubiao", "马騳骉")
                    .replace("OOB-BitterPotato", "苦闷马铃薯").replace("MEME-007 OOB-伪人", "伪人")
                    .replace(" stage=", " · 阶段 ").replace(" progress=", " · 进度 ");
        } else if ("EXPLOSION".equals(e.categoryName())) {
            t = t.replace("destroyed ", "炸毁了 ").replace(" blocks at ", " 个方块 @ ");
        } else if ("DEATH".equals(e.categoryName())) {
            if ("survived".equals(t)) return "此段命数已改为存活";
            t = t.replace(" died by ", " 死于 ").replace(" survived (revised)", "  已存活")
                    .replace(" survived (rewritten by Author's Brush)", "  已存活")
                    .replace("死于 genericKill", "命数已尽").replace("死于 fall ", "坠落身亡 ")
                    .replace("死于 drown ", "溺亡 ").replace("死于 lava ", "葬身熔岩 ")
                    .replace("死于 onFire ", "葬身火海 ").replace(" at (", "  于 (");
        } else if ("SPAWN".equals(e.categoryName())) {
            t = t.replace("minecraft:", "").replace(" at (", "  现身于 (").replace(" hp=", "  生命 ");
        } else if ("TARGET".equals(e.categoryName())) {
            t = t.replace(" targeted ", " 将目标转向 ");
        } else if ("ITEM".equals(e.categoryName())) {
            t = t.replace(" obtained ", " 获得了 ");
        } else if ("DAMAGE".equals(e.categoryName())) {
            t = t.replace(" dealt ", " 造成 ").replace(" dmg to ", " 点伤害于 ").replace(" (hp=", " (生命 ");
        }
        return t.trim();
    }

    void castStory() {
        if (storyBox == null) return;
        String txt = storyBox.getValue().trim();
        minecraft.setScreen(new StoryProofScreen(this, txt));
    }

    void keepDraft(String text) {
        if (storyBox != null) storyBox.setValue(text);
        storyDraft = text;
    }

    void applyCurrentChapter() {
        saveCurrentBoxToWorking();
        String prev = baselineChapters[activeChapter] != null ? baselineChapters[activeChapter] : "";
        String cur = workingChapters[activeChapter] != null ? workingChapters[activeChapter] : "";
        submittedChapters[activeChapter]=cur;
        ModNetwork.sendToServer(new WorldCodexActionPacket(
                Action.APPLY_CHAPTER, activeChapter, AuthorBrushClientCache.getInspectedEntityId(), prev, cur));
    }

    private void recomputeSearchMatches(boolean jumpToFirst) {
        matchedLines.clear();
        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        if (!q.isEmpty()) {
            String src = workingChapters[activeChapter] != null ? workingChapters[activeChapter] : "";
            String[] lines = src.split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                if (lines[i].toLowerCase(Locale.ROOT).contains(q)) {
                    matchedLines.add(i);
                }
            }
        }
        if (matchedLines.isEmpty()) {
            matchCursor = 0;
        } else {
            if (jumpToFirst || matchCursor >= matchedLines.size()) matchCursor = 0;
            if (jumpToFirst && codexBox != null) codexBox.scrollToLine(matchedLines.get(matchCursor), font.lineHeight);
        }
    }

    void stepSearchMatch(int delta) {
        if (matchedLines.isEmpty() || codexBox == null) return;
        matchCursor = Math.floorMod(matchCursor + delta, matchedLines.size());
        codexBox.scrollToLine(matchedLines.get(matchCursor), font.lineHeight);
    }

    private void saveCurrentBoxToWorking() {
        if (codexBox != null) {
            workingChapters[activeChapter] = codexBox.getValue();
        }
        if (storyBox != null) {
            storyDraft = storyBox.getValue();
        }
    }

    void searchLine(int x,int y,int w) {
        searchBox=inkField(x,y,w,searchQuery,80,text->{
            searchQuery=text;
            recomputeSearchMatches(true);
        });
        searchBox.setHint(Component.literal("搜索本卷"));
        recomputeSearchMatches(false);
    }

    void seek() {
        if (searchBox!=null) {
            focusInk(searchBox);
            recomputeSearchMatches(true);
        }
    }

    String matchStatus() {
        if (searchQuery.isBlank()) return "查找";
        return matchedLines.isEmpty() ? "未找到" : (matchCursor+1)+" / "+matchedLines.size();
    }

    void appendLine(String line) {
        var source=chapterText(activeChapter);
        var joined=source.isBlank() ? line : source+(source.endsWith("\n")?"":"\n")+line;
        if (joined.length()>28000) { folio.receive("本卷已满，未添加词条"); return; }
        workingChapters[activeChapter]=joined;
        folio.editChapter(activeChapter);
        if (codexBox!=null) codexBox.scrollToBottom();
    }

    void revert() {
        workingChapters[activeChapter]=baselineChapters[activeChapter];
        if (codexBox!=null) codexBox.setValue(chapterText(activeChapter));
        recomputeSearchMatches(true);
    }

    void send(Action action,String before,String after) {
        ModNetwork.sendToServer(new WorldCodexActionPacket(action,activeChapter,
                action==Action.REFRESH_CODEX ? AuthorBrushClientCache.getInspectedEntityId() : -1,before,after));
    }

    void localCopy() {
        String name=AuthorBrushClientCache.getCodexFilePath();
        File file=name==null || name.isBlank() ? null : new File(name);
        if (file!=null && file.isFile()) Util.getPlatform().openFile(file);
        else folio.receive("尚未生成本地法典");
    }

    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partialTick) {
        folio.draw(g,width,height,mouseX,mouseY);
        if(!folio.page.closing()) super.render(g,mouseX,mouseY,partialTick);
        folio.finish(g,width);
    }

    @Override public boolean mouseClicked(double mouseX,double mouseY,int button) {
        if (folio.press(mouseX,mouseY,button)) return true;
        return super.mouseClicked(mouseX,mouseY,button);
    }

    @Override public boolean mouseScrolled(double mouseX,double mouseY,double delta) {
        if (folio.wheel(mouseX,mouseY,delta)) return true;
        return super.mouseScrolled(mouseX,mouseY,delta);
    }

    @Override public boolean keyPressed(int keyCode,int scanCode,int modifiers) {
        boolean ctrl=Screen.hasControlDown();
        if (keyCode==GLFW.GLFW_KEY_TAB && !ctrl && !Screen.hasShiftDown()) {
            folio.tools();
            return true;
        }
        if (ctrl && keyCode==GLFW.GLFW_KEY_F) {
            if (searchBox==null) folio.editChapter(folio.currentChapter());
            seek();
            return true;
        }
        if (searchBox!=null && searchBox.isFocused()) {
            if (keyCode==GLFW.GLFW_KEY_ESCAPE) {
                searchBox.setValue("");
                setFocused(codexBox);
                return true;
            }
            if (keyCode==GLFW.GLFW_KEY_ENTER || keyCode==GLFW.GLFW_KEY_KP_ENTER) {
                stepSearchMatch(Screen.hasShiftDown()?-1:1);
                return true;
            }
        }
        if (keyCode==GLFW.GLFW_KEY_ESCAPE && folio.dismiss()) return true;
        if (ctrl && keyCode==GLFW.GLFW_KEY_S && codexBox!=null) {
            applyCurrentChapter();
            return true;
        }
        if (ctrl && (keyCode==GLFW.GLFW_KEY_ENTER || keyCode==GLFW.GLFW_KEY_KP_ENTER)
                && folio.section==AuthorFolio.STORY && storyBox!=null) {
            castStory();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
