package com.abovethememe.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.network.chat.Component;

/** Editable ink on the same leaves as the rest of the manuscript. */
final class AuthorUiStyle {
    private AuthorUiStyle() {}

    static final class CodexTextArea extends MultiLineEditBox {
        private boolean ruled;

        CodexTextArea ink() {
            ruled=true;
            return this;
        }

        public CodexTextArea(Font font, int x, int y, int width, int height, Component placeholder, Component narrationTitle) {
            super(font, x, y, width, height, placeholder, narrationTitle);
        }

        @Override
        protected void renderBorder(GuiGraphics g, int x, int y, int w, int h) {
            if (!ruled) return;
            var c=new ThreadCanvas(g,net.minecraft.client.Minecraft.getInstance().font,ThreadCanvas.clock()%600000);
            float mid=x+w*.5f;
            InkArt.veil(c,mid,y+h*.5f,w*.92f,h*1.12f,ThreadCanvas.INK,.46f);
            for (int line=12;line<h-2;line+=9) {
                c.fade(x,y+line,mid,y+line,.54f,ThreadCanvas.SILVER,.025f,.19f);
                c.fade(mid,y+line,x+w,y+line,.54f,ThreadCanvas.SILVER,.19f,.025f);
            }
            int tone=isFocused()?ThreadCanvas.WARM:ThreadCanvas.SILVER;
            c.fade(x,y+h,mid,y+h,.8f,tone,.05f,.67f);
            c.fade(mid,y+h,x+w,y+h,.8f,tone,.67f,.05f);
            if (isFocused()) c.glint(x+3,y+h,2.2f,ThreadCanvas.WARM,.91f);
            c.submit();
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
