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
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Player-friendly visual MEME-005 OOB-Author's Brush Manuscript Terminal:
 * - Tab 0 (实录修订): Event cards with 1-click actions (Revive Dead, Restore Explosion, 1HP/Full/Ally/Freeze/Erase Entity)
 * - Tab 1 (世界法则): Visual ON/OFF toggles, Gravity/Time/Weather/Damage/AI pill selectors & 1-click presets
 * - Tab 2 (言出法随): Natural-language Chinese decree input with live semantic preview & quick wish chips
 * - Source Toggle (</> 源码): Full 6-chapter World Codex text editor & Desktop .txt hot-sync
 */
public class AuthorManuscriptScreen extends Screen {

    private record PhraseChip(String label, String clause) {}

    private static final List<PhraseChip> STORY_PHRASE_CHIPS = List.of(
            new PhraseChip("+64个钻石", "给我64个钻石"),
            new PhraseChip("+飞行无敌", "让我飞行且开启无敌"),
            new PhraseChip("+秒杀周围怪", "秒杀周围怪物"),
            new PhraseChip("+前方大爆炸", "前方引爆大爆炸"),
            new PhraseChip("+传最近村庄", "带我去最近的村庄"),
            new PhraseChip("+去下界", "带我去下界"),
            new PhraseChip("+僵尸变友军", "让僵尸变成友军且不再怕太阳"),
            new PhraseChip("+泥土合钻石", "以后两个泥土可以合成钻石"),
            new PhraseChip("+副手神级附魔", "给副手加上锋利10和抢夺5和经验修补和引雷不朽"),
            new PhraseChip("+建避难所", "在我面前建个黑曜石小屋"),
            new PhraseChip("+开死亡不掉落", "开启死亡不掉落"),
            new PhraseChip("+夷为平地", "把前方夷为平地"),
            new PhraseChip("+改写村民交易", "把面前的村民交易改为1个泥土换64个钻石")
    );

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

    private static final String[] SHORT_CH_NAMES = {
            "壹·物理自然", "贰·生物族群", "叁·物品经济", "肆·Mod总账", "伍·因果剧本", "陆·世界实录"
    };

    private static final String[] CHAPTER_TOOLTIPS = {
            "控制昼夜时间、天气、重力、火焰蔓延、爆炸与全界生物刷怪",
            "按族群与准心锁定个体改写生命、移速、友军/旁白、日光自燃、掉落与 NBT",
            "编辑副手朱批、方块特性(不毁/剧本/无限箱)、合成配方、掉落覆盖与自定义异常",
            "统一检索与改写原版及所有已加载 Mod 的 GameRules 规则总账",
            "编写全局 IF -> THEN 因果律事件链（如受击天雷、击杀回血、破块爆钻石等）",
            "实时记录世界事件，删除对应条目再落笔即可回溯抹除已发生的实录"
    };

    private record ClickHit(int x0, int y0, int x1, int y1, Runnable action, List<Component> tooltip) {}

    // 0 = Visual Logs (实录修订), 1 = Visual Laws (世界法则), 2 = Natural Language (言出法随), 3 = Source Codex (源码)
    private int activeMode = 0;
    private int lastVisualMode = 0;

    // Mode 0 state
    private int logFilter = 0; // 0=全部, 1=生物, 2=死亡, 3=爆炸, 4=伤害/其他
    private int logScroll = 0;
    private int logListT, logListB;
    private final List<ClickHit> visualLogHits = new ArrayList<>();

    // Mode 1 state
    private int presetScroll = 0;
    private int activeRuleScroll = 0;
    private int presetL, presetR, presetT, presetB;
    private int activeL, activeR, activeT, activeB;
    private final List<ClickHit> visualLawHits = new ArrayList<>();

    // Mode 2 state (言出法随)
    private AuthorUiStyle.CodexTextArea storyBox;
    private String storyDraft = "";
    private List<StoryScriptCompiler.StoryBeat> compiledPreview = List.of();
    private int storyMainX, storyMainW, phraseStripY, phraseStripBottomY;
    private int storySideX, storySideR, storyTplTop, storyTplBot;
    private int storyTemplateScroll = 0;

    // Mode 3 state (源码 / 6章宇宙法典)
    private int activeChapter = 0;
    private int rightSubTab = 0;
    private int rightScrollOffset = 0;
    private final String[] baselineChapters = new String[WorldCodexEngine.CHAPTER_COUNT];
    private final String[] workingChapters = new String[WorldCodexEngine.CHAPTER_COUNT];
    private AuthorUiStyle.CodexTextArea codexBox;
    private EditBox searchBox;
    private String searchQuery = "";
    private final List<Integer> matchedLines = new ArrayList<>();
    private int matchCursor = 0;
    private AuthorUiStyle.StyledButton btnApplyCodex;
    private AuthorUiStyle.StyledButton btnRevertChapter;
    private final AuthorUiStyle.StyledButton[] chapterButtons = new AuthorUiStyle.StyledButton[WorldCodexEngine.CHAPTER_COUNT];
    private WorldCodexEngine.ValidationResult liveValidation = new WorldCodexEngine.ValidationResult(0, 0, List.of());
    private int rightPanelX, rightPanelW, rightListT, rightListB;
    private int searchClearX, searchClearY;
    private int matchPrevX, matchPrevY, matchNextX, matchNextY;
    private int statusPillX, statusPillY, statusPillW, statusPillH;

    // Shell bounds & buttons
    private int fl, ft, fr, fb;
    private int bodyT, bodyB;
    private final List<AuthorUiStyle.StyledButton> styledButtons = new ArrayList<>();
    private AuthorUiStyle.StyledButton btnOpenLocalCodex;
    private int headerRightEdge;
    private List<Component> pendingTooltip = null;


    // Normal interaction lives on the leaves. Tab always leads back to the complete precision editor.
    private final AuthorFolio folio=new AuthorFolio(this);
    private final String[] submittedChapters=new String[WorldCodexEngine.CHAPTER_COUNT];
    private boolean reading=true;
    public boolean inFolio() { return reading; }
    void confirmStroke(com.abovethememe.core.authorbrush.AuthorInk stroke) {
        if(reading) folio.confirm(stroke);
    }

    void bindFolio() {
        saveCurrentBoxToWorking();
        clearWidgets();
        setFocused(null);
        styledButtons.clear();
        storyBox=null;
        codexBox=null;
        searchBox=null;
        activeMode=folio.precisionMode();
        activeChapter=folio.precisionChapter();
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
            liveValidation=WorldCodexEngine.validateChapterText(part,value);
        });
        liveValidation=WorldCodexEngine.validateChapterText(part,chapterText(part));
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
                Component.literal("在这里落笔"),Component.literal("手稿")).draft();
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
        logFilter=filter;
        return getFilteredLogsReversed();
    }

    void precision() {
        saveCurrentBoxToWorking();
        reading=false;
        activeMode=folio.precisionMode();
        activeChapter=folio.precisionChapter();
        setFocused(null);
        rebuildWidgetsForMode();
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (reading && button==0 && folio.drag(mouseX,mouseY)) return true;
        return super.mouseDragged(mouseX,mouseY,button,dragX,dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (reading && folio.release(mouseX,mouseY,button)) return true;
        return super.mouseReleased(mouseX,mouseY,button);
    }

    public AuthorManuscriptScreen(int focusChapter, boolean codexMode) {
        super(Component.translatable("gui.abovethememe.author_brush.title"));
        int ch = Math.max(0, Math.min(WorldCodexEngine.CHAPTER_COUNT - 1, focusChapter));
        this.activeChapter = ch;
        folio.focus(ch);
        // Normal right-click (ch == 0) opens player-friendly 实录修订; explicit mob/block scan (ch == 1 or 2) opens Source Chapter directly
        if (ch == 1 || ch == 2) {
            this.activeMode = 3;
        } else {
            this.activeMode = 0;
        }
        syncChaptersFromCache(true);
    }

    public AuthorManuscriptScreen(int focusEntryId) {
        this(0, true);
        folio.selectRecord(focusEntryId);
        if (focusEntryId > 0) {
            this.activeMode = 0;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public void reloadCodexFromCache(int focusChapter) {
        if (reading) {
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
            return;
        }
        if (focusChapter >= 0 && focusChapter < WorldCodexEngine.CHAPTER_COUNT) {
            this.activeChapter = focusChapter;
            syncChaptersFromCache(true);
        } else {
            for (int i = 0; i < WorldCodexEngine.CHAPTER_COUNT; i++) {
                String oldBase = baselineChapters[i];
                String latest = AuthorBrushClientCache.getCodexChapter(i);
                baselineChapters[i] = latest;
                if (workingChapters[i] == null || workingChapters[i].isEmpty()
                        || Objects.equals(oldBase, workingChapters[i])) {
                    workingChapters[i] = latest;
                }
            }
        }
        if (codexBox != null && activeMode == 3) {
            String target = workingChapters[activeChapter] != null ? workingChapters[activeChapter] : "";
            if (!Objects.equals(codexBox.getValue(), target)) {
                codexBox.setValue(target);
            }
            liveValidation = WorldCodexEngine.validateChapterText(activeChapter, target);
            recomputeSearchMatches(false);
        }
        if (focusChapter >= 0 && minecraft != null && activeMode == 3) {
            rebuildWidgetsForMode();
        } else if (activeMode == 3) {
            updateDirtyVisuals();
        }
    }

    public void focusTabFromServer(int focus) {
        if (reading) { folio.focus(focus); bindFolio(); return; }
        if (focus == 1 || focus == 2) {
            this.activeMode = 3;
            this.activeChapter = focus;
            if (minecraft != null) rebuildWidgetsForMode();
        }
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
            baselineChapters[i] = latest;
            if (overwriteWorking || workingChapters[i] == null || workingChapters[i].isEmpty()) {
                workingChapters[i] = latest;
            }
        }
    }

    boolean isChapterDirty(int ch) {
        String a = baselineChapters[ch] != null ? baselineChapters[ch] : "";
        String b = workingChapters[ch] != null ? workingChapters[ch] : "";
        return !Objects.equals(a, b);
    }

    @Override
    protected void init() {
        int padX = Math.max(6, Math.min(18, width / 26));
        int padY = Math.max(6, Math.min(14, height / 24));
        fl = padX;
        ft = padY;
        fr = Math.min(width - 4, Math.max(fl + 300, width - padX));
        fb = Math.min(height - 4, Math.max(ft + 190, height - padY));
        bodyT = ft + 46;
        bodyB = fb - 18;
        if (reading) bindFolio();
        else rebuildWidgetsForMode();
    }

    @Override
    public void tick() {
        super.tick();
        if (reading && folio.page.finished()) { onClose(); return; }



    }

    private <T extends AuthorUiStyle.StyledButton> T addStyled(T btn) {
        styledButtons.add(btn);
        return addRenderableWidget(btn);
    }

    private void rebuildWidgetsForMode() {
        if (storyBox != null) {
            storyDraft = storyBox.getValue();
        }
        clearWidgets();
        styledButtons.clear();
        btnRevertChapter = null;
        btnApplyCodex = null;
        codexBox = null;
        searchBox = null;
        storyBox = null;
        for (int i = 0; i < chapterButtons.length; i++) chapterButtons[i] = null;

        int W = fr - fl;

        // Top-right header buttons
        int rx = fr - 6;
        int btnY = ft + 4;

        rx -= 18;
        addStyled(new AuthorUiStyle.StyledButton(rx, btnY, 18, 16, Component.literal("✕"),
                AuthorUiStyle.Variant.DANGER, this::onClose))
                .setTooltipLines(List.of(Component.literal("关闭终端 (ESC)").withStyle(ChatFormatting.GRAY)));

        rx -= 38;
        addStyled(new AuthorUiStyle.StyledButton(rx, btnY, 34, 16,
                Component.literal(AuthorUiStyle.isDarkTheme() ? "宣纸" : "墨玉"),
                AuthorUiStyle.Variant.SECONDARY, () -> {
                    saveCurrentBoxToWorking();
                    AuthorUiStyle.toggleTheme();
                    rebuildWidgetsForMode();
                }))
                .setTooltipLines(List.of(Component.literal("切换墨玉 / 古宣风格").withStyle(ChatFormatting.GRAY)));

        rx -= 56;
        boolean inSource = (activeMode == 3);
        addStyled(new AuthorUiStyle.StyledButton(rx, btnY, 52, 16,
                Component.literal(inSource ? "←可视化" : "</>源码"),
                inSource ? AuthorUiStyle.Variant.PRIMARY : AuthorUiStyle.Variant.SECONDARY, () -> {
                    if (activeMode == 3) {
                        switchMode(lastVisualMode);
                    } else {
                        lastVisualMode = activeMode;
                        switchMode(3);
                    }
                }))
                .setTooltipLines(List.of(
                        Component.literal(inSource ? "切回可视化按钮界面" : "切到 6 章完整宇宙法典源码文本编辑").withStyle(ChatFormatting.GOLD)));

        if (AuthorBrushClientCache.canOpenLocalCodex() && !AuthorBrushClientCache.getCodexFilePath().isEmpty()) {
            rx -= 60;
            btnOpenLocalCodex = addStyled(new AuthorUiStyle.StyledButton(rx, btnY, 56, 16,
                    Component.literal("桌面.txt"), AuthorUiStyle.Variant.SECONDARY, () -> {
                        File f = new File(AuthorBrushClientCache.getCodexFilePath());
                        if (f.exists()) Util.getPlatform().openFile(f);
                    }));
            btnOpenLocalCodex.setTooltipLines(List.of(
                    Component.literal("打开电脑桌面实时同步文件").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    Component.literal(AuthorBrushClientCache.getCodexFilePath()).withStyle(ChatFormatting.GRAY)
            ));
        } else {
            btnOpenLocalCodex = null;
        }
        headerRightEdge = rx - 6;

        // Top Mode Nav Strip (3 Clean Player Tabs)
        int tabW = Math.min(78, Math.max(54, (W - 140) / 3));
        int tx = fl + 8;
        int ty = ft + 26;
        addStyled(new AuthorUiStyle.StyledButton(tx, ty, tabW, 16, Component.literal("实录修订"),
                AuthorUiStyle.Variant.TAB, () -> {
                    lastVisualMode = 0;
                    switchMode(0);
                }))
                .setSelected(activeMode == 0)
                .setTooltipLines(List.of(Component.literal("用卡片直接复活生物、复原爆炸坑、把怪物改1血/友军/抹除").withStyle(ChatFormatting.GRAY)));
        tx += tabW + 4;
        addStyled(new AuthorUiStyle.StyledButton(tx, ty, tabW, 16, Component.literal("世界法则"),
                AuthorUiStyle.Variant.TAB, () -> {
                    lastVisualMode = 1;
                    switchMode(1);
                }))
                .setSelected(activeMode == 1)
                .setTooltipLines(List.of(Component.literal("开关死亡不掉落/重力/时间/天气/全局伤害，一键启用奇观法则").withStyle(ChatFormatting.GRAY)));
        tx += tabW + 4;
        addStyled(new AuthorUiStyle.StyledButton(tx, ty, tabW, 16, Component.literal("言出法随"),
                AuthorUiStyle.Variant.TAB, () -> {
                    lastVisualMode = 2;
                    switchMode(2);
                }))
                .setSelected(activeMode == 2)
                .setTooltipLines(List.of(Component.literal("用大白话直接刷万物/飞行无敌/秒怪/传送/改生物与合成").withStyle(ChatFormatting.GRAY)));
        int tabsEnd = tx + tabW;

        if (activeMode == 0) {
            initVisualLogsMode();
        } else if (activeMode == 1) {
            initVisualLawsMode();
        } else if (activeMode == 2) {
            initStoryMode();
        } else {
            initCodexSourceMode(tabsEnd);
        }
    }

    // ==================== MODE 0: 实录修订 (Visual Log Cards) ====================

    private void initVisualLogsMode() {
        int fx = fl + 10;
        int fy = bodyT + 4;
        String[] filterLabels = {"全部", "生物", "死亡复活", "爆炸复原", "伤害/其他"};
        int[] filterWidths = {34, 34, 52, 52, 54};
        for (int i = 0; i < filterLabels.length; i++) {
            final int fIdx = i;
            addStyled(new AuthorUiStyle.StyledButton(fx, fy, filterWidths[i], 16,
                    Component.literal(filterLabels[i]), AuthorUiStyle.Variant.SECONDARY, () -> {
                        logFilter = fIdx;
                        logScroll = 0;
                        rebuildWidgetsForMode();
                    }))
                    .setSelected(logFilter == i);
            fx += filterWidths[i] + 3;
        }

        // Right-side Undo Terrain + Refresh
        int rx = fr - 10;
        rx -= 44;
        addStyled(new AuthorUiStyle.StyledButton(rx, fy, 44, 16, Component.literal("↺刷新"),
                AuthorUiStyle.Variant.SECONDARY, () ->
                        ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.OPEN_TERMINAL, -1, "", ""))))
                .setTooltipLines(List.of(Component.literal("刷新最新世界实录").withStyle(ChatFormatting.GRAY)));

        rx -= 68;
        if (rx > fx + 4) {
            addStyled(new AuthorUiStyle.StyledButton(rx, fy, 64, 16, Component.literal("↶撤回地形"),
                    AuthorUiStyle.Variant.PRIMARY, () ->
                            ModNetwork.sendToServer(new WorldCodexActionPacket(Action.UNDO_TERRAIN, 0, -1, "", ""))))
                    .setTooltipLines(List.of(Component.literal("一键复原周围 16 格内最近被炸坏的地形和死亡生物").withStyle(ChatFormatting.GOLD)));
        }

        logListT = bodyT + 25;
        logListB = bodyB - 4;
    }

    private List<RealityLogEntry.ClientView> getFilteredLogsReversed() {
        List<RealityLogEntry.ClientView> all = AuthorBrushClientCache.getLogEntries();
        List<RealityLogEntry.ClientView> out = new ArrayList<>();
        for (int i = all.size() - 1; i >= 0; i--) {
            var e = all.get(i);
            String cat = e.categoryName();
            boolean match = switch (logFilter) {
                case 1 -> "ENTITY".equals(cat) || "SPAWN".equals(cat);
                case 2 -> "DEATH".equals(cat);
                case 3 -> "EXPLOSION".equals(cat);
                case 4 -> "DAMAGE".equals(cat) || "ITEM".equals(cat) || "ANOMALY".equals(cat) || "TARGET".equals(cat);
                default -> true;
            };
            if (match) out.add(e);
        }
        return out;
    }

    private void renderVisualLogsMode(GuiGraphics g, int mouseX, int mouseY) {
        AuthorUiStyle.Palette p = AuthorUiStyle.palette();
        visualLogHits.clear();

        int cardX = fl + 10;
        int cardR = fr - 10;
        int cardW = cardR - cardX;

        g.fill(cardX, logListT, cardR, logListB, p.panelBg());
        AuthorUiStyle.drawBorder(g, cardX, logListT, cardR, logListB, p.border());

        List<RealityLogEntry.ClientView> items = getFilteredLogsReversed();
        if (items.isEmpty()) {
            g.drawCenteredString(font, "暂无符合条件的实录记录", (cardX + cardR) / 2, logListT + 28, p.text());
            g.drawCenteredString(font, "提示：手持作者之笔【左键】生物可立即收录，或发生死亡/爆炸后回来点按钮修订",
                    (cardX + cardR) / 2, logListT + 44, p.muted());
            return;
        }

        int step = 32;
        int visible = Math.max(1, (logListB - logListT - 6) / step);
        logScroll = Mth.clamp(logScroll, 0, Math.max(0, items.size() - visible));

        int y = logListT + 4;
        for (int idx = logScroll; idx < items.size() && y + 29 <= logListB - 2; idx++) {
            RealityLogEntry.ClientView e = items.get(idx);
            int rowL = cardX + 4;
            int rowR = cardR - (items.size() > visible ? 8 : 4);
            boolean rowHov = mouseX >= rowL && mouseX <= rowR && mouseY >= y && mouseY < y + 29;

            g.fill(rowL, y, rowR, y + 29, rowHov ? p.surfaceHover() : p.surfaceBg());
            AuthorUiStyle.drawBorder(g, rowL, y, rowR, y + 29, rowHov ? p.border() : p.borderSubtle());

            // Category Badge
            String catZh = categoryLabelZh(e.categoryName());
            int catCol = categoryColor(e.categoryName(), p);
            g.fill(rowL + 4, y + 4, rowL + 32, y + 16, (0x2E000000) | (catCol & 0x00FFFFFF));
            AuthorUiStyle.drawBorder(g, rowL + 4, y + 4, rowL + 32, y + 16, catCol);
            g.drawString(font, catZh, rowL + 8, y + 6, catCol, false);

            // Card action buttons on right
            int actRight = rowR - 4;
            int actY = y + 6;
            int actH = 17;
            if (e.locked()) {
                actRight = drawInlineBadge(g, actRight, actY, actH, "已锁定", p.danger(), p);
            } else if (e.redacted()) {
                actRight = drawInlineBadge(g, actRight, actY, actH, "████ 已涂黑修订", p.muted(), p);
            } else {
                switch (e.categoryName()) {
                    case "ENTITY" -> {
                        actRight = addCardBtn(g, mouseX, mouseY, visualLogHits, actRight, actY, 28, actH, "抹除", p.danger(), true,
                                () -> ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.REDACT_LOG, e.id(), "", "")),
                                List.of(Component.literal("直接抹除该实体").withStyle(ChatFormatting.RED)), p);
                        actRight -= 3;
                        // A card is a snapshot. Send only the user's action, never the other fields.
                        boolean isFrozen = e.text().endsWith("frozen=true");
                        actRight = addCardBtn(g, mouseX, mouseY, visualLogHits, actRight, actY, 28, actH, isFrozen ? "解冻" : "定身", p.cyan(), false,
                                () -> ModNetwork.sendToServer(new AuthorBrushActionPacket(
                                        AuthorBrushActionPacket.Action.EDIT_LOG, e.id(),
                                        "frozen=" + !isFrozen, "")),
                                List.of(Component.literal(isFrozen ? "解除该实体时间定身" : "定身该实体 6 秒不动").withStyle(ChatFormatting.AQUA)), p);
                        actRight -= 3;
                        actRight = addCardBtn(g, mouseX, mouseY, visualLogHits, actRight, actY, 28, actH, "友军", p.jade(), false,
                                () -> ModNetwork.sendToServer(new AuthorBrushActionPacket(
                                        AuthorBrushActionPacket.Action.EDIT_LOG, e.id(),
                                        "faction=ALLY", "")),
                                List.of(Component.literal("把该实体改为你的友军护卫").withStyle(ChatFormatting.GREEN)), p);
                        actRight -= 3;
                        actRight = addCardBtn(g, mouseX, mouseY, visualLogHits, actRight, actY, 28, actH, "满血", p.amber(), false,
                                () -> ModNetwork.sendToServer(new AuthorBrushActionPacket(
                                        AuthorBrushActionPacket.Action.EDIT_LOG, e.id(),
                                        "hp=FULL", "")),
                                List.of(Component.literal("把该实体生命直接补满").withStyle(ChatFormatting.GOLD)), p);
                        actRight -= 3;
                        actRight = addCardBtn(g, mouseX, mouseY, visualLogHits, actRight, actY, 26, actH, "1血", p.vermilion(), false,
                                () -> ModNetwork.sendToServer(new AuthorBrushActionPacket(
                                        AuthorBrushActionPacket.Action.EDIT_LOG, e.id(),
                                        "hp=1.0", "")),
                                List.of(Component.literal("无视锁血与减伤，强行将生命改成 1 点").withStyle(ChatFormatting.RED)), p);
                    }
                    case "DEATH" -> actRight = addCardBtn(g, mouseX, mouseY, visualLogHits, actRight, actY, 82, actH,
                            "✦ 改写存活·复活", p.vermilion(), true,
                            () -> ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.REDACT_LOG, e.id(), "", "")),
                            List.of(Component.literal("点击划掉死亡记录，立即原地满血复活！").withStyle(ChatFormatting.GOLD)), p);
                    case "EXPLOSION" -> actRight = addCardBtn(g, mouseX, mouseY, visualLogHits, actRight, actY, 82, actH,
                            "↶ 涂黑复原地形", p.amber(), true,
                            () -> ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.REDACT_LOG, e.id(), "", "")),
                            List.of(Component.literal("涂黑整场爆炸，将被炸毁的方块原样复原！").withStyle(ChatFormatting.GOLD)), p);
                    case "DAMAGE" -> actRight = addCardBtn(g, mouseX, mouseY, visualLogHits, actRight, actY, 62, actH,
                            "↶ 撤销伤害", p.jade(), false,
                            () -> ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.REDACT_LOG, e.id(), "", "")),
                            List.of(Component.literal("回溯此次伤害，为受伤者回血").withStyle(ChatFormatting.GREEN)), p);
                    case "SPAWN" -> {
                        actRight = addCardBtn(g, mouseX, mouseY, visualLogHits, actRight, actY, 28, actH, "抹除", p.danger(), true,
                                () -> ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.REDACT_LOG, e.id(), "", "")),
                                List.of(Component.literal("抹除此次刷出的生物").withStyle(ChatFormatting.RED)), p);
                        actRight -= 3;
                        actRight = addCardBtn(g, mouseX, mouseY, visualLogHits, actRight, actY, 44, actH, "变绵羊", p.jade(), false,
                                () -> ModNetwork.sendToServer(new AuthorBrushActionPacket(
                                        AuthorBrushActionPacket.Action.EDIT_LOG, e.id(), "minecraft:sheep x1", "")),
                                List.of(Component.literal("将这批刷出的生物替换成温顺的绵羊").withStyle(ChatFormatting.GREEN)), p);
                    }
                    case "ANOMALY" -> {
                        boolean flat = e.text().startsWith("[DAYUN_2D_FLATTEN]");
                        if (flat || !(e.text().startsWith("[DAYUN_") || e.text().startsWith("[IMPOSTOR_"))) {
                            actRight = addCardBtn(g, mouseX, mouseY, visualLogHits, actRight, actY, 62, actH,
                                    flat ? "恢复三维" : "撤销异化", p.jade(), false,
                                    () -> ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.REDACT_LOG, e.id(), "", "")),
                                    List.of(Component.literal(flat ? "还原本次降维" : "撤销这条记录对应的异化")), p);
                        } else {
                            actRight = drawInlineBadge(g, actRight, actY, actH, "已记入史册", p.muted(), p);
                        }
                    }
                    case "ITEM", "TARGET" -> actRight = addCardBtn(g, mouseX, mouseY, visualLogHits, actRight, actY, 62, actH,
                            "✕ 涂黑抹除", p.danger(), false,
                            () -> ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.REDACT_LOG, e.id(), "", "")),
                            List.of(Component.literal("涂黑并抹除该实录目标").withStyle(ChatFormatting.GRAY)), p);
                    default -> actRight = drawInlineBadge(g, actRight, actY, actH, "已记入史册", p.muted(), p);
                }
            }

            // Text summary (clipped cleanly before buttons)
            int textX = rowL + 38;
            int maxTextW = Math.max(40, actRight - textX - 8);
            String titleLine = formatFriendlyLogTitle(e);
            String subLine = "[#" + String.format(Locale.ROOT, "%04d", e.id()) + "] " + e.timestamp() + " · " + hintForCategory(e);
            g.drawString(font, font.plainSubstrByWidth(titleLine, maxTextW), textX, y + 5, p.text(), false);
            g.drawString(font, font.plainSubstrByWidth(subLine, maxTextW), textX, y + 17, p.muted(), false);

            if (rowHov && pendingTooltip == null) {
                pendingTooltip = List.of(
                        Component.literal("[" + catZh + " #" + e.id() + "]").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                        Component.literal(e.text()).withStyle(ChatFormatting.WHITE),
                        Component.literal("直接点击右侧按钮即可修改现实").withStyle(ChatFormatting.GRAY)
                );
            }
            y += step;
        }

        // Scrollbar
        if (items.size() > visible) {
            int trackH = Math.max(12, logListB - logListT - 8);
            int sbX = cardR - 4;
            int thumbH = Math.max(10, Math.round(trackH * (visible / (float) items.size())));
            int maxOff = Math.max(1, items.size() - visible);
            int thumbY = logListT + 4 + Math.round((trackH - thumbH) * (logScroll / (float) maxOff));
            g.fill(sbX, logListT + 4, sbX + 2, logListB - 4, p.borderSubtle());
            g.fill(sbX, thumbY, sbX + 2, Math.min(logListB - 4, thumbY + thumbH), p.accent());
        }
    }

    // ==================== MODE 1: 世界法则 (Visual Toggles & Presets) ====================

    private void initVisualLawsMode() {
        // Rendered & hit-tested cleanly inside renderVisualLawsMode via visualLawHits
    }

    private void renderVisualLawsMode(GuiGraphics g, int mouseX, int mouseY) {
        AuthorUiStyle.Palette p = AuthorUiStyle.palette();
        visualLawHits.clear();

        int innerL = fl + 10;
        int innerR = fr - 10;
        int totalW = innerR - innerL;
        int bodyH = bodyB - bodyT;

        int topH = Math.min(126, Math.max(104, (bodyH * 48) / 100));
        int topB = bodyT + topH;
        int halfW = (totalW - 6) / 2;

        // Top-left panel: 6 Visual ON/OFF Switches (2 cols x 3 rows)
        int tlL = innerL, tlR = innerL + halfW;
        g.fill(tlL, bodyT, tlR, topB, p.panelBg());
        AuthorUiStyle.drawBorder(g, tlL, bodyT, tlR, topB, p.border());
        g.drawString(font, "常用世界开关（点一下开/关）", tlL + 6, bodyT + 4, p.accent(), false);

        boolean keepInv = getGameRuleBool("keepInventory", false);
        boolean fallDmg = getGameRuleBool("fallDamage", true);
        boolean fireTick = getGameRuleBool("doFireTick", true);
        boolean mobSpawn = getGameRuleBool("doMobSpawning", true);
        boolean antiGrief = "false".equalsIgnoreCase(getWorldLaw("mod_terrain_grief", "true"));
        boolean antiInfect = "false".equalsIgnoreCase(getWorldLaw("mod_infection_spread", "true"));

        int swW = (halfW - 14) / 2;
        int swH = Math.min(24, Math.max(18, (topH - 22) / 3));
        int sy0 = bodyT + 17;
        drawToggleSwitch(g, mouseX, mouseY, tlL + 5, sy0, swW, swH, "死亡不掉落", keepInv,
                () -> sendGameRuleToggle("keepInventory", !keepInv), p);
        drawToggleSwitch(g, mouseX, mouseY, tlL + 8 + swW, sy0, swW, swH, "摔落伤害", fallDmg,
                () -> sendGameRuleToggle("fallDamage", !fallDmg), p);
        drawToggleSwitch(g, mouseX, mouseY, tlL + 5, sy0 + swH + 3, swW, swH, "火焰蔓延", fireTick,
                () -> sendGameRuleToggle("doFireTick", !fireTick), p);
        drawToggleSwitch(g, mouseX, mouseY, tlL + 8 + swW, sy0 + swH + 3, swW, swH, "自然刷怪", mobSpawn,
                () -> sendGameRuleToggle("doMobSpawning", !mobSpawn), p);
        drawToggleSwitch(g, mouseX, mouseY, tlL + 5, sy0 + (swH + 3) * 2, swW, swH, "禁怪破坏地形", antiGrief,
                () -> sendWorldLawEdit("mod_terrain_grief", antiGrief ? "true" : "false"), p);
        drawToggleSwitch(g, mouseX, mouseY, tlL + 8 + swW, sy0 + (swH + 3) * 2, swW, swH, "阻断模组感染", antiInfect,
                () -> sendWorldLawEdit("mod_infection_spread", antiInfect ? "true" : "false"), p);

        // Top-right panel: 5 Segmented Selector Rows (Gravity, Time, Weather, Damage, AI)
        int trL = tlR + 6, trR = innerR;
        g.fill(trL, bodyT, trR, topB, p.panelBg());
        AuthorUiStyle.drawBorder(g, trL, bodyT, trR, topB, p.border());
        g.drawString(font, "环境与法则调节", trL + 6, bodyT + 4, p.accent(), false);

        int rowStep = Math.min(19, Math.max(16, (topH - 18) / 5));
        int ry = bodyT + 17;
        double grav = parseDoubleSafe(getWorldLaw("global_gravity_scale", "1.0"), 1.0);
        String lockTime = getWorldLaw("lock_time", "NONE");
        String lockWeather = getWorldLaw("lock_weather", "NONE");
        double dmgScale = parseDoubleSafe(getWorldLaw("global_damage_scale", "1.0"), 1.0);
        String aiMode = getWorldLaw("mod_ai_aggression", "NORMAL");

        drawSegmentRow(g, mouseX, mouseY, trL + 6, trR - 6, ry, "重力",
                new String[]{"低0.25", "正常", "高2.2"},
                new boolean[]{grav < 0.6, grav >= 0.6 && grav <= 1.4, grav > 1.4},
                new String[]{"0.25", "1.0", "2.2"}, "global_gravity_scale", p);
        ry += rowStep;
        drawSegmentRow(g, mouseX, mouseY, trL + 6, trR - 6, ry, "时间",
                new String[]{"正常", "锁白天", "锁黑夜"},
                new boolean[]{"NONE".equals(lockTime), "DAY".equals(lockTime), "NIGHT".equals(lockTime)},
                new String[]{"NONE", "DAY", "NIGHT"}, "lock_time", p);
        ry += rowStep;
        drawSegmentRow(g, mouseX, mouseY, trL + 6, trR - 6, ry, "天气",
                new String[]{"正常", "锁晴天", "锁雷暴"},
                new boolean[]{"NONE".equals(lockWeather), "CLEAR".equals(lockWeather), "THUNDER".equals(lockWeather)},
                new String[]{"NONE", "CLEAR", "THUNDER"}, "lock_weather", p);
        ry += rowStep;
        drawSegmentRow(g, mouseX, mouseY, trL + 6, trR - 6, ry, "伤害",
                new String[]{"无伤", "减半", "正常", "翻倍"},
                new boolean[]{dmgScale <= 0.05, dmgScale > 0.05 && dmgScale < 0.9, dmgScale >= 0.9 && dmgScale <= 1.2, dmgScale > 1.2},
                new String[]{"0.0", "0.5", "1.0", "2.0"}, "global_damage_scale", p);
        ry += rowStep;
        drawSegmentRow(g, mouseX, mouseY, trL + 6, trR - 6, ry, "生物AI",
                new String[]{"正常", "和平", "混战"},
                new boolean[]{"NORMAL".equals(aiMode), "PEACEFUL".equals(aiMode), "CHAOS".equals(aiMode)},
                new String[]{"NORMAL", "PEACEFUL", "CHAOS"}, "mod_ai_aggression", p);

        // Bottom Split: Left Presets vs Right Active Rules
        int botT = topB + 5;
        int botB = bodyB - 2;
        presetL = innerL;
        presetR = innerL + halfW;
        presetT = botT + 17;
        presetB = botB - 2;

        g.fill(presetL, botT, presetR, botB, p.panelBg());
        AuthorUiStyle.drawBorder(g, presetL, botT, presetR, botB, p.border());
        g.drawString(font, "一键奇观法则（点击立即生效）", presetL + 6, botT + 4, p.accent(), false);

        int pStep = 19;
        int pVis = Math.max(1, (presetB - presetT) / pStep);
        presetScroll = Mth.clamp(presetScroll, 0, Math.max(0, LAW_PRESETS.size() - pVis));
        int py = presetT;
        for (int i = presetScroll; i < LAW_PRESETS.size() && py + 17 <= presetB; i++) {
            LawPreset lp = LAW_PRESETS.get(i);
            int rightEdge = presetR - 6;
            boolean hov = mouseX >= presetL + 5 && mouseX <= rightEdge && mouseY >= py && mouseY < py + 17;
            g.fill(presetL + 5, py, rightEdge, py + 17, hov ? p.surfaceHover() : p.surfaceBg());
            AuthorUiStyle.drawBorder(g, presetL + 5, py, rightEdge, py + 17, hov ? p.accent() : p.borderSubtle());
            int btnEnd = addCardBtn(g, mouseX, mouseY, visualLawHits, rightEdge - 2, py + 2, 34, 13, "+启用", p.jade(), false, () -> enact(lp), List.of(
                    Component.literal(lp.label()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    Component.literal(lp.hint()).withStyle(ChatFormatting.GRAY)
            ), p);
            g.drawString(font, font.plainSubstrByWidth(lp.label(), Math.max(30, btnEnd - (presetL + 12))),
                    presetL + 9, py + 5, p.text(), false);
            py += pStep;
        }

        // Bottom-right: Active Rules (Causality + Recipes + Drop Overrides)
        activeL = presetR + 6;
        activeR = innerR;
        activeT = botT + 17;
        activeB = botB - 2;
        g.fill(activeL, botT, activeR, botB, p.panelBg());
        AuthorUiStyle.drawBorder(g, activeL, botT, activeR, botB, p.border());

        var actives = activeEntries();

        g.drawString(font, "已生效法则（" + actives.size() + " 条）", activeL + 6, botT + 4, p.accent(), false);
        if (actives.isEmpty()) {
            g.drawString(font, "暂无自定义法则，点左侧【+启用】即可添加", activeL + 8, activeT + 10, p.muted(), false);
        } else {
            int aVis = Math.max(1, (activeB - activeT) / pStep);
            activeRuleScroll = Mth.clamp(activeRuleScroll, 0, Math.max(0, actives.size() - aVis));
            int ay = activeT;
            for (int i = activeRuleScroll; i < actives.size() && ay + 17 <= activeB; i++) {
                ActiveEntry ae = actives.get(i);
                int rEdge = activeR - 6;
                g.fill(activeL + 5, ay, rEdge, ay + 17, p.surfaceBg());
                AuthorUiStyle.drawBorder(g, activeL + 5, ay, rEdge, ay + 17, p.borderSubtle());
                int btnPos = addCardBtn(g, mouseX, mouseY, visualLawHits, rEdge - 2, ay + 2, 22, 13, "删", p.danger(), false,
                        ae.delAct(), List.of(Component.literal("删除此条自定义法则").withStyle(ChatFormatting.RED)), p);
                if (ae.toggleAct() != null) {
                    btnPos -= 3;
                    btnPos = addCardBtn(g, mouseX, mouseY, visualLawHits, btnPos, ay + 2, 26, 13,
                            ae.isEnabled() ? "开" : "关", ae.isEnabled() ? p.jade() : p.muted(), false,
                            ae.toggleAct(), List.of(Component.literal("点击切换启用/暂停").withStyle(ChatFormatting.GRAY)), p);
                }
                g.drawString(font, font.plainSubstrByWidth(ae.title(), Math.max(24, btnPos - (activeL + 12))),
                        activeL + 9, ay + 5, ae.isEnabled() ? p.text() : p.muted(), false);
                ay += pStep;
            }
        }
    }

    private void drawToggleSwitch(GuiGraphics g, int mouseX, int mouseY, int x, int y, int w, int h,
                                  String label, boolean on, Runnable onClick, AuthorUiStyle.Palette p) {
        boolean hov = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        g.fill(x, y, x + w, y + h, on ? (0x24000000 | (p.jade() & 0x00FFFFFF)) : (hov ? p.surfaceHover() : p.surfaceBg()));
        AuthorUiStyle.drawBorder(g, x, y, x + w, y + h, on ? p.jade() : (hov ? p.accent() : p.borderSubtle()));

        String pill = on ? "开" : "关";
        int pw = font.width(pill) + 6;
        int px = x + w - pw - 4;
        int py = y + (h - 11) / 2;
        g.fill(px, py, px + pw, py + 11, on ? p.jade() : p.chromeBg());
        g.drawString(font, pill, px + 3, py + 2, on ? 0xFF0A140C : p.muted(), false);

        g.drawString(font, font.plainSubstrByWidth(label, Math.max(20, px - x - 6)),
                x + 5, y + (h - font.lineHeight) / 2, on ? p.text() : p.muted(), false);

        visualLawHits.add(new ClickHit(x, y, x + w, y + h, onClick,
                List.of(Component.literal(label + "：" + (on ? "已开启" : "已关闭") + "（点击切换）").withStyle(ChatFormatting.GOLD))));
    }

    private void drawSegmentRow(GuiGraphics g, int mouseX, int mouseY, int left, int right, int y,
                                String title, String[] labels, boolean[] activeStates, String[] values,
                                String lawKey, AuthorUiStyle.Palette p) {
        g.drawString(font, title, left + 2, y + 4, p.text(), false);
        int optAreaL = left + 36;
        int count = labels.length;
        int gap = 2;
        int optW = Math.max(22, (right - optAreaL - gap * (count - 1)) / count);
        int ox = optAreaL;
        for (int i = 0; i < count; i++) {
            int ow = (i == count - 1) ? (right - ox) : optW;
            boolean active = activeStates[i];
            boolean hov = mouseX >= ox && mouseX < ox + ow && mouseY >= y + 1 && mouseY < y + 15;
            g.fill(ox, y + 1, ox + ow, y + 15, active ? p.vermilion() : (hov ? p.surfaceHover() : p.surfaceBg()));
            AuthorUiStyle.drawBorder(g, ox, y + 1, ox + ow, y + 15, active ? p.accent() : p.borderSubtle());
            g.drawCenteredString(font, font.plainSubstrByWidth(labels[i], ow - 4), ox + ow / 2, y + 4,
                    active ? p.primaryText() : (hov ? p.text() : p.muted()));
            final String val = values[i];
            visualLawHits.add(new ClickHit(ox, y + 1, ox + ow, y + 15, () -> sendWorldLawEdit(lawKey, val), null));
            ox += ow + gap;
        }
    }

    private void sendWorldLawEdit(String key, String value) {
        ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.EDIT_WORLD_LAW, 0, key, value));
    }

    private void sendGameRuleToggle(String rule, boolean value) {
        ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.EDIT_GAME_RULE, 0, rule, String.valueOf(value)));
    }

    private boolean getGameRuleBool(String name, boolean fallback) {
        for (var e : AuthorBrushClientCache.getGameRules()) {
            if (e.name().equalsIgnoreCase(name)) return Boolean.parseBoolean(e.value());
        }
        return fallback;
    }

    private String getWorldLaw(String key, String fallback) {
        return AuthorBrushClientCache.getWorldLaws().getOrDefault(key, fallback);
    }

    private double parseDoubleSafe(String raw, double fallback) {
        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private int addCardBtn(GuiGraphics g, int mouseX, int mouseY, List<ClickHit> bucket,
                           int rightX, int y, int w, int h, String label, int col, boolean filledPrimary,
                           Runnable onClick, List<Component> tooltip, AuthorUiStyle.Palette p) {
        int x0 = rightX - w;
        boolean hov = mouseX >= x0 && mouseX < rightX && mouseY >= y && mouseY < y + h;
        int bg = filledPrimary ? (hov ? col : ((0xAA000000) | (col & 0x00FFFFFF))) : (hov ? p.surfaceHover() : p.chromeBg());
        g.fill(x0, y, rightX, y + h, bg);
        AuthorUiStyle.drawBorder(g, x0, y, rightX, y + h, hov ? p.accent() : col);
        g.drawCenteredString(font, font.plainSubstrByWidth(label, w - 4), x0 + w / 2, y + (h - font.lineHeight) / 2,
                filledPrimary ? p.primaryText() : col);
        bucket.add(new ClickHit(x0, y, rightX, y + h, onClick, tooltip));
        return x0;
    }

    private int drawInlineBadge(GuiGraphics g, int rightX, int y, int h, String text, int col, AuthorUiStyle.Palette p) {
        int w = font.width(text) + 10;
        int x0 = rightX - w;
        g.fill(x0, y, rightX, y + h, p.chromeBg());
        AuthorUiStyle.drawBorder(g, x0, y, rightX, y + h, p.borderSubtle());
        g.drawCenteredString(font, text, x0 + w / 2, y + (h - font.lineHeight) / 2, col);
        return x0;
    }

    static String categoryLabelZh(String cat) {
        return switch (cat) {
            case "ENTITY" -> "生物";
            case "DEATH" -> "死亡";
            case "EXPLOSION" -> "爆炸";
            case "DAMAGE" -> "伤害";
            case "SPAWN" -> "生成";
            case "ITEM" -> "物品";
            case "TARGET" -> "锁定";
            case "ANOMALY" -> "异常";
            case "LAW_OVERRIDE" -> "拦截";
            default -> "实录";
        };
    }

    private static int categoryColor(String cat, AuthorUiStyle.Palette p) {
        return switch (cat) {
            case "ENTITY", "TARGET" -> p.cyan();
            case "DEATH", "ANOMALY" -> p.vermilion();
            case "EXPLOSION" -> p.amber();
            case "DAMAGE" -> p.danger();
            case "SPAWN" -> p.jade();
            case "ITEM" -> p.accent();
            default -> p.muted();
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

    private static String hintForCategory(RealityLogEntry.ClientView e) {
        if (e.redacted()) return "已涂黑执行过";
        return switch (e.categoryName()) {
            case "ENTITY" -> "可一键改1血 / 满血 / 友军 / 定身 / 抹除";
            case "DEATH" -> "可一键划掉死因原地复活";
            case "EXPLOSION" -> "可一键复原被炸毁的全部方块";
            case "DAMAGE" -> "可一键撤销伤害回血";
            case "SPAWN" -> "可把生成单位变绵羊或抹除";
            default -> "事件实录";
        };
    }

    // ==================== MODE 2: 言出法随 (Natural Language) ====================

    private void initStoryMode() {
        int W = fr - fl;
        boolean showSide = W >= 400;
        int sideW = showSide ? Math.min(152, Math.max(120, W / 4)) : 0;
        storyMainX = fl + 10;
        storyMainW = showSide ? (fr - 18 - sideW - storyMainX) : (fr - 10 - storyMainX);
        storySideX = storyMainX + storyMainW + 8;
        storySideR = fr - 6;

        int boxY = bodyT + 18;
        int prevBot = bodyB - 25;
        int avail = Math.max(60, prevBot - boxY);
        int bodyH = bodyB - bodyT;
        int minPrevH = bodyH < 170 ? 24 : 38;
        int stripH = (avail - minPrevH - 6 >= 42 + 34) ? 42
                : ((avail - minPrevH - 6 >= 28 + 28) ? 28 : 14);
        int prevH = bodyH < 170
                ? Math.max(24, Math.min(36, (avail - stripH - 6) / 3))
                : Math.max(38, Math.min(54, (avail - stripH - 6) / 3));
        int boxH = Math.max(28, avail - stripH - prevH - 6);
        phraseStripY = boxY + boxH + 3;
        phraseStripBottomY = Math.min(prevBot - prevH - 3, phraseStripY + stripH);

        String prevText = storyBox != null ? storyBox.getValue() : storyDraft;
        storyBox = new AuthorUiStyle.CodexTextArea(font, storyMainX, boxY, storyMainW, boxH,
                Component.literal("直接写中国话就行：给我64个钻石 / 让我飞行 / 秒杀周围怪物 / 僵尸变友军"),
                Component.literal("言出法随稿纸"));
        storyBox.setCharacterLimit(1000);
        storyBox.setValue(prevText);
        storyBox.setValueListener(val -> {
            storyDraft = val;
            compiledPreview = StoryScriptCompiler.compile(val);
        });
        addRenderableWidget(storyBox);
        compiledPreview = StoryScriptCompiler.compile(prevText);

        addStyled(new AuthorUiStyle.StyledButton(storyMainX, bodyB - 21, 84, 17,
                Component.literal("校对 / 候晓"), AuthorUiStyle.Variant.PRIMARY, this::castStory))
                .setTooltipLines(List.of(Component.literal("校对愿望或管理院落候晓 (Ctrl + Enter)").withStyle(ChatFormatting.GOLD)));
        addStyled(new AuthorUiStyle.StyledButton(storyMainX + 88, bodyB - 21, 66, 17,
                Component.literal("清空稿纸"), AuthorUiStyle.Variant.DANGER, () -> {
                    storyDraft = "";
                    if (storyBox != null) {
                        storyBox.setValue("");
                        compiledPreview = List.of();
                    }
                }));

        storyTplTop = bodyT + 20;
        storyTplBot = bodyB - 4;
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

    private void renderStoryMode(GuiGraphics g, int mouseX, int mouseY) {
        AuthorUiStyle.Palette p = AuthorUiStyle.palette();
        int W = fr - fl;
        boolean showSide = W >= 400;

        g.fill(storyMainX - 4, bodyT, storyMainX + storyMainW + 4, bodyB, p.panelBg());
        AuthorUiStyle.drawBorder(g, storyMainX - 4, bodyT, storyMainX + storyMainW + 4, bodyB, p.border());

        g.drawString(font, "言出法随 · 校对后落笔", storyMainX, bodyT + 5, p.accent(), false);
        String beatCnt = compiledPreview.size() + " 幕";
        g.drawString(font, beatCnt, storyMainX + storyMainW - font.width(beatCnt), bodyT + 5, p.muted(), false);

        int cx = storyMainX, cy = phraseStripY;
        for (PhraseChip chip : STORY_PHRASE_CHIPS) {
            int cw = font.width(chip.label()) + 8;
            if (cx + cw > storyMainX + storyMainW) {
                cx = storyMainX;
                cy += 14;
                if (cy + 12 > phraseStripBottomY) break;
            }
            boolean hov = mouseX >= cx && mouseX <= cx + cw && mouseY >= cy && mouseY < cy + 12;
            g.fill(cx, cy, cx + cw, cy + 12, hov ? p.surfaceHover() : p.surfaceBg());
            AuthorUiStyle.drawBorder(g, cx, cy, cx + cw, cy + 12, hov ? p.accent() : p.borderSubtle());
            g.drawString(font, chip.label(), cx + 4, cy + 2, hov ? p.accent() : p.text(), false);
            cx += cw + 3;
        }

        int prevTop = phraseStripBottomY + 3;
        int prevBot = Math.max(prevTop + 12, bodyB - 25);
        g.fill(storyMainX, prevTop, storyMainX + storyMainW, prevBot, p.chromeBg());
        AuthorUiStyle.drawBorder(g, storyMainX, prevTop, storyMainX + storyMainW, prevBot, p.border());
        String previewTitle = "绿字表示语法通过，生效条件由服务器检查";
        if (font.width(previewTitle) > storyMainW - 10) previewTitle = "绿字表示语法通过";
        g.drawString(font, previewTitle, storyMainX + 5, prevTop + 4, p.text(), false);

        int py = prevTop + 15;
        boolean hasNarrationOnly = false;
        for (int i = 0; i < compiledPreview.size() && py + 10 <= prevBot - 2; i++) {
            var beat = compiledPreview.get(i);
            if (!beat.understood()) hasNarrationOnly = true;
            g.drawString(font, font.plainSubstrByWidth(beat.previewSummary(), storyMainW - 12),
                    storyMainX + 5, py, beat.understood() ? p.jade() : p.muted(), false);
            py += 10;
        }
        if ((compiledPreview.isEmpty() || hasNarrationOnly) && py + 10 <= prevBot - 2) {
            g.drawString(font, font.plainSubstrByWidth(
                    "试试点击上方词条或右侧模板：给我64个钻石 / 让我飞行 / 秒杀周围怪物", storyMainW - 12),
                    storyMainX + 5, py, p.muted(), false);
        }

        if (!showSide) return;

        g.fill(storySideX, bodyT, storySideR, bodyB, p.panelBg());
        AuthorUiStyle.drawBorder(g, storySideX, bodyT, storySideR, bodyB, p.border());
        g.drawString(font, "经典许愿模板（点击填入）", storySideX + 6, bodyT + 5, p.accent(), false);

        int tpls = StoryScriptCompiler.TEMPLATES.size();
        int rowStep = 19;
        int vis = Math.max(1, (storyTplBot - storyTplTop) / rowStep);
        storyTemplateScroll = Math.min(storyTemplateScroll, Math.max(0, tpls - vis));

        int ty = storyTplTop;
        int cardW = (storySideR - storySideX) - 10;
        for (int i = storyTemplateScroll; i < tpls && ty + 17 <= storyTplBot; i++) {
            var tpl = StoryScriptCompiler.TEMPLATES.get(i);
            boolean hov = mouseX >= storySideX + 5 && mouseX <= storySideX + 5 + cardW && mouseY >= ty && mouseY < ty + 17;
            g.fill(storySideX + 5, ty, storySideX + 5 + cardW, ty + 17, hov ? p.surfaceHover() : p.surfaceBg());
            AuthorUiStyle.drawBorder(g, storySideX + 5, ty, storySideX + 5 + cardW, ty + 17, hov ? p.accent() : p.borderSubtle());
            g.drawString(font, (i + 1) + ".", storySideX + 9, ty + 5, p.accent(), false);
            g.drawString(font, font.plainSubstrByWidth(tpl.title(), cardW - 22),
                    storySideX + 21, ty + 5, hov ? p.text() : p.muted(), false);
            if (hov) {
                pendingTooltip = List.of(
                        Component.literal(tpl.title() + " (点击填入)").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                        Component.literal("「" + tpl.script() + "」").withStyle(ChatFormatting.WHITE)
                );
            }
            ty += rowStep;
        }
    }

    // ==================== MODE 3: 源码视图 (6-Chapter World Codex) ====================

    private void initCodexSourceMode(int tabsEnd) {
        int W = fr - fl;
        if (fr - tabsEnd >= 106) {
            int sw = Math.min(156, Math.max(92, fr - tabsEnd - 14));
            int sx = fr - 8 - sw;
            int sy = ft + 27;
            searchClearX = sx + sw - 11;
            searchClearY = sy;
            searchBox = new EditBox(font, sx + 13, sy + 3, sw - 25, 11, Component.literal("搜词条"));
            searchBox.setBordered(false);
            searchBox.setMaxLength(64);
            searchBox.setTextColor(AuthorUiStyle.palette().text());
            searchBox.setValue(searchQuery);
            searchBox.setResponder(val -> {
                searchQuery = val;
                recomputeSearchMatches(true);
            });
            addRenderableWidget(searchBox);
        }

        int leftW = W >= 460 ? 104 : 88;
        int leftX = fl + 6;
        int chapTop = bodyT + 15;
        int toolAreaH = 50;
        int availChapH = Math.max(82, (bodyB - toolAreaH - 4) - chapTop);
        int gap = 2;
        int rowH = Math.min(18, Math.max(12, (availChapH - 5 * gap) / 6));

        for (int i = 0; i < WorldCodexEngine.CHAPTER_COUNT; i++) {
            final int ch = i;
            var btn = addStyled(new AuthorUiStyle.StyledButton(
                    leftX + 4, chapTop + i * (rowH + gap), leftW - 8, rowH,
                    Component.literal(SHORT_CH_NAMES[i]), AuthorUiStyle.Variant.CHAPTER, () -> switchChapter(ch)))
                    .setSelected(activeChapter == i)
                    .setDirtyDot(isChapterDirty(i))
                    .setTooltipLines(List.of(
                            Component.literal(WorldCodexEngine.CHAPTER_TITLES[i]).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                            Component.literal(CHAPTER_TOOLTIPS[i]).withStyle(ChatFormatting.GRAY)
                    ));
            chapterButtons[i] = btn;
        }

        int toolGridY = Math.max(chapTop + 6 * (rowH + gap) + 12, bodyB - 37);
        int bw = (leftW - 8 - 3) / 2;
        int bw2 = (leftW - 8 - 3) - bw;
        addStyled(new AuthorUiStyle.StyledButton(leftX + 4, toolGridY, bw, 16, Component.literal("↶撤法典"),
                AuthorUiStyle.Variant.SECONDARY, () -> {
                    saveCurrentBoxToWorking();
                    ModNetwork.sendToServer(new WorldCodexActionPacket(
                            Action.UNDO_CODEX, activeChapter, AuthorBrushClientCache.getInspectedEntityId(), "", ""));
                }));
        addStyled(new AuthorUiStyle.StyledButton(leftX + 4 + bw + 3, toolGridY, bw2, 16, Component.literal("↺撤地形"),
                AuthorUiStyle.Variant.SECONDARY, () ->
                        ModNetwork.sendToServer(new WorldCodexActionPacket(Action.UNDO_TERRAIN, activeChapter, -1, "", ""))));
        addStyled(new AuthorUiStyle.StyledButton(leftX + 4, toolGridY + 18, bw, 16, Component.literal("◎扫准心"),
                AuthorUiStyle.Variant.SECONDARY, () ->
                        ModNetwork.sendToServer(new WorldCodexActionPacket(Action.REQUEST_INSPECT_AIMED, activeChapter, -1, "", ""))));
        addStyled(new AuthorUiStyle.StyledButton(leftX + 4 + bw + 3, toolGridY + 18, bw2, 16, Component.literal("⚑存书签"),
                AuthorUiStyle.Variant.SECONDARY, () ->
                        ModNetwork.sendToServer(new WorldCodexActionPacket(
                                Action.CREATE_BOOKMARK, activeChapter, -1, "书签@" + (System.currentTimeMillis() / 1000 % 1000), ""))));

        boolean showRight = W >= 445;
        rightPanelW = showRight ? Math.min(140, Math.max(116, W / 4)) : 0;
        rightPanelX = fr - 6 - rightPanelW;

        if (showRight) {
            int subW = (rightPanelW - 11) / 2;
            int subW2 = (rightPanelW - 11) - subW;
            int bmCount = AuthorBrushClientCache.getBookmarks().size() + AuthorBrushClientCache.getClipboardFiles().size();
            addStyled(new AuthorUiStyle.StyledButton(rightPanelX + 4, bodyT + 4, subW, 15,
                    Component.literal("词条"), AuthorUiStyle.Variant.TAB, () -> {
                        rightSubTab = 0;
                        rightScrollOffset = 0;
                        rebuildWidgetsForMode();
                    })).setSelected(rightSubTab == 0);
            addStyled(new AuthorUiStyle.StyledButton(rightPanelX + 4 + subW + 3, bodyT + 4, subW2, 15,
                    Component.literal("书签(" + bmCount + ")"), AuthorUiStyle.Variant.TAB, () -> {
                        rightSubTab = 1;
                        rightScrollOffset = 0;
                        rebuildWidgetsForMode();
                    })).setSelected(rightSubTab == 1);

            rightListT = bodyT + 23;
            rightListB = rightSubTab == 1 ? (bodyB - 24) : (bodyB - 4);
            if (rightSubTab == 1) {
                int halfR = (rightPanelW - 11) / 2;
                int halfR2 = (rightPanelW - 11) - halfR;
                addStyled(new AuthorUiStyle.StyledButton(rightPanelX + 4, bodyB - 20, halfR, 16,
                        Component.literal("导副手"), AuthorUiStyle.Variant.SECONDARY, () ->
                                ModNetwork.sendToServer(new WorldCodexActionPacket(
                                        Action.EXPORT_CLIPBOARD, activeChapter, -1, "OFFHAND_ITEM", "offhand_export"))));
                addStyled(new AuthorUiStyle.StyledButton(rightPanelX + 4 + halfR + 3, bodyB - 20, halfR2, 16,
                        Component.literal("导规则"), AuthorUiStyle.Variant.SECONDARY, () ->
                                ModNetwork.sendToServer(new WorldCodexActionPacket(
                                        Action.EXPORT_CLIPBOARD, activeChapter, -1, "RULES_AND_ECONOMY", "codex_bundle"))));
            }
        }

        int centerX = leftX + leftW + 6;
        int centerR = showRight ? (rightPanelX - 6) : (fr - 6);
        int centerW = Math.max(140, centerR - centerX);

        btnRevertChapter = addStyled(new AuthorUiStyle.StyledButton(centerR - 34, bodyT + 3, 29, 13,
                Component.literal("还原"), AuthorUiStyle.Variant.SECONDARY, () -> {
                    workingChapters[activeChapter] = baselineChapters[activeChapter] != null ? baselineChapters[activeChapter] : "";
                    if (codexBox != null) codexBox.setValue(workingChapters[activeChapter]);
                    updateDirtyVisuals();
                }));
        btnRevertChapter.visible = isChapterDirty(activeChapter);

        boolean hasSearchNav = !searchQuery.isBlank();
        int boxY = bodyT + 21 + (hasSearchNav ? 16 : 0);
        int boxH = Math.max(48, (bodyB - 25) - boxY);

        matchPrevX = centerR - 36;
        matchPrevY = bodyT + 21;
        matchNextX = centerR - 20;
        matchNextY = bodyT + 21;

        String txt = workingChapters[activeChapter] != null ? workingChapters[activeChapter] : "";
        codexBox = new AuthorUiStyle.CodexTextArea(font, centerX + 4, boxY, centerW - 8, boxH,
                Component.literal("直接修改法典源码，按 Ctrl+S 或点「✦ 落笔生效」"),
                Component.literal(WorldCodexEngine.CHAPTER_TITLES[activeChapter]));
        codexBox.setCharacterLimit(28000);
        codexBox.setValue(txt);
        codexBox.setValueListener(val -> {
            workingChapters[activeChapter] = val;
            liveValidation = WorldCodexEngine.validateChapterText(activeChapter, val);
            recomputeSearchMatches(false);
            updateDirtyVisuals();
        });
        addRenderableWidget(codexBox);
        liveValidation = WorldCodexEngine.validateChapterText(activeChapter, txt);
        recomputeSearchMatches(false);

        int actY = bodyB - 21;
        btnApplyCodex = addStyled(new AuthorUiStyle.StyledButton(centerX + 4, actY, 76, 17,
                Component.literal("✦ 落笔生效"), AuthorUiStyle.Variant.PRIMARY, this::applyCurrentChapter))
                .setPulseHighlight(isChapterDirty(activeChapter))
                .setTooltipLines(List.of(Component.literal("将源码改动实时编译写入世界规则 (Ctrl + S)").withStyle(ChatFormatting.GREEN)));

        addStyled(new AuthorUiStyle.StyledButton(centerX + 84, actY, 48, 17,
                Component.literal("↺ 刷新"), AuthorUiStyle.Variant.SECONDARY, () ->
                        ModNetwork.sendToServer(new WorldCodexActionPacket(
                                Action.REFRESH_CODEX, activeChapter, AuthorBrushClientCache.getInspectedEntityId(), "", ""))));

        statusPillX = centerX + 136;
        statusPillY = actY;
        statusPillW = Math.max(0, centerR - 4 - statusPillX);
        statusPillH = 17;
    }

    private void renderCodexSourceMode(GuiGraphics g, int mouseX, int mouseY) {
        AuthorUiStyle.Palette p = AuthorUiStyle.palette();
        int W = fr - fl;
        int leftW = W >= 460 ? 104 : 88;
        int leftX = fl + 6;
        boolean showRight = rightPanelW > 0;

        if (searchBox != null) {
            int sx = searchBox.getX() - 13;
            int sy = searchBox.getY() - 3;
            int sw = searchBox.getWidth() + 25;
            g.fill(sx, sy, sx + sw, sy + 14, p.editorBg());
            AuthorUiStyle.drawBorder(g, sx, sy, sx + sw, sy + 14, searchBox.isFocused() ? p.accent() : p.border());
            g.drawString(font, "⌕", sx + 4, sy + 3, searchBox.isFocused() ? p.accent() : p.muted(), false);
            if (!searchBox.isFocused() && searchQuery.isEmpty()) {
                g.drawString(font, font.plainSubstrByWidth("搜词条/规则...", searchBox.getWidth()),
                        searchBox.getX(), searchBox.getY(), p.muted(), false);
            }
            if (!searchQuery.isEmpty()) {
                boolean hovClr = mouseX >= searchClearX && mouseX <= searchClearX + 10 && mouseY >= searchClearY && mouseY <= searchClearY + 14;
                g.drawString(font, "×", searchClearX + 2, sy + 3, hovClr ? p.danger() : p.muted(), false);
            }
        }

        g.fill(leftX, bodyT, leftX + leftW, bodyB, p.panelBg());
        AuthorUiStyle.drawBorder(g, leftX, bodyT, leftX + leftW, bodyB, p.border());
        g.drawString(font, "章节目录", leftX + 5, bodyT + 4, p.muted(), false);

        int chapTop = bodyT + 15;
        int toolAreaH = 50;
        int availChapH = Math.max(82, (bodyB - toolAreaH - 4) - chapTop);
        int rowH = Math.min(18, Math.max(12, (availChapH - 10) / 6));
        int toolGridY = Math.max(chapTop + 6 * (rowH + 2) + 12, bodyB - 37);
        g.fill(leftX + 4, toolGridY - 12, leftX + leftW - 4, toolGridY - 11, p.borderSubtle());
        g.drawString(font, "快捷笔法", leftX + 5, toolGridY - 10, p.muted(), false);

        int centerX = leftX + leftW + 6;
        int centerR = showRight ? (rightPanelX - 6) : (fr - 6);
        int centerW = Math.max(140, centerR - centerX);
        g.fill(centerX, bodyT, centerR, bodyB, p.panelBg());
        AuthorUiStyle.drawBorder(g, centerX, bodyT, centerR, bodyB, p.border());

        g.fill(centerX + 1, bodyT + 1, centerR - 1, bodyT + 19, p.chromeBg());
        g.fill(centerX + 1, bodyT + 19, centerR - 1, bodyT + 20, p.borderSubtle());

        String title = WorldCodexEngine.CHAPTER_TITLES[activeChapter];
        String targetInfo = "";
        if (activeChapter == 1 && !AuthorBrushClientCache.getInspectedEntityName().isEmpty()) {
            targetInfo = " · 锁定[" + AuthorBrushClientCache.getInspectedEntityName() + "]";
        } else if (activeChapter == 2 && !AuthorBrushClientCache.getCodexBlockSummary().isEmpty()) {
            targetInfo = " · 方块[" + AuthorBrushClientCache.getCodexBlockSummary() + "]";
        }

        boolean dirty = isChapterDirty(activeChapter);
        String stateTxt = dirty ? "● 未落笔" : "✓ 已同步";
        int stateReserve = dirty ? (font.width(stateTxt) + 42) : (font.width(stateTxt) + 12);
        g.drawString(font, font.plainSubstrByWidth(title + targetInfo, Math.max(60, centerW - stateReserve - 8)),
                centerX + 6, bodyT + 6, p.accent(), false);
        int stateX = centerR - (dirty ? 38 : 6) - font.width(stateTxt);
        g.drawString(font, stateTxt, stateX, bodyT + 6, dirty ? p.amber() : p.jade(), false);

        if (!searchQuery.isBlank()) {
            int navY = bodyT + 21;
            g.fill(centerX + 4, navY, centerR - 4, navY + 14, p.surfaceBg());
            AuthorUiStyle.drawBorder(g, centerX + 4, navY, centerR - 4, navY + 14, p.borderSubtle());
            String navMsg = matchedLines.isEmpty() ? ("未匹配到「" + searchQuery.trim() + "」")
                    : String.format(Locale.ROOT, "第%d/%d处 (L%d)", matchCursor + 1, matchedLines.size(), matchedLines.get(matchCursor) + 1);
            g.drawString(font, font.plainSubstrByWidth(navMsg, Math.max(40, centerW - 52)),
                    centerX + 8, navY + 3, matchedLines.isEmpty() ? p.danger() : p.cyan(), false);
            g.fill(matchPrevX, matchPrevY + 1, matchPrevX + 14, matchPrevY + 13, p.chromeBg());
            AuthorUiStyle.drawBorder(g, matchPrevX, matchPrevY + 1, matchPrevX + 14, matchPrevY + 13, p.border());
            g.drawString(font, "▲", matchPrevX + 3, matchPrevY + 3, p.text(), false);
            g.fill(matchNextX, matchNextY + 1, matchNextX + 14, matchNextY + 13, p.chromeBg());
            AuthorUiStyle.drawBorder(g, matchNextX, matchNextY + 1, matchNextX + 14, matchNextY + 13, p.border());
            g.drawString(font, "▼", matchNextX + 3, matchNextY + 3, p.text(), false);
        }

        if (statusPillW >= 40) {
            String valTxt = liveValidation.unknownLines() == 0
                    ? ("✓ " + liveValidation.validRules() + " 条规则就绪")
                    : ("⚠ 有效 " + liveValidation.validRules() + " · " + String.join(", ", liveValidation.hints()));
            String srvFb = AuthorBrushClientCache.getCodexStatusFeedback();
            String combined = srvFb.isEmpty() ? valTxt : (srvFb + " ｜ " + valTxt);
            int stCol = liveValidation.unknownLines() > 0 ? p.amber() : p.jade();
            g.fill(statusPillX, statusPillY, statusPillX + statusPillW, statusPillY + statusPillH, p.surfaceBg());
            AuthorUiStyle.drawBorder(g, statusPillX, statusPillY, statusPillX + statusPillW, statusPillY + statusPillH, p.borderSubtle());
            g.drawString(font, font.plainSubstrByWidth(combined, statusPillW - 10), statusPillX + 5, statusPillY + 5, stCol, false);
        }

        if (!showRight) return;
        g.fill(rightPanelX, bodyT, rightPanelX + rightPanelW, bodyB, p.panelBg());
        AuthorUiStyle.drawBorder(g, rightPanelX, bodyT, rightPanelX + rightPanelW, bodyB, p.border());

        int rowStep = 19;
        int visibleRows = Math.max(1, (rightListB - rightListT) / rowStep);
        int rx = rightPanelX + 4;
        int rw = rightPanelW - 8;

        if (rightSubTab == 0) {
            var snippets = WorldCodexEngine.getSnippetsForChapter(activeChapter);
            rightScrollOffset = Math.min(rightScrollOffset, Math.max(0, snippets.size() - visibleRows));
            int sy = rightListT;
            for (int i = rightScrollOffset; i < snippets.size() && sy + 17 <= rightListB; i++) {
                var sn = snippets.get(i);
                boolean hov = mouseX >= rx && mouseX <= rx + rw && mouseY >= sy && mouseY < sy + 17;
                g.fill(rx, sy, rx + rw, sy + 17, hov ? p.surfaceHover() : p.surfaceBg());
                AuthorUiStyle.drawBorder(g, rx, sy, rx + rw, sy + 17, hov ? p.accent() : p.borderSubtle());
                g.drawString(font, "+", rx + 4, sy + 5, p.accent(), false);
                g.drawString(font, font.plainSubstrByWidth(sn.label(), rw - 16), rx + 12, sy + 5, hov ? p.text() : p.muted(), false);
                if (hov) {
                    pendingTooltip = List.of(
                            Component.literal(sn.label()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                            Component.literal(sn.line()).withStyle(ChatFormatting.GREEN),
                            Component.literal(sn.tooltip()).withStyle(ChatFormatting.GRAY)
                    );
                }
                sy += rowStep;
            }
        } else {
            var bms = AuthorBrushClientCache.getBookmarks();
            var clips = AuthorBrushClientCache.getClipboardFiles();
            int total = bms.size() + clips.size();
            rightScrollOffset = Math.min(rightScrollOffset, Math.max(0, total - visibleRows));
            int iy = rightListT;
            for (int idx = rightScrollOffset; idx < total && iy + 17 <= rightListB; idx++) {
                boolean isBm = idx < bms.size();
                boolean hov = mouseX >= rx && mouseX <= rx + rw && mouseY >= iy && mouseY < iy + 17;
                g.fill(rx, iy, rx + rw, iy + 17, hov ? p.surfaceHover() : p.surfaceBg());
                AuthorUiStyle.drawBorder(g, rx, iy, rx + rw, iy + 17, hov ? p.accent() : p.borderSubtle());
                if (isBm) {
                    var bm = bms.get(idx);
                    boolean delHov = hov && mouseX >= rx + rw - 16;
                    g.drawString(font, "⚑", rx + 4, iy + 5, p.amber(), false);
                    g.drawString(font, font.plainSubstrByWidth(bm.name(), Math.max(20, rw - 32)), rx + 13, iy + 5, p.text(), false);
                    g.fill(rx + rw - 15, iy + 2, rx + rw - 2, iy + 15, delHov ? p.danger() : p.surfaceBg());
                    g.drawString(font, "×", rx + rw - 11, iy + 5, delHov ? 0xFFFFFFFF : p.danger(), false);
                } else {
                    String file = clips.get(idx - bms.size());
                    g.drawString(font, "✦", rx + 4, iy + 5, p.jade(), false);
                    g.drawString(font, font.plainSubstrByWidth(file, rw - 16), rx + 13, iy + 5, p.text(), false);
                }
                iy += rowStep;
            }
        }
    }

    void applyCurrentChapter() {
        saveCurrentBoxToWorking();
        String prev = baselineChapters[activeChapter] != null ? baselineChapters[activeChapter] : "";
        String cur = workingChapters[activeChapter] != null ? workingChapters[activeChapter] : "";
        if (reading) submittedChapters[activeChapter]=cur;
        ModNetwork.sendToServer(new WorldCodexActionPacket(
                Action.APPLY_CHAPTER, activeChapter, AuthorBrushClientCache.getInspectedEntityId(), prev, cur));
    }

    private void updateDirtyVisuals() {
        boolean dirty = isChapterDirty(activeChapter);
        if (btnApplyCodex != null) btnApplyCodex.setPulseHighlight(dirty);
        if (btnRevertChapter != null) btnRevertChapter.visible = dirty;
        if (chapterButtons[activeChapter] != null) chapterButtons[activeChapter].setDirtyDot(dirty);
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
        if (activeMode == 3 && searchBox != null && codexBox != null) {
            int expectedY = bodyT + 21 + (!q.isEmpty() ? 16 : 0);
            if (codexBox.getY() != expectedY) {
                codexBox.setY(expectedY);
                codexBox.setHeight(Math.max(48, (bodyB - 25) - expectedY));
            }
        }
    }

    private void stepSearchMatch(int delta) {
        if (matchedLines.isEmpty() || codexBox == null) return;
        matchCursor = Math.floorMod(matchCursor + delta, matchedLines.size());
        codexBox.scrollToLine(matchedLines.get(matchCursor), font.lineHeight);
    }

    private void saveCurrentBoxToWorking() {
        if (codexBox != null && activeMode == 3) {
            workingChapters[activeChapter] = codexBox.getValue();
        }
        if (storyBox != null && activeMode == 2) {
            storyDraft = storyBox.getValue();
        }
    }

    private void switchMode(int mode) {
        saveCurrentBoxToWorking();
        this.activeMode = mode;
        rebuildWidgetsForMode();
    }

    private void switchChapter(int ch) {
        saveCurrentBoxToWorking();
        this.activeChapter = ch;
        this.rightScrollOffset = 0;
        rebuildWidgetsForMode();
    }

    // ==================== MAIN RENDER & INPUT ====================

    // The background was already drawn before the paper, before Screen.render dispatches widgets.
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt) {}

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (reading) {
            folio.draw(g,width,height,mouseX,mouseY);
            if(!folio.page.closing()) super.render(g,mouseX,mouseY,partialTick);
            folio.finish(g,width);
            return;
        }
        super.renderBackground(g, mouseX, mouseY, partialTick);
        pendingTooltip = null;
        AuthorUiStyle.Palette p = AuthorUiStyle.palette();
        long now = System.currentTimeMillis();

        g.fill(fl, ft, fr, fb, p.shellBg());
        AuthorUiStyle.drawBorder(g, fl, ft, fr, fb, p.border());
        AuthorUiStyle.drawCornerAccents(g, fl, ft, fr, fb, 10, p.accent());

        // Top Header Chrome
        g.fill(fl + 1, ft + 1, fr - 1, ft + 24, p.chromeBg());
        g.fill(fl + 1, ft + 24, fr - 1, ft + 25, p.border());
        AuthorUiStyle.drawSeal(g, font, fl + 8, ft + 5, "笔", p);

        int W = fr - fl;
        String title = W >= 430 ? "作者之笔  ·  Tab 返回书页" : "Tab 返回";
        g.drawString(font, title, fl + 26, ft + 8, p.accent(), false);
        int cursorX = fl + 30 + font.width(title);

        if (headerRightEdge - cursorX > 130) {
            int tension = AuthorBrushClientCache.getTension();
            int cd = AuthorBrushClientCache.getCooldownSeconds();
            String tensionTxt = cd > 0
                    ? String.format(Locale.ROOT, "冷却 %ds", cd)
                    : String.format(Locale.ROOT, "张力 %d", tension);
            int tTextW = font.width(tensionTxt);
            int gaugeW = 36;
            int gx = headerRightEdge - gaugeW - tTextW - 6;
            if (gx > cursorX + 6) {
                int fillCol = (cd > 0 || tension >= 75) ? p.vermilion() : (tension >= 45 ? p.amber() : p.jade());
                AuthorUiStyle.drawProgressBar(g, gx, ft + 9, gaugeW, 6, tension / 100.0f, fillCol, p.surfaceBg(), p.border());
                g.drawString(font, tensionTxt, gx + gaugeW + 4, ft + 8,
                        (cd > 0 || tension >= 75) ? p.vermilion() : p.muted(), false);
            }
        }

        // Nav Strip Chrome
        g.fill(fl + 1, ft + 25, fr - 1, ft + 44, p.panelBg());
        g.fill(fl + 1, ft + 44, fr - 1, ft + 45, p.borderSubtle());

        switch (activeMode) {
            case 0 -> renderVisualLogsMode(g, mouseX, mouseY);
            case 1 -> renderVisualLawsMode(g, mouseX, mouseY);
            case 2 -> renderStoryMode(g, mouseX, mouseY);
            default -> renderCodexSourceMode(g, mouseX, mouseY);
        }

        // Bottom Global Status Footer
        g.fill(fl + 1, fb - 16, fr - 1, fb - 1, p.chromeBg());
        g.fill(fl + 1, fb - 17, fr - 1, fb - 16, p.border());
        String footerLeft = switch (activeMode) {
            case 0 -> "左键点生物可收录入志 · 在此直接点右侧按钮复活/复原/改血量 · ESC 关闭";
            case 1 -> "点击上方开关或右侧调节即可改写全服规则 · 点右上角【</>源码】可看完整文本";
            case 2 -> "直接写中国话（给我64个钻石/让我飞行/秒杀周围怪）· Ctrl+Enter 执行 · ESC 关闭";
            default -> "源码模式：Ctrl+S 落笔生效 · ESC 关闭";
        };
        g.drawString(font, font.plainSubstrByWidth(footerLeft, Math.max(60, W - 16)), fl + 8, fb - 12, p.muted(), false);

        super.render(g, mouseX, mouseY, partialTick);

        for (AuthorUiStyle.StyledButton sb : styledButtons) {
            List<Component> tip = sb.getTooltipIfHovered(mouseX, mouseY);
            if (tip != null && !tip.isEmpty()) {
                pendingTooltip = tip;
                break;
            }
        }
        if (pendingTooltip == null) {
            List<ClickHit> activeHits = activeMode == 0 ? visualLogHits : (activeMode == 1 ? visualLawHits : List.of());
            for (ClickHit ch : activeHits) {
                if (ch.tooltip() != null && mouseX >= ch.x0() && mouseX < ch.x1() && mouseY >= ch.y0() && mouseY < ch.y1()) {
                    pendingTooltip = ch.tooltip();
                    break;
                }
            }
        }
        if (pendingTooltip != null && !pendingTooltip.isEmpty()) {
            g.renderComponentTooltip(font, pendingTooltip, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (reading) {
            if (folio.press(mouseX,mouseY,button)) return true;
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0) return false;

        if (activeMode == 0) {
            for (ClickHit ch : visualLogHits) {
                if (mouseX >= ch.x0() && mouseX < ch.x1() && mouseY >= ch.y0() && mouseY < ch.y1()) {
                    ch.action().run();
                    return true;
                }
            }
        } else if (activeMode == 1) {
            for (ClickHit ch : visualLawHits) {
                if (mouseX >= ch.x0() && mouseX < ch.x1() && mouseY >= ch.y0() && mouseY < ch.y1()) {
                    ch.action().run();
                    return true;
                }
            }
        } else if (activeMode == 2) {
            int cx = storyMainX, cy = phraseStripY;
            for (PhraseChip chip : STORY_PHRASE_CHIPS) {
                int cw = font.width(chip.label()) + 8;
                if (cx + cw > storyMainX + storyMainW) {
                    cx = storyMainX;
                    cy += 14;
                    if (cy + 12 > phraseStripBottomY) break;
                }
                if (mouseX >= cx && mouseX <= cx + cw && mouseY >= cy && mouseY < cy + 12 && storyBox != null) {
                    String cur = storyBox.getValue().trim();
                    String next = cur.isEmpty() ? chip.clause()
                            : (cur + (cur.endsWith("，") || cur.endsWith("。") ? "" : "，") + chip.clause());
                    storyBox.setValue(next);
                    storyDraft = next;
                    compiledPreview = StoryScriptCompiler.compile(next);
                    return true;
                }
                cx += cw + 3;
            }
            if ((fr - fl) >= 400 && mouseX >= storySideX + 5 && mouseX <= storySideR - 5
                    && mouseY >= storyTplTop && mouseY <= storyTplBot && storyBox != null) {
                int relY = (int) mouseY - storyTplTop;
                int row = relY / 19;
                int ty = storyTplTop + row * 19;
                if (relY >= 0 && (relY % 19) < 17 && ty + 17 <= storyTplBot) {
                    int idx = storyTemplateScroll + row;
                    if (idx >= 0 && idx < StoryScriptCompiler.TEMPLATES.size()) {
                        String cur = storyBox.getValue();
                        String add = StoryScriptCompiler.TEMPLATES.get(idx).script();
                        storyBox.setValue(cur.isBlank() ? add : (cur + "\n" + add));
                        storyDraft = storyBox.getValue();
                        compiledPreview = StoryScriptCompiler.compile(storyDraft);
                        return true;
                    }
                }
            }
        } else if (activeMode == 3) {
            if (searchBox != null && !searchQuery.isEmpty()
                    && mouseX >= searchClearX && mouseX <= searchClearX + 10
                    && mouseY >= searchClearY && mouseY <= searchClearY + 14) {
                searchBox.setValue("");
                searchQuery = "";
                recomputeSearchMatches(false);
                return true;
            }
            if (!searchQuery.isBlank()) {
                if (mouseX >= matchPrevX && mouseX < matchPrevX + 14 && mouseY >= matchPrevY && mouseY < matchPrevY + 14) {
                    stepSearchMatch(-1);
                    return true;
                }
                if (mouseX >= matchNextX && mouseX < matchNextX + 14 && mouseY >= matchNextY && mouseY < matchNextY + 14) {
                    stepSearchMatch(1);
                    return true;
                }
            }
            if (rightPanelW > 0 && mouseX >= rightPanelX && mouseX <= rightPanelX + rightPanelW
                    && mouseY >= rightListT && mouseY <= rightListB) {
                int rx = rightPanelX + 4;
                int rw = rightPanelW - 8;
                int relY = (int) mouseY - rightListT;
                int rowIdx = relY / 19;
                int iy = rightListT + rowIdx * 19;
                if (relY >= 0 && (relY % 19) < 17 && iy + 17 <= rightListB && mouseX >= rx && mouseX <= rx + rw) {
                    if (rightSubTab == 0) {
                        var snippets = WorldCodexEngine.getSnippetsForChapter(activeChapter);
                        int target = rightScrollOffset + rowIdx;
                        if (target >= 0 && target < snippets.size() && codexBox != null) {
                            var sn = snippets.get(target);
                            String cur = codexBox.getValue();
                            String next = cur.isBlank() ? sn.line() : (cur.endsWith("\n") ? cur + sn.line() : cur + "\n" + sn.line());
                            codexBox.setValue(next);
                            codexBox.scrollToBottom();
                            workingChapters[activeChapter] = next;
                            liveValidation = WorldCodexEngine.validateChapterText(activeChapter, next);
                            updateDirtyVisuals();
                            return true;
                        }
                    } else {
                        var bms = AuthorBrushClientCache.getBookmarks();
                        var clips = AuthorBrushClientCache.getClipboardFiles();
                        int target = rightScrollOffset + rowIdx;
                        if (target >= 0 && target < bms.size()) {
                            if (mouseX >= rx + rw - 16) {
                                ModNetwork.sendToServer(new AuthorFeatureActionPacket(
                                        AuthorFeatureActionPacket.Action.DELETE_BOOKMARK, 0, bms.get(target).id(), ""));
                            } else {
                                ModNetwork.sendToServer(new WorldCodexActionPacket(
                                        Action.RESTORE_BOOKMARK, activeChapter, -1, bms.get(target).id(), ""));
                            }
                            return true;
                        } else if (target >= bms.size() && target < bms.size() + clips.size()) {
                            ModNetwork.sendToServer(new WorldCodexActionPacket(
                                    Action.IMPORT_CLIPBOARD, activeChapter, -1, clips.get(target - bms.size()), ""));
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double delta) {
        if (reading) {
            if (folio.wheel(mouseX,mouseY,delta)) return true;
            return super.mouseScrolled(mouseX, mouseY, horizontal, delta);
        }
        int step = delta > 0 ? -1 : 1;
        if (activeMode == 0 && mouseY >= logListT && mouseY <= logListB) {
            logScroll = Math.max(0, logScroll + step);
            return true;
        }
        if (activeMode == 1) {
            if (mouseX >= presetL && mouseX <= presetR && mouseY >= presetT && mouseY <= presetB) {
                presetScroll = Math.max(0, presetScroll + step);
                return true;
            }
            if (mouseX >= activeL && mouseX <= activeR && mouseY >= activeT && mouseY <= activeB) {
                activeRuleScroll = Math.max(0, activeRuleScroll + step);
                return true;
            }
        }
        if (activeMode == 2 && (fr - fl) >= 400
                && mouseX >= storySideX && mouseX <= storySideR
                && mouseY >= storyTplTop && mouseY <= storyTplBot) {
            storyTemplateScroll = Math.max(0, storyTemplateScroll + step);
            return true;
        }
        if (activeMode == 3 && rightPanelW > 0
                && mouseX >= rightPanelX && mouseX <= rightPanelX + rightPanelW
                && mouseY >= rightListT && mouseY <= rightListB) {
            rightScrollOffset = Math.max(0, rightScrollOffset + step);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean ctrl = Screen.hasControlDown();
        if (keyCode==GLFW.GLFW_KEY_TAB && !Screen.hasShiftDown() && !ctrl) {
            if (reading) precision();
            else {
                saveCurrentBoxToWorking();
                folio.backFromPrecision(activeMode,activeChapter);
                reading=true;
                bindFolio();
            }
            return true;
        }
        if (reading) {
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
        if (ctrl && keyCode == GLFW.GLFW_KEY_S && activeMode == 3) {
            applyCurrentChapter();
            return true;
        }
        if (ctrl && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && activeMode == 2) {
            castStory();
            return true;
        }
        if (activeMode == 3 && searchBox != null && searchBox.isFocused()
                && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            stepSearchMatch(Screen.hasShiftDown() ? -1 : 1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (activeMode == 3 && searchBox != null && searchBox.isFocused() && !searchQuery.isEmpty()) {
                searchBox.setValue("");
                searchQuery = "";
                recomputeSearchMatches(false);
                return true;
            }
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
