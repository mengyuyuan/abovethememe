package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.network.AuthorFeatureActionPacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Dual-themed modal for Sneak + Right-Click Vermilion Item Annotation ("物品设定篡改")
 * supporting combat powers, ontological overrides (edible/infinite/soulbound), and bound story scripts.
 */
public class AuthorItemAnnotationScreen extends Screen {

    private record KeywordChip(String keyword, int flag, String effectDesc) {}

    private static final List<KeywordChip> COMBAT_CHIPS = List.of(
            new KeywordChip("引雷", AuthorAnnotationManager.FLAG_LIGHTNING, "攻击降落真实天雷（3 秒冷却）"),
            new KeywordChip("烈焰", AuthorAnnotationManager.FLAG_FLAME, "攻击点燃目标 6 秒"),
            new KeywordChip("吸血", AuthorAnnotationManager.FLAG_LIFESTEAL, "攻击回复造成伤害 25% 的生命"),
            new KeywordChip("破甲", AuthorAnnotationManager.FLAG_PIERCE, "攻击伤害 ×1.30 + 2.0 额外伤害"),
            new KeywordChip("沉重", AuthorAnnotationManager.FLAG_HEAVY, "攻击触发强力击退与挑飞"),
            new KeywordChip("轻盈", AuthorAnnotationManager.FLAG_SWIFT, "手持/穿戴持续赋予速度 II"),
            new KeywordChip("不朽", AuthorAnnotationManager.FLAG_IMMORTAL, "物品永久无法破坏并清零损耗")
    );

    private static final List<KeywordChip> FUNCTION_CHIPS = List.of(
            new KeywordChip("可食用", AuthorAnnotationManager.FLAG_EDIBLE, "将任何方块/物品改写为可吃食物（回饱食并回血）"),
            new KeywordChip("永不消耗", AuthorAnnotationManager.FLAG_INFINITE, "放置方块/吃掉/释放手稿页后均不扣除数量"),
            new KeywordChip("归位防毁", AuthorAnnotationManager.FLAG_SOULBOUND, "免疫火烧/爆炸/仙人掌，死亡自动归位不掉落")
    );

    private EditBox noteBox;
    private EditBox scriptBox;
    private ItemStack targetStack = ItemStack.EMPTY;
    private int l, t, r, b;
    private int chipStartX;
    private final List<AuthorUiStyle.StyledButton> styledButtons = new ArrayList<>();
    private List<Component> pendingTooltip = null;

    public AuthorItemAnnotationScreen() {
        super(Component.translatable("gui.abovethememe.author_brush.annotate_title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            InteractionHand hand = mc.player.getMainHandItem().getItem() instanceof AuthorBrushItem
                    ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            targetStack = mc.player.getItemInHand(hand);
        }
        String savedNote = noteBox != null ? noteBox.getValue() : AuthorAnnotationManager.getAnnotationText(targetStack);
        String savedScript = scriptBox != null ? scriptBox.getValue() : AuthorAnnotationManager.getBoundScript(targetStack);

        clearWidgets();
        styledButtons.clear();

        int cx = width / 2;
        int cy = height / 2;
        int halfW = Math.min(206, Math.max(154, width / 2 - 8));
        int halfH = Math.min(126, Math.max(106, height / 2 - 6));
        l = cx - halfW;
        r = cx + halfW;
        t = cy - halfH;
        b = cy + halfH;
        chipStartX = l + 56;

        AuthorUiStyle.Palette p = AuthorUiStyle.palette();

        // Top-right header controls
        addStyled(new AuthorUiStyle.StyledButton(r - 23, t + 4, 17, 15, Component.literal("✕"),
                AuthorUiStyle.Variant.DANGER, this::onClose));
        addStyled(new AuthorUiStyle.StyledButton(r - 61, t + 4, 34, 15,
                Component.literal(AuthorUiStyle.isDarkTheme() ? "宣纸" : "墨玉"),
                AuthorUiStyle.Variant.SECONDARY, () -> {
                    AuthorUiStyle.toggleTheme();
                    init();
                }));

        int boxW = (r - 12) - (chipStartX + 4);
        noteBox = new EditBox(font, chipStartX + 4, t + 92, boxW, 11, Component.literal("输入朱批设定"));
        noteBox.setBordered(false);
        noteBox.setMaxLength(160);
        noteBox.setTextColor(p.text());
        noteBox.setValue(savedNote);
        addRenderableWidget(noteBox);

        scriptBox = new EditBox(font, chipStartX + 4, t + 112, boxW, 11, Component.literal("可选：右键触发中文剧本"));
        scriptBox.setBordered(false);
        scriptBox.setMaxLength(200);
        scriptBox.setTextColor(p.text());
        scriptBox.setValue(savedScript);
        addRenderableWidget(scriptBox);

        setInitialFocus(noteBox);

        int btnY = b - 23;
        addStyled(new AuthorUiStyle.StyledButton(cx - 116, btnY, 82, 17,
                Component.literal("✦ 朱批落印"), AuthorUiStyle.Variant.PRIMARY, this::submitAnnotation))
                .setTooltipLines(List.of(Component.literal("将当前朱批与剧本烙印到副手物品 (Ctrl+Enter)").withStyle(ChatFormatting.GREEN)));
        addStyled(new AuthorUiStyle.StyledButton(cx - 30, btnY, 68, 17,
                Component.literal("抹去批注"), AuthorUiStyle.Variant.DANGER, this::clearAnnotation))
                .setTooltipLines(List.of(Component.literal("清除副手物品的所有朱批词条与绑定剧本").withStyle(ChatFormatting.RED)));
        addStyled(new AuthorUiStyle.StyledButton(cx + 42, btnY, 52, 17,
                Component.literal("取消"), AuthorUiStyle.Variant.SECONDARY, this::onClose));
    }

    private <T extends AuthorUiStyle.StyledButton> T addStyled(T btn) {
        styledButtons.add(btn);
        return addRenderableWidget(btn);
    }

    @Override
    public void tick() {
        super.tick();
        if (noteBox != null) noteBox.tick();
        if (scriptBox != null) scriptBox.tick();
    }

    private void submitAnnotation() {
        ModNetwork.sendToServer(new AuthorFeatureActionPacket(
                AuthorFeatureActionPacket.Action.ANNOTATE_OFFHAND_EXTENDED, 0,
                noteBox != null ? noteBox.getValue() : "",
                scriptBox != null ? scriptBox.getValue() : "",
                "", "", ""));
        onClose();
    }

    private void clearAnnotation() {
        ModNetwork.sendToServer(new AuthorFeatureActionPacket(
                AuthorFeatureActionPacket.Action.ANNOTATE_OFFHAND_EXTENDED, 0, "", "", "", "", ""));
        onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        pendingTooltip = null;
        AuthorUiStyle.Palette p = AuthorUiStyle.palette();

        // Modal Shell
        g.fill(l, t, r, b, p.shellBg());
        AuthorUiStyle.drawBorder(g, l, t, r, b, p.border());
        AuthorUiStyle.drawCornerAccents(g, l, t, r, b, 8, p.accent());

        // Header Bar
        g.fill(l + 1, t + 1, r - 1, t + 22, p.chromeBg());
        g.fill(l + 1, t + 22, r - 1, t + 23, p.border());
        AuthorUiStyle.drawSeal(g, font, l + 7, t + 4, "笔", p);
        g.drawString(font, "OOB-作者之笔 · 物品元理朱批", l + 25, t + 8, p.accent(), false);

        // Item Showcase Card
        int cardT = t + 26;
        int cardB = t + 47;
        g.fill(l + 10, cardT, r - 10, cardB, p.panelBg());
        AuthorUiStyle.drawBorder(g, l + 10, cardT, r - 10, cardB, p.borderSubtle());

        int flags = AuthorAnnotationManager.parseFlags(noteBox.getValue());
        int activeCount = countActiveFlags(flags) + (scriptBox.getValue().isBlank() ? 0 : 1);
        String badge = "已生效 " + activeCount + " 项";
        int badgeW = font.width(badge) + 8;
        int badgeX = r - 14 - badgeW;
        g.fill(badgeX, cardT + 4, badgeX + badgeW, cardB - 4, activeCount > 0 ? (0x26000000 | (p.jade() & 0x00FFFFFF)) : p.surfaceBg());
        AuthorUiStyle.drawBorder(g, badgeX, cardT + 4, badgeX + badgeW, cardB - 4, activeCount > 0 ? p.jade() : p.borderSubtle());
        g.drawString(font, badge, badgeX + 4, cardT + 7, activeCount > 0 ? p.jade() : p.muted(), false);

        if (!targetStack.isEmpty()) {
            g.fill(l + 13, cardT + 2, l + 31, cardB - 2, p.editorBg());
            AuthorUiStyle.drawBorder(g, l + 13, cardT + 2, l + 31, cardB - 2, p.border());
            g.renderItem(targetStack, l + 14, cardT + 3);
            g.drawString(font, font.plainSubstrByWidth("载体：" + targetStack.getHoverName().getString(), Math.max(40, badgeX - (l + 38))),
                    l + 36, cardT + 7, p.text(), false);
        }

        // Chip Rows
        g.drawString(font, "战斗威能", l + 10, t + 54, p.muted(), false);
        drawChipRow(g, COMBAT_CHIPS, chipStartX, t + 51, flags, mouseX, mouseY, p);

        g.drawString(font, "元理特质", l + 10, t + 72, p.muted(), false);
        drawChipRow(g, FUNCTION_CHIPS, chipStartX, t + 69, flags, mouseX, mouseY, p);

        // Input Fields Chrome
        g.drawString(font, "朱批词条", l + 10, t + 92, p.muted(), false);
        g.fill(chipStartX, t + 88, r - 10, t + 104, p.editorBg());
        AuthorUiStyle.drawBorder(g, chipStartX, t + 88, r - 10, t + 104, noteBox.isFocused() ? p.accent() : p.border());

        g.drawString(font, "右键剧本", l + 10, t + 112, p.muted(), false);
        g.fill(chipStartX, t + 108, r - 10, t + 124, p.editorBg());
        AuthorUiStyle.drawBorder(g, chipStartX, t + 108, r - 10, t + 124, scriptBox.isFocused() ? p.accent() : p.border());
        if (!scriptBox.isFocused() && scriptBox.getValue().isEmpty()) {
            g.drawString(font, font.plainSubstrByWidth("可选：输入右键/食用触发的中文剧本...", (r - 14) - chipStartX),
                    scriptBox.getX(), scriptBox.getY(), p.muted(), false);
        }

        // Live Preview Panel
        int boxTop = t + 129;
        int boxBot = b - 28;
        g.fill(l + 10, boxTop, r - 10, boxBot, p.panelBg());
        AuthorUiStyle.drawBorder(g, l + 10, boxTop, r - 10, boxBot, p.borderSubtle());

        List<String> effectLines = new ArrayList<>();
        for (KeywordChip chip : COMBAT_CHIPS) {
            if ((flags & chip.flag()) != 0) effectLines.add(chip.keyword() + "：" + chip.effectDesc());
        }
        for (KeywordChip chip : FUNCTION_CHIPS) {
            if ((flags & chip.flag()) != 0) effectLines.add(chip.keyword() + "：" + chip.effectDesc());
        }
        if (!scriptBox.getValue().isBlank()) {
            effectLines.add("绑定剧本：「" + scriptBox.getValue().trim() + "」");
        }

        if (effectLines.isEmpty()) {
            g.drawString(font, "点击上方战斗/元理筹码，或填入中文剧本赋予物品超脱设定", l + 16, boxTop + 8, p.muted(), false);
        } else {
            g.drawString(font, "元理设定预览：", l + 16, boxTop + 5, p.accent(), false);
            String joined = String.join(" ｜ ", effectLines);
            int ly = boxTop + 16;
            for (var seq : font.split(Component.literal(joined), Math.max(90, (r - l) - 32))) {
                if (ly + 9 > boxBot - 2) break;
                g.drawString(font, seq, l + 16, ly, p.text(), false);
                ly += 10;
            }
        }

        super.render(g, mouseX, mouseY, partialTick);

        for (AuthorUiStyle.StyledButton sb : styledButtons) {
            List<Component> tip = sb.getTooltipIfHovered(mouseX, mouseY);
            if (tip != null && !tip.isEmpty()) {
                pendingTooltip = tip;
                break;
            }
        }
        if (pendingTooltip != null && !pendingTooltip.isEmpty()) {
            g.renderComponentTooltip(font, pendingTooltip, mouseX, mouseY);
        }
    }

    private int countActiveFlags(int flags) {
        int c = 0;
        for (KeywordChip chip : COMBAT_CHIPS) if ((flags & chip.flag()) != 0) c++;
        for (KeywordChip chip : FUNCTION_CHIPS) if ((flags & chip.flag()) != 0) c++;
        return c;
    }

    private void drawChipRow(GuiGraphics g, List<KeywordChip> chips, int startX, int y, int flags, int mouseX, int mouseY, AuthorUiStyle.Palette p) {
        int chipX = startX;
        for (KeywordChip chip : chips) {
            int cw = font.width(chip.keyword()) + 8;
            if (chipX + cw > r - 10) break;
            boolean active = (flags & chip.flag()) != 0;
            boolean hov = mouseX >= chipX && mouseX <= chipX + cw && mouseY >= y && mouseY < y + 14;
            int bg = active ? p.vermilion() : (hov ? p.surfaceHover() : p.surfaceBg());
            int bd = active ? p.accent() : (hov ? p.accent() : p.borderSubtle());
            g.fill(chipX, y, chipX + cw, y + 14, bg);
            AuthorUiStyle.drawBorder(g, chipX, y, chipX + cw, y + 14, bd);
            g.drawString(font, chip.keyword(), chipX + 4, y + 3, active ? p.primaryText() : (hov ? p.text() : p.muted()), false);
            if (hov) {
                pendingTooltip = List.of(
                        Component.literal("[" + chip.keyword() + "]" + (active ? " (已激活)" : " (点击加入)"))
                                .withStyle(active ? ChatFormatting.GOLD : ChatFormatting.WHITE, ChatFormatting.BOLD),
                        Component.literal("真实效果：" + chip.effectDesc()).withStyle(ChatFormatting.AQUA)
                );
            }
            chipX += cw + 3;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0) return false;
        if (handleChipRowClick(COMBAT_CHIPS, chipStartX, t + 51, mouseX, mouseY)) return true;
        return handleChipRowClick(FUNCTION_CHIPS, chipStartX, t + 69, mouseX, mouseY);
    }

    private boolean handleChipRowClick(List<KeywordChip> chips, int startX, int y, double mouseX, double mouseY) {
        int chipX = startX;
        for (KeywordChip chip : chips) {
            int cw = font.width(chip.keyword()) + 8;
            if (chipX + cw > r - 10) break;
            if (mouseX >= chipX && mouseX <= chipX + cw && mouseY >= y && mouseY < y + 14) {
                String cur = noteBox.getValue().trim();
                if (cur.contains(chip.keyword())) {
                    String cleaned = cur.replace(chip.keyword(), "")
                            .replace("  ", " ")
                            .replace("· ·", "·")
                            .replaceAll("^[·\\s]+|[·\\s]+$", "");
                    noteBox.setValue(cleaned);
                } else {
                    noteBox.setValue(cur.isEmpty() ? chip.keyword() : (cur + " · " + chip.keyword()));
                }
                return true;
            }
            chipX += cw + 3;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (Screen.hasControlDown() && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            submitAnnotation();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
