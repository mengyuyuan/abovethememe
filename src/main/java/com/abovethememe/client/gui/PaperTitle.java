package com.abovethememe.client.gui;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

import static com.abovethememe.client.gui.ThreadCanvas.*;

/** One local inscription. Repaint only when the selected paper changes. */
final class PaperTitle {
    private PaperTitle() {}
    private static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID,"dynamic/trait_title");
    private static final int W=432, H=92;
    private static String last="";
    private static boolean ready;

    static void draw(GuiGraphics g,PaperArt.Sheet sheet,String text,float opacity) {
        if (opacity<.03f || text.isEmpty()) return;
        if (!last.equals(text)) {
            last=text;
            try {
                ready=paint(text);
            } catch (RuntimeException | LinkageError | java.awt.AWTError unavailable) {
                ready=false;
            }
        }
        g.pose().pushPose();
        g.pose().translate(sheet.x(2*sheet.side(),0),sheet.cy(),0);
        g.pose().mulPose(Axis.ZP.rotation(-sheet.roll()));
        try {
            float s=sheet.scale();
            if (!ready) {
                var font=Minecraft.getInstance().font;
                int width=font.width(text);
                float scale=s*Math.min(1.26f,58f/Math.max(1,width));
                g.pose().scale(scale,scale,1);
                g.drawString(font,text,-width/2,-4,color(PEARL,opacity),false);
                return;
            }
            g.pose().scale(s*64/W,s*64/W,1);
            RenderSystem.enableBlend();
            g.setColor(1,1,1,opacity);
            g.blit(ID,-W/2,-H/2,W,H,0f,0f,W,H,W,H);
            g.setColor(1,1,1,1);
            RenderSystem.disableBlend();
        } finally {
            g.pose().popPose();
        }
    }

    private static boolean paint(String text) {
        Font font=null;
        for (String family:new String[]{"KaiTi","STKaiti","Kaiti SC","Noto Serif CJK SC","FangSong","Serif"}) {
            Font probe=new Font(family,Font.PLAIN,81);
            if (!probe.getFamily().equalsIgnoreCase("Dialog") && probe.canDisplayUpTo(text)==-1) {
                font=probe;
                break;
            }
        }
        if (font==null) return false;
        var canvas=new BufferedImage(W,H,BufferedImage.TYPE_INT_ARGB);
        var g=canvas.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            var run=font.createGlyphVector(g.getFontRenderContext(),text);
            int count=run.getNumGlyphs();
            for (int i=1;i<count;i++) {
                var pos=run.getGlyphPosition(i);
                pos.setLocation(pos.getX()+i*(count<=3?14:7),pos.getY());
                run.setGlyphPosition(i,pos);
            }
            var shape=run.getOutline();
            var box=shape.getBounds2D();
            if (box.isEmpty()) return false;
            double size=Math.min((W-15)/box.getWidth(),(H-14)/box.getHeight());
            size=Math.min(size,1.16);
            g.translate(W*.5,H*.5);
            g.scale(size,size);
            g.translate(-box.getCenterX(),-box.getCenterY());
            g.setPaint(new GradientPaint(0,(float)box.getMinY(),new Color(0xFFF0CC),0,
                    (float)box.getMaxY(),new Color(0xDFEEFF)));
            g.fill(shape);
            g.setStroke(new java.awt.BasicStroke(1.35f,java.awt.BasicStroke.CAP_ROUND,java.awt.BasicStroke.JOIN_ROUND));
            g.draw(shape);
        } finally {
            g.dispose();
        }
        var pixels=new NativeImage(W,H,false);
        for (int y=0;y<H;y++) for (int x=0;x<W;x++) {
            int c=canvas.getRGB(x,y);
            // Use light RGB in the transparent fringe too, so linear filtering preserves hairlines.
            pixels.setPixelRGBA(x,y,c==0 ? 0x00FFFFFF : (c&0xFF00FF00)|((c&255)<<16)|((c>>>16)&255));
        }
        var texture=new DynamicTexture(pixels);
        texture.setFilter(true,false);
        Minecraft.getInstance().getTextureManager().register(ID,texture);
        return true;
    }
}
