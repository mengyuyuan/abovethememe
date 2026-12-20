package com.abovethememe.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

/**
 * Shared client-only UI theme, drawing primitives, custom flat OOB/Xuan buttons,
 * and themed MultiLineEditBox for MEME-005 Author's Brush screens & overlays.
 */
public final class AuthorUiStyle {

    public record Palette(
            int shellBg,
            int chromeBg,
            int panelBg,
            int surfaceBg,
            int surfaceHover,
            int border,
            int borderSubtle,
            int accent,
            int vermilion,
            int vermilionHover,
            int text,
            int muted,
            int jade,
            int amber,
            int cyan,
            int danger,
            int editorBg,
            int editorBorder,
            int editorFocusBorder,
            int primaryText
    ) {}

    public static final Palette DARK_INKSTONE = new Palette(
            0xF209090B,
            0xFF0F0E0D,
            0xFF141311,
            0xFF1B1916,
            0xFF29241E,
            0xFF2E2A25,
            0xFF221F1B,
            0xFFC9A853,
            0xFFC83A30,
            0xFFD94A3E,
            0xFFEAE4D7,
            0xFF8F887B,
            0xFF6BC287,
            0xFFE5A94C,
            0xFF6EC8E8,
            0xFFC8544B,
            0xFF0C0B0A,
            0xFF332E28,
            0xFFC9A853,
            0xFFFFF6E6
    );

    public static final Palette WARM_PARCHMENT = new Palette(
            0xF5EFE4CE,
            0xFFE2D3B7,
            0xFFE9DEC5,
            0xFFDCCBA9,
            0xFFD2BA93,
            0xFF968062,
            0x667A664D,
            0xFF9C221A,
            0xFF9C221A,
            0xFFB82F25,
            0xFF1D1712,
            0xFF5A4E40,
            0xFF1E6B3A,
            0xFF9A5A0A,
            0xFF1B5D7A,
            0xFF9C221A,
            0xFF181411,
            0xFF7D654A,
            0xFF9C221A,
            0xFFF7EFE0
    );

    private static boolean darkTheme = true;

    private AuthorUiStyle() {
    }

    public static boolean isDarkTheme() {
        return darkTheme;
    }

    public static void toggleTheme() {
        darkTheme = !darkTheme;
    }

    public static Palette palette() {
        return darkTheme ? DARK_INKSTONE : WARM_PARCHMENT;
    }

    public static void drawBorder(GuiGraphics g, int x0, int y0, int x1, int y1, int col) {
        if (x1 <= x0 || y1 <= y0) return;
        g.fill(x0, y0, x1, y0 + 1, col);
        g.fill(x0, y1 - 1, x1, y1, col);
        g.fill(x0, y0, x0 + 1, y1, col);
        g.fill(x1 - 1, y0, x1, y1, col);
    }

    public static void drawCornerAccents(GuiGraphics g, int x0, int y0, int x1, int y1, int len, int col) {
        int l = Math.max(2, Math.min(len, Math.min(x1 - x0, y1 - y0) / 3));
        // Top-left
        g.fill(x0, y0, x0 + l, y0 + 1, col);
        g.fill(x0, y0, x0 + 1, y0 + l, col);
        // Top-right
        g.fill(x1 - l, y0, x1, y0 + 1, col);
        g.fill(x1 - 1, y0, x1, y0 + l, col);
        // Bottom-left
        g.fill(x0, y1 - 1, x0 + l, y1, col);
        g.fill(x0, y1 - l, x0 + 1, y1, col);
        // Bottom-right
        g.fill(x1 - l, y1 - 1, x1, y1, col);
        g.fill(x1 - 1, y1 - l, x1, y1, col);
    }

    public static void drawSeal(GuiGraphics g, Font font, int x, int y, String ch, Palette p) {
        g.fill(x, y, x + 14, y + 14, p.vermilion());
        drawBorder(g, x, y, x + 14, y + 14, 0x55FFF5D6);
        int cw = font.width(ch);
        g.drawString(font, ch, x + (14 - cw) / 2, y + 3, 0xFFFFF6E6, false);
    }

    public static void drawProgressBar(GuiGraphics g, int x, int y, int w, int h, float ratio, int fillCol, int bgCol, int borderCol) {
        g.fill(x, y, x + w, y + h, bgCol);
        drawBorder(g, x, y, x + w, y + h, borderCol);
        int innerW = Math.max(0, w - 2);
        int filled = Math.round(innerW * Mth.clamp(ratio, 0.0f, 1.0f));
        if (filled > 0) {
            g.fill(x + 1, y + 1, x + 1 + filled, y + h - 1, fillCol);
        }
    }

    public static int drawKeyBadge(GuiGraphics g, Font font, int x, int y, String keyText, Palette p) {
        int w = font.width(keyText) + 6;
        g.fill(x, y, x + w, y + 11, p.surfaceBg());
        drawBorder(g, x, y, x + w, y + 11, p.border());
        g.drawString(font, keyText, x + 3, y + 2, p.accent(), false);
        return w;
    }

    public enum Variant {
        PRIMARY,
        TAB,
        CHAPTER,
        SECONDARY,
        DANGER
    }

    public static class StyledButton extends AbstractButton {

        private final Variant variant;
        private final Runnable onClick;
        private boolean selected;
        private boolean dirtyDot;
        private boolean pulseHighlight;
        @Nullable
        private Supplier<List<Component>> tooltipSupplier;

        public StyledButton(int x, int y, int w, int h, Component msg, Variant variant, Runnable onClick) {
            super(x, y, w, h, msg);
            this.variant = variant;
            this.onClick = onClick;
        }

        public StyledButton setSelected(boolean selected) {
            this.selected = selected;
            return this;
        }

        public StyledButton setDirtyDot(boolean dirtyDot) {
            this.dirtyDot = dirtyDot;
            return this;
        }

        public StyledButton setPulseHighlight(boolean pulseHighlight) {
            this.pulseHighlight = pulseHighlight;
            return this;
        }

        public StyledButton setTooltipLines(List<Component> lines) {
            this.tooltipSupplier = () -> lines;
            return this;
        }

        public StyledButton setTooltipSupplier(Supplier<List<Component>> supplier) {
            this.tooltipSupplier = supplier;
            return this;
        }

        @Nullable
        public List<Component> getTooltipIfHovered(int mouseX, int mouseY) {
            if (!visible || tooltipSupplier == null) return null;
            if (mouseX >= getX() && mouseX < getX() + width && mouseY >= getY() && mouseY < getY() + height) {
                return tooltipSupplier.get();
            }
            return null;
        }

        @Override
        public void onPress() {
            if (onClick != null) {
                onClick.run();
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            Palette p = palette();
            Font font = Minecraft.getInstance().font;
            int x0 = getX();
            int y0 = getY();
            int x1 = x0 + width;
            int y1 = y0 + height;
            boolean hov = active && isHoveredOrFocused();

            int bg;
            int borderCol;
            int textCol;

            switch (variant) {
                case PRIMARY -> {
                    bg = hov ? p.vermilionHover() : p.vermilion();
                    borderCol = pulseHighlight ? p.amber() : (hov ? 0xAAFFF0C2 : p.border());
                    textCol = p.primaryText();
                    if (pulseHighlight) {
                        float pulse = 0.45f + 0.55f * Mth.sin(System.currentTimeMillis() * 0.005f);
                        int glowAlpha = Math.round(pulse * 120);
                        int glowCol = (glowAlpha << 24) | (p.amber() & 0x00FFFFFF);
                        drawBorder(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1, glowCol);
                    }
                    g.fill(x0, y0, x1, y1, bg);
                    drawBorder(g, x0, y0, x1, y1, borderCol);
                    g.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 2, 0x28FFFFFF);
                }
                case DANGER -> {
                    bg = hov ? 0x44C8544B : p.surfaceBg();
                    borderCol = hov ? p.danger() : p.border();
                    textCol = hov ? (isDarkTheme() ? 0xFFFFB8B2 : p.danger()) : p.muted();
                    g.fill(x0, y0, x1, y1, bg);
                    drawBorder(g, x0, y0, x1, y1, borderCol);
                }
                case TAB -> {
                    bg = selected ? (isDarkTheme() ? 0x26C9A853 : 0x289C221A)
                            : (hov ? p.surfaceHover() : p.surfaceBg());
                    borderCol = selected ? p.accent() : p.borderSubtle();
                    textCol = selected ? p.accent() : (hov ? p.text() : p.muted());
                    g.fill(x0, y0, x1, y1, bg);
                    drawBorder(g, x0, y0, x1, y1, borderCol);
                    if (selected) {
                        g.fill(x0 + 1, y1 - 2, x1 - 1, y1, p.accent());
                    }
                }
                case CHAPTER -> {
                    bg = selected ? (isDarkTheme() ? 0x26C9A853 : 0x269C221A)
                            : (hov ? p.surfaceHover() : p.surfaceBg());
                    borderCol = selected ? p.accent() : (hov ? p.border() : p.borderSubtle());
                    textCol = selected ? p.accent() : (hov ? p.text() : p.muted());
                    g.fill(x0, y0, x1, y1, bg);
                    drawBorder(g, x0, y0, x1, y1, borderCol);
                    if (selected) {
                        g.fill(x0, y0 + 1, x0 + 2, y1 - 1, p.vermilion());
                    }
                }
                default -> { // SECONDARY
                    bg = hov ? p.surfaceHover() : p.surfaceBg();
                    borderCol = hov ? p.accent() : p.border();
                    textCol = hov ? p.text() : (isDarkTheme() ? 0xFFD0C9BA : p.text());
                    g.fill(x0, y0, x1, y1, bg);
                    drawBorder(g, x0, y0, x1, y1, borderCol);
                }
            }

            if (!active) {
                textCol = p.muted();
            }

            String raw = getMessage().getString();
            if (variant == Variant.CHAPTER) {
                int rightReserve = dirtyDot ? 12 : 4;
                String shown = font.plainSubstrByWidth(raw, Math.max(12, width - 8 - rightReserve));
                int ty = y0 + (height - font.lineHeight) / 2;
                g.drawString(font, shown, x0 + 5, ty, textCol, false);
                if (dirtyDot) {
                    int dotY = y0 + (height - 4) / 2;
                    g.fill(x1 - 8, dotY, x1 - 4, dotY + 4, p.amber());
                }
            } else {
                String shown = font.plainSubstrByWidth(raw, Math.max(8, width - 6));
                int tw = font.width(shown);
                int tx = x0 + Math.max(2, (width - tw) / 2);
                int ty = y0 + (height - font.lineHeight) / 2;
                g.drawString(font, shown, tx, ty, textCol, false);
            }
        }
    }

    public static class CodexTextArea extends MultiLineEditBox {
        private boolean ink;
        private boolean draft;

        CodexTextArea draft() {
            draft=true;
            return ink();
        }

        CodexTextArea ink() {
            ink=true;
            return this;
        }

        public CodexTextArea(Font font, int x, int y, int width, int height, Component placeholder, Component narrationTitle) {
            super(font, x, y, width, height, placeholder, narrationTitle);
        }

        @Override
        protected void renderBorder(GuiGraphics g, int x, int y, int w, int h) {
            Palette p = palette();
            if (ink) {
                if (draft) return;
                g.fill(x, y, x+w, y+h, 0xFF253D38);
                g.fill(x, y, x+w, y+2, 0x55201E18);
                g.fill(x, y+h-1, x+w, y+h, isFocused()?0xFFA44930:0x99775235);
                for (int line=12;line<h-2;line+=9) g.fill(x+1,y+line,x+w-1,y+line+1,0x0BCBDBA6);
                for (int edge=0;edge<h;edge+=3) {
                    int d=1+((edge*5)%7)/2;
                    g.fill(x-d,y+edge,x,y+Math.min(h,edge+3),0xB2253D38);
                    g.fill(x+w,y+edge,x+w+4-d,y+Math.min(h,edge+3),0x90253D38);
                }
                return;
            }
            int borderCol = this.isFocused() ? p.editorFocusBorder() : p.editorBorder();
            g.fill(x, y, x + w, y + h, borderCol);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, p.editorBg());
        }

        public void scrollToLine(int lineIndex, int lineHeight) {
            double target = Math.max(0.0, lineIndex * (double) Math.max(1, lineHeight) - lineHeight);
            this.setScrollAmount(Math.min(this.getMaxScrollAmount(), target));
        }

        public void scrollToBottom() {
            this.setScrollAmount(this.getMaxScrollAmount());
        }
    }
}
