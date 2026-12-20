package com.abovethememe.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

/**
 * Inventory shortcut hints and the thread that lifts a stack out of its slot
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
            float p = Mth.clamp(data.progress(),0,1);
            var c=new ThreadCanvas(g,font,ThreadCanvas.clock()%600000,false);
            int tone=holding?ThreadCanvas.WARM:ThreadCanvas.SILVER;
            c.text(PREFIX+data.keyLabel()+SUFFIX,x+1,y+1,tone,holding?1:.86f);
            var path=new ThreadCanvas.Silk(x+2,y+13,x+w-3,y+13,1.2f*ThreadCanvas.sin(c.time*1.5f));
            c.silk(path,0,1,ThreadCanvas.SILVER,.41f,.65f,false,0);
            c.silk(path,0,p,ThreadCanvas.WARM,1,1.2f,true,0);
            c.splinter(path.atX(p),path.atY(p),-.96f,2.55f,1.08f,.22f,tone,.98f);
            if (p>0) c.glint(path.atX(p),path.atY(p),4,ThreadCanvas.WARM,1);
            c.submit();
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
