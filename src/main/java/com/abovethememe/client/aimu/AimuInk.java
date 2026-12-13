package com.abovethememe.client.aimu;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;

/** One small atlas shared by all wearers. Separate ink, gilding and spent outline strips. */
final class AimuInk {
    private AimuInk() {}
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "dynamic/aimu_ink");
    private static final int W = 256, H = 144;
    private static boolean ready;

    static void prepare() {
        if (ready) return;
        BufferedImage image = new BufferedImage(W, H*3, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            paint(g);
        } finally {
            g.dispose();
        }
        var pixels = new NativeImage(W,H*3,false);
        for (int y=0; y<H*3; ++y) {
            for (int x=0; x<W; ++x) {
                int c = image.getRGB(x,y);
                pixels.setPixelRGBA(x,y,(c & 0xff00ff00) | ((c & 255) << 16) | ((c >> 16) & 255));
            }
        }
        Minecraft.getInstance().getTextureManager().register(ID, new DynamicTexture(pixels));
        ready = true;
    }

    private static void paint(Graphics2D g) {
        var heart = new Path2D.Float();
        heart.moveTo(128,43);
        heart.curveTo(113,11,73,20,72,52);
        heart.curveTo(70,81,108,93,128,124);
        heart.curveTo(144,99,184,80,184,51);
        heart.curveTo(184,18,143,12,128,43);
        heart.closePath();
        outline(g,heart,12,0x39260f15);
        outline(g,heart,6,0xef300f17);
        g.setPaint(new GradientPaint(95,19,new Color(0xb42d3c),154,113,new Color(0x410d1c)));
        g.fill(heart);
        var shade = new Path2D.Float();
        shade.moveTo(128,43);
        shade.curveTo(149,17,172,27,178,47);
        shade.curveTo(183,70,145,94,129,112);
        shade.curveTo(144,73,143,54,128,43);
        g.setPaint(new GradientPaint(125,42,new Color(0x520b20),168,58,new Color(0x992333)));
        g.fill(shade);

        for (int side : new int[]{1,-1}) {
            var save = g.getTransform();
            g.translate(128,0);
            g.scale(side,1);
            var vein = new Path2D.Float();
            vein.moveTo(35,87);
            vein.curveTo(58,60,76,77,91,58);
            vein.lineTo(102,56);
            vein.lineTo(120,40);
            vein.moveTo(61,72);
            vein.lineTo(76,84);
            vein.lineTo(92,82);
            vein.lineTo(107,92);
            vein.moveTo(85,63);
            vein.lineTo(82,48);
            vein.lineTo(91,41);
            outline(g,vein,3,0xb4591626);
            g.setTransform(save);
        }
        stroke(g,4,0xb94b0e19,129,44,117,56,128,70,120,89,129,118);
        stroke(g,3,0xb94b0e19,124,66,102,68,96,84);
        g.translate(0,H);
        stroke(g,2.8f,0xffebba72,128,40,118,56,128,70,121,89,129,119);
        stroke(g,1.7f,0xffefbd74,126,68,103,69,96,84);
        stroke(g,1.7f,0xffefbd74,122,88,146,72,149,59,161,54);
        stroke(g,1.4f,0xffc29157,149,60,141,50,147,38);
        stroke(g,1.4f,0xffefc68a,106,69,95,56,82,53);
        stroke(g,1.5f,0xffd99a55,122,105,110,94,96,89,88,80);
        var glint = new Path2D.Float();
        glint.moveTo(78,56);
        glint.curveTo(78,25,110,18,124,42);
        glint.moveTo(133,45);
        glint.curveTo(142,24,164,24,173,36);
        glint.moveTo(177,58);
        glint.curveTo(171,79,147,90,130,114);
        outline(g,glint,2.4f,0xfff1bc76);
        stroke(g,2,0xfffbe5b9,87,42,96,35,104,35);
        g.translate(0,H);
        outline(g,heart,8,0x802b262a);
        outline(g,heart,4,0xe0988a83);
        outline(g,glint,1.8f,0xc4ddd5ce);
    }

    private static void stroke(Graphics2D g, float width, int argb, int... points) {
        var line = new Path2D.Float();
        line.moveTo(points[0],points[1]);
        for (int i=2; i<points.length; i+=2) line.lineTo(points[i],points[i+1]);
        outline(g,line,width,argb);
    }

    private static void outline(Graphics2D g, Path2D.Float path, float width, int argb) {
        g.setColor(new Color(argb,true));
        g.setStroke(new BasicStroke(width,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.draw(path);
    }
}
