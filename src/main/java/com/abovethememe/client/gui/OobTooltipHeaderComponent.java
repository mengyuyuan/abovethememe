package com.abovethememe.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

public final class OobTooltipHeaderComponent {

    private OobTooltipHeaderComponent() {
    }

    public record Data(String code, String tierLabel, String depthLabel, int accentRgb, boolean hasBladeCut)
            implements TooltipComponent {
    }

    public static final class Renderer implements ClientTooltipComponent {
        private final Data data;

        public Renderer(Data data) {
            this.data = data;
        }

        @Override
        public int getHeight() {
            return 20;
        }

        @Override
        public int getWidth(Font font) {
            int badgeW = font.width(data.tierLabel()) + 8;
            int codeW = font.width(data.code());
            int depthW = data.depthLabel().isEmpty() ? 0 : font.width(data.depthLabel()) + 10;
            return Math.max(178, badgeW + codeW + depthW + 18);
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics g) {
            int w = getWidth(font);
            int rgb = data.accentRgb() & 0x00FFFFFF;
            int badgeBg = 0x44000000 | rgb;
            int badgeBorder = 0xDD000000 | rgb;
            int badgeW = font.width(data.tierLabel()) + 8;

            // Top OOB hairline
            g.fill(x, y + 1, x + w, y + 2, 0x55C9A853);

            // Tier badge pill
            g.fill(x, y + 4, x + badgeW, y + 15, badgeBg);
            g.fill(x, y + 4, x + badgeW, y + 5, badgeBorder);
            g.fill(x, y + 14, x + badgeW, y + 15, badgeBorder);
            g.fill(x, y + 4, x + 1, y + 15, badgeBorder);
            g.fill(x + badgeW - 1, y + 4, x + badgeW, y + 15, badgeBorder);
            g.drawString(font, data.tierLabel(), x + 4, y + 6, 0xFFF2ECE0, false);

            // OOB item code
            g.drawString(font, data.code(), x + badgeW + 6, y + 6, 0xFFC9A853, false);

            // Right-aligned info depth label
            if (!data.depthLabel().isEmpty()) {
                int dw = font.width(data.depthLabel());
                g.drawString(font, data.depthLabel(), x + w - dw - 4, y + 6, 0xFF8A8478, false);
            }

            // Bottom subtle divider
            g.fill(x, y + 17, x + w, y + 18, 0x662C2C2C);
            g.fill(x, y + 17, x + Math.min(w, badgeW + 24), y + 18, 0xAA000000 | rgb);

            // "Thickness-less Seam" visual cut mark on Concept Blade
            if (data.hasBladeCut()) {
                int cx = x + w - 9;
                for (int i = 0; i < 6; i++) {
                    g.fill(cx + i, y + 6 - i, cx + i + 2, y + 7 - i, 0xFF000000);
                    g.fill(cx + i + 1, y + 5 - i, cx + i + 2, y + 6 - i, 0xCC9B8ABF);
                }
            }
        }
    }
}
