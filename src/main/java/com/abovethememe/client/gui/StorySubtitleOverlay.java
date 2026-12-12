package com.abovethememe.client.gui;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.ClientSetup;
import com.abovethememe.client.ConceptBladeClientHandler;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.client.shader.DesktopTearPass;
import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.util.EntityUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Renders top-center narrator subtitle ribbon for multi-act stories,
 * ink-wash edge vignette when Narrative Tension >= 75,
 * and a structured Inkstone HUD card with tension gauge & keycap hints while holding Author's Brush.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class StorySubtitleOverlay {

    private StorySubtitleOverlay() {
    }

    @SubscribeEvent
    public static void onRenderOverlayPost(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())
                || DesktopWalkController.isActive() || DesktopTearPass.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui
                || !com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(mc.player)) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        // 0. Context-aware held quick-reference HUD when Author's Brush owns active keybindings
        if (mc.screen == null && ConceptBladeClientHandler.resolveActiveAnomaly(mc.player)
                == ConceptBladeClientHandler.ActiveAnomaly.AUTHOR_BRUSH) {
            ItemStack main = mc.player.getMainHandItem();
            ItemStack off = mc.player.getOffhandItem();
            boolean mainBrush = main.getItem() instanceof AuthorBrushItem;
            ItemStack brush = mainBrush ? main : off;
            ItemStack other = mainBrush ? off : main;
            if (brush.getItem() instanceof AuthorBrushItem) {
                renderHeldBrushQuickHud(mc, g, sw, brush, other);
            }
        }

        // 1. High Narrative Tension ink-wash edge vignette (>= 75)
        int tension = AuthorBrushClientCache.getTension();
        if (tension >= 75) {
            float pulse = 0.5f + 0.5f * Mth.sin(System.currentTimeMillis() * 0.004f);
            int alpha = Math.round(((tension - 75) / 25.0f) * (70 + 35 * pulse));
            int col = (alpha << 24) | 0x0A0808;
            int band = 14;
            g.fillGradient(0, 0, sw, band, col, 0x00000000);
            g.fillGradient(0, sh - band, sw, sh, 0x00000000, col);
        }

        // 2. Active Story Act Narrator Ribbon
        long now = System.currentTimeMillis();
        long expire = AuthorBrushClientCache.getSubtitleExpireMs();
        String sub = AuthorBrushClientCache.getActiveSubtitle();
        if (sub.isEmpty() || now >= expire) {
            return;
        }
        long elapsed = Math.max(0L, now - AuthorBrushClientCache.getSubtitleStartMs());
        int visibleChars = Math.min(sub.length(), Math.max(1, (int) (elapsed / 32L) + 2));
        String shown = "「" + sub.substring(0, visibleChars) + "」";

        long rem = expire - now;
        float alphaF = rem < 350L ? (rem / 350.0f) : Math.min(1.0f, elapsed / 180.0f);
        int bgAlpha = Math.round(alphaF * 224) << 24;
        int fgAlpha = Math.round(alphaF * 255) << 24;

        int tw = mc.font.width(shown);
        int pw = Math.min(sw - 32, Math.max(168, tw + 52));
        int px = (sw - pw) / 2;
        int py = 12;
        int ph = 24;

        g.fill(px, py, px + pw, py + ph, bgAlpha | 0x0F0E0D);
        AuthorUiStyle.drawBorder(g, px, py, px + pw, py + ph, fgAlpha | 0xC9A853);
        AuthorUiStyle.drawCornerAccents(g, px, py, px + pw, py + ph, 6, fgAlpha | 0xC83A30);

        g.fill(px + 6, py + 5, px + 20, py + 19, fgAlpha | 0xC83A30);
        g.drawString(mc.font, "墨", px + 9, py + 8, fgAlpha | 0xFFF6E6, false);
        g.drawCenteredString(mc.font, shown, sw / 2 + 6, py + 8, fgAlpha | 0xEAE4D7);
    }

    private static void renderHeldBrushQuickHud(Minecraft mc, GuiGraphics g, int sw,
                                                ItemStack brushStack, ItemStack otherHandStack) {
        AuthorCalligraphySpell activeSpell = AuthorCalligraphySpell.getSelected(brushStack);
        int tension = AuthorBrushClientCache.getTension();
        int cd = AuthorBrushClientCache.getCooldownSeconds();
        String headerRight = cd > 0
                ? String.format(Locale.ROOT, "张力 %d · 冷却%ds", tension, cd)
                : String.format(Locale.ROOT, "张力 %d/100", tension);

        LivingEntity aimed = EntityUtils.unwrapLiving(mc.crosshairPickEntity);
        if (aimed == mc.player || (aimed != null && !aimed.isAlive())) {
            aimed = null;
        }

        String sneakAction;
        int sneakCol;
        if (aimed != null) {
            sneakAction = "潜行+右键 ▸ 改写「" + aimed.getDisplayName().getString() + "」日志";
            sneakCol = 0xFFFFD66B;
        } else if (!otherHandStack.isEmpty() && !(otherHandStack.getItem() instanceof AuthorBrushItem)) {
            if (otherHandStack.getItem() instanceof JsonTraitPaperItem) {
                sneakAction = "潜行+右键 ▸ 将「" + otherHandStack.getHoverName().getString() + "」立为法则区";
                sneakCol = 0xFF7BE8FF;
            } else {
                sneakAction = "潜行+右键 ▸ 为「" + otherHandStack.getHoverName().getString() + "」写朱批";
                sneakCol = 0xFFE5A4FF;
            }
        } else {
            sneakAction = "潜行+右键 ▸ 对空开终端 / 对目标改写";
            sneakCol = 0xFFEAE4D7;
        }

        int boxW = sw >= 560 ? Math.min(252, Math.max(188, (sw / 2) - 104)) : Math.min(232, sw - 16);
        int textMaxW = boxW - 14;

        List<FormattedCharSequence> contextLines = mc.font.split(Component.literal(sneakAction), textMaxW);
        int activeCause = (int) AuthorBrushClientCache.getCausalityRules().stream().filter(r -> r.enabled()).count();
        int bms = AuthorBrushClientCache.getBookmarks().size();
        boolean showBadgeRow = activeCause > 0 || bms > 0;

        int px = 8;
        int py = 8;
        int rowCount = 4 + contextLines.size() + (showBadgeRow ? 1 : 0);
        int ph = 22 + rowCount * 12 + 4;

        // Inkstone HUD shell
        g.fill(px, py, px + boxW, py + ph, 0xDD0D0C0B);
        AuthorUiStyle.drawBorder(g, px, py, px + boxW, py + ph, 0xFF2E2A25);
        AuthorUiStyle.drawCornerAccents(g, px, py, px + boxW, py + ph, 7, 0xFFC9A853);

        // Header strip
        g.fill(px + 1, py + 1, px + boxW - 1, py + 18, 0xCC161412);
        g.fill(px + 1, py + 18, px + boxW - 1, py + 19, 0xFF2E2A25);

        g.fill(px + 5, py + 3, px + 17, py + 15, 0xFFC83A30);
        g.drawString(mc.font, "笔", px + 7, py + 5, 0xFFFFF6E6, false);
        g.drawString(mc.font, "作者之笔", px + 21, py + 5, 0xFFC9A853, false);

        int rw = mc.font.width(headerRight);
        int gaugeW = 30;
        int rx = px + boxW - rw - 6;
        int barCol = (cd > 0 || tension >= 75) ? 0xFFC83A30 : (tension >= 45 ? 0xFFE5A94C : 0xFF6BC287);
        if (rx - (px + 66) >= gaugeW + 8) {
            AuthorUiStyle.drawProgressBar(g, rx - gaugeW - 5, py + 6, gaugeW, 5, tension / 100.0f, barCol, 0xFF1B1916, 0xFF2E2A25);
        }
        g.drawString(mc.font, headerRight, rx, py + 5,
                cd > 0 ? 0xFFFF7A7A : (tension >= 75 ? 0xFFFFAE52 : 0xFFB0A89B), false);

        // Active Calligraphy Spell Pill
        int ly = py + 23;
        String spellLine = "✦ 字诀 (" + (activeSpell.ordinal() + 1) + "/" + AuthorCalligraphySpell.values().length
                + ")：【" + activeSpell.glyph() + "】" + activeSpell.title();
        g.drawString(mc.font, mc.font.plainSubstrByWidth(spellLine, textMaxW), px + 7, ly + 1,
                0xFF000000 | (activeSpell.primaryGlowColor() & 0xFFFFFF), false);
        ly += 12;

        // Structured Keycap Rows (bound dynamically from ClientSetup key mappings)
        String kCycle = ClientSetup.KEY_CYCLE_STOLEN_SKILL.getTranslatedKeyMessage().getString();
        String kTerm = ClientSetup.KEY_CAST_STOLEN_SKILL.getTranslatedKeyMessage().getString();
        String kUndo = "Shift+" + ClientSetup.KEY_TIME_CUT.getTranslatedKeyMessage().getString();
        String kScan = ClientSetup.KEY_SPACE_CUT.getTranslatedKeyMessage().getString()
                + "/" + ClientSetup.KEY_OPEN_DISSECT_PANEL.getTranslatedKeyMessage().getString();
        drawKeyHintPair(mc, g, px + 7, ly, "右键", "写「" + activeSpell.glyph() + "」", kCycle, "切换字诀", px + boxW - 7);
        ly += 12;
        drawKeyHintPair(mc, g, px + 7, ly, kTerm, "作者终端", "左键", "收录/涂销", px + boxW - 7);
        ly += 12;
        drawKeyHintPair(mc, g, px + 7, ly, kUndo, "撤地形", kScan, "手稿/扫目标", px + boxW - 7);
        ly += 12;

        if (showBadgeRow) {
            String meta = "✦ 因果律 " + activeCause + " 条 · 书签 " + bms + " 个";
            g.drawString(mc.font, mc.font.plainSubstrByWidth(meta, textMaxW), px + 7, ly + 1, 0xFF6BC287, false);
            ly += 12;
        }

        for (FormattedCharSequence line : contextLines) {
            g.drawString(mc.font, line, px + 7, ly + 1, sneakCol, false);
            ly += 12;
        }
    }

    private static void drawKeyHintPair(Minecraft mc, GuiGraphics g, int x, int y,
                                        String k1, String d1, String k2, String d2, int maxX) {
        int cx = x;
        int w1 = drawMiniKey(mc, g, cx, y, k1);
        cx += w1 + 3;
        g.drawString(mc.font, d1, cx, y + 1, 0xFFEAE4D7, false);
        cx += mc.font.width(d1) + 7;

        int needed2 = mc.font.width(k2) + 6 + 3 + mc.font.width(d2);
        if (cx + needed2 <= maxX) {
            int w2 = drawMiniKey(mc, g, cx, y, k2);
            cx += w2 + 3;
            g.drawString(mc.font, d2, cx, y + 1, 0xFFEAE4D7, false);
        }
    }

    private static int drawMiniKey(Minecraft mc, GuiGraphics g, int x, int y, String key) {
        int w = mc.font.width(key) + 5;
        g.fill(x, y, x + w, y + 10, 0xFF1B1916);
        AuthorUiStyle.drawBorder(g, x, y, x + w, y + 10, 0xFF3E3830);
        g.drawString(mc.font, key, x + 3, y + 1, 0xFFC9A853, false);
        return w;
    }
}
