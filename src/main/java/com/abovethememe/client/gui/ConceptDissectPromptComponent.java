package com.abovethememe.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

/**
 * Create-mod ("机械动力") inspired inventory keycap prompts and hold-to-dissect progress bar
 * tooltip components for the Concept Knife system.
 */
public final class ConceptDissectPromptComponent {

    private ConceptDissectPromptComponent() {
    }

    public record Data(String keyLabel, float progress, boolean holding) implements TooltipComponent {
    }

    public record ModifierBarData(boolean shiftDown, boolean ctrlDown, boolean hasControlsTab)
            implements TooltipComponent {
    }

    private static int measureKeycapWidth(Font font, String label) {
        return Math.max(11, font.width(label) + 6);
    }

    private static int drawKeycap(Font font, GuiGraphics g, int x, int y, String label,
                                  int bgCol, int borderHiCol, int borderLoCol, int textCol) {
        int textW = font.width(label);
        int kw = Math.max(11, textW + 6);
        int kh = 10;

        g.fill(x + 1, y + 1, x + kw - 1, y + kh - 1, bgCol);
        // Subtle 3D keycap bevel: top/left brighter, bottom/right deeper
        g.fill(x, y, x + kw, y + 1, borderHiCol);
        g.fill(x, y + 1, x + 1, y + kh, borderHiCol);
        g.fill(x + 1, y + kh - 1, x + kw, y + kh, borderLoCol);
        g.fill(x + kw - 1, y + 1, x + kw, y + kh - 1, borderLoCol);

        int tx = x + (kw - textW) / 2;
        g.drawString(font, label, tx, y + 1, textCol, false);
        return kw;
    }

    private static int lerpRgb(int c0, int c1, float t) {
        int r0 = (c0 >>> 16) & 0xFF, g0 = (c0 >>> 8) & 0xFF, b0 = c0 & 0xFF;
        int r1 = (c1 >>> 16) & 0xFF, g1 = (c1 >>> 8) & 0xFF, b1 = c1 & 0xFF;
        return 0xFF000000
                | (Math.round(Mth.lerp(t, r0, r1)) << 16)
                | (Math.round(Mth.lerp(t, g0, g1)) << 8)
                | Math.round(Mth.lerp(t, b0, b1));
    }

    public static final class Renderer implements ClientTooltipComponent {
        private static final String PREFIX = "按住 ";
        private static final String SUFFIX = " 解构概念";

        private final Data data;

        public Renderer(Data data) {
            this.data = data;
        }

        @Override
        public int getHeight() {
            return 17;
        }

        @Override
        public int getWidth(Font font) {
            int rowW = font.width(PREFIX) + measureKeycapWidth(font, data.keyLabel()) + font.width(SUFFIX);
            return Math.max(124, rowW);
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics g) {
            int w = getWidth(font);
            boolean holding = data.holding();
            float p = Mth.clamp(data.progress(), 0.0f, 1.0f);

            int cx = x;
            g.drawString(font, PREFIX, cx, y + 2, holding ? 0xFFFFFFFF : 0xFFA8A4B8, false);
            cx += font.width(PREFIX);

            cx += drawKeycap(
                    font, g, cx, y + 1, data.keyLabel(),
                    holding ? 0xDD2A6078 : 0xCC121622,
                    holding ? 0xFFFFFFFF : 0xEE9BE8FF,
                    holding ? 0xFFFFFFFF : 0xDD66EEFF,
                    holding ? 0xFFFFFFFF : 0xFFE8FAFF
            );

            g.drawString(font, SUFFIX, cx, y + 2, holding ? 0xFFFFFFFF : 0xFF8BE4FF, false);

            // Create-style sleek horizontal progress bar track + cyan-to-gold gradient fill
            int barY = y + 12;
            g.fill(x, barY, x + w, barY + 4, 0x77435B78);
            g.fill(x + 1, barY + 1, x + w - 1, barY + 3, 0x99101520);

            int innerW = Math.max(0, w - 2);
            int fillW = Math.round(innerW * p);
            if (fillW > 0) {
                int segments = Math.min(fillW, 24);
                for (int i = 0; i < segments; i++) {
                    int sx0 = x + 1 + (i * fillW) / segments;
                    int sx1 = x + 1 + ((i + 1) * fillW) / segments;
                    if (sx1 <= sx0) {
                        continue;
                    }
                    float t = ((i + 0.5f) / Math.max(1, segments)) * p;
                    int segCol = lerpRgb(0x66EEFF, 0xC9A853, t);
                    g.fill(sx0, barY + 1, sx1, barY + 3, segCol);
                }
                // Crisp top sheen along filled portion
                g.fill(x + 1, barY + 1, x + 1 + fillW, barY + 2, 0xAAFFFFFF);
                // Bright 2px leading-edge spark tip
                int sparkX0 = Math.max(x + 1, x + 1 + fillW - 2);
                g.fill(sparkX0, barY + 1, x + 1 + fillW, barY + 3, 0xFFFFFFFF);
            }
        }
    }

    public static final class ModifierBarRenderer implements ClientTooltipComponent {
        private static final String HOLD = "按住 ";
        private static final String SHIFT_LABEL = "Shift";
        private static final String SHIFT_SUFFIX = " 查看概要";
        private static final String GAP = "  ";
        private static final String CTRL_LABEL = "Ctrl";
        private static final String CTRL_SUFFIX = " 查看按键";

        private final ModifierBarData data;

        public ModifierBarRenderer(ModifierBarData data) {
            this.data = data;
        }

        @Override
        public int getHeight() {
            return 13;
        }

        @Override
        public int getWidth(Font font) {
            int w = font.width(HOLD) + measureKeycapWidth(font, SHIFT_LABEL) + font.width(SHIFT_SUFFIX);
            if (data.hasControlsTab()) {
                w += font.width(GAP) + font.width(HOLD) + measureKeycapWidth(font, CTRL_LABEL) + font.width(CTRL_SUFFIX);
            }
            return w;
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics g) {
            boolean shift = data.shiftDown();
            boolean ctrl = data.ctrlDown();

            int cx = x;
            g.drawString(font, HOLD, cx, y + 2, shift ? 0xFFE4E0D6 : 0xFF8A8478, false);
            cx += font.width(HOLD);

            cx += drawKeycap(
                    font, g, cx, y + 1, SHIFT_LABEL,
                    shift ? 0xDD4C3812 : 0xBB16131C,
                    shift ? 0xFFFFF0C2 : 0xAA9C844A,
                    shift ? 0xFFC9A853 : 0x886A5934,
                    shift ? 0xFFFFFFFF : 0xFFC9A853
            );

            g.drawString(font, SHIFT_SUFFIX, cx, y + 2, shift ? 0xFFFFE6A8 : 0xFF8A8478, false);
            cx += font.width(SHIFT_SUFFIX);

            if (data.hasControlsTab()) {
                cx += font.width(GAP);
                g.drawString(font, HOLD, cx, y + 2, ctrl ? 0xFFE4F9FF : 0xFF8A8478, false);
                cx += font.width(HOLD);

                cx += drawKeycap(
                        font, g, cx, y + 1, CTRL_LABEL,
                        ctrl ? 0xDD1A485C : 0xBB16131C,
                        ctrl ? 0xFFFFFFFF : 0xAA4D8D9E,
                        ctrl ? 0xFF7BE8FF : 0x8835616E,
                        ctrl ? 0xFFFFFFFF : 0xFF7BE8FF
                );

                g.drawString(font, CTRL_SUFFIX, cx, y + 2, ctrl ? 0xFF7BE8FF : 0xFF8A8478, false);
            }
        }
    }
}
