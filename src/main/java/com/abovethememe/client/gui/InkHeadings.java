package com.abovethememe.client.gui;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static com.abovethememe.client.gui.ThreadCanvas.*;

/** Reusable brush glyphs. Layout is independent from rasterisation and never blocks on system fonts. */
final class InkHeadings {
    private InkHeadings() {}
    record Letter(String value, float x, float y, float size, int tint) {}
    private static final String ALPHABET=alphabet(
            "世间实录删改天地法则预演言出随手稿宇宙典目录生物志方摹本朱批题记校样候晓无事落笔残卷书签异闻立区因果修订精合",
            "赐予原有阵营中退为背景我的友军称号掉弹幕结局同伴旁观者收作成页抹去回到来处不可破坏触发剧永续补货未印",
            "引雷烈焰吸血甲沉重轻盈朽食用消耗归位防毁注写还清除存在活命数已尽此刻更替重现听从意愿干涉改易复原撤回",
            "感知钟身院角乙甲真名场域留痕时光万象故事情节招式增益减速状态取舍尘封墨迹聚散空升雨夜昼雪日月引力",
            "伤害和平混战低高重力如常流转长晴空暴止允许开启生成保留品摔火蔓延模组感染扩散意志双倍半水木石金",
            "天地人牛羊狼猫猪鸡马龙玩家村民蜘蛛僵尸苦怕母末影骷髅凋零你我他它受降临消失下一节转写余音真相附着解开就绪多返选句读禁止减雷");
    private static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID,"dynamic/ink_letters");
    private static final int TILE=60,COLS=20,SIDE=TILE*COLS;
    private static CompletableFuture<BufferedImage> pending;
    private static boolean finished,ready;

    private static String alphabet(String... lines) {
        StringBuilder result=new StringBuilder();
        String.join("",lines).codePoints().distinct().forEach(result::appendCodePoint);
        return result.toString();
    }

    static void warm() {
        if (finished || pending!=null) return;
        pending=CompletableFuture.supplyAsync(()->{
            try { return paint(); }
            catch (RuntimeException | LinkageError | java.awt.AWTError missing) { return null; }
        });
    }

    static void draw(GuiGraphics g,List<Letter> letters) {
        if(letters.isEmpty()) return;
        warm();
        if (!finished && pending.isDone()) {
            finished=true;
            var sheet=pending.getNow(null);
            pending=null;
            if(sheet!=null) {
                var pixels=new NativeImage(SIDE,SIDE,false);
                for (int y=0;y<SIDE;y++) for (int x=0;x<SIDE;x++) {
                    int c=sheet.getRGB(x,y);
                    pixels.setPixelRGBA(x,y,c==0 ? 0x00FFFFFF : c);
                }
                var texture=new DynamicTexture(pixels);
                texture.setFilter(true,false);
                Minecraft.getInstance().getTextureManager().register(ID,texture);
                ready=true;
            }
        }
        RenderSystem.enableBlend();
        try {
            for (var e:letters) {
                int tint=e.tint;
                if ((tint>>>24)<8) continue;
                int i=ready?ALPHABET.indexOf(e.value):-1;
                g.pose().pushPose();
                g.pose().translate(e.x-e.size*.5f,e.y-e.size*.5f,0);
                if (i<0 || i>=COLS*COLS) {
                    float s=e.size/10;
                    g.pose().scale(s,s,1);
                    g.setColor(1,1,1,1);
                    g.drawString(Minecraft.getInstance().font,e.value,0,1,tint,true);
                } else {
                    float s=e.size/TILE;
                    int u=i%COLS*TILE,v=i/COLS*TILE;
                    g.pose().scale(s,s,1);
                    g.setColor(((tint>>16)&255)/255f,((tint>>8)&255)/255f,(tint&255)/255f,(tint>>>24)/255f);
                    g.blit(ID,0,0,TILE,TILE,(float)u,(float)v,TILE,TILE,SIDE,SIDE);
                }
                g.pose().popPose();
            }
        } finally {
            g.setColor(1,1,1,1);
            RenderSystem.disableBlend();
        }
    }

    private static BufferedImage paint() {
        Font font=null;
        for (String name:new String[]{"KaiTi","STKaiti","Kaiti SC","FangSong","Noto Serif CJK SC","Serif"}) {
            Font face=new Font(name,Font.PLAIN,51);
            if (!face.getFamily().equalsIgnoreCase("Dialog") && face.canDisplayUpTo(ALPHABET)<0) {
                font=face;
                break;
            }
        }
        if (font==null) return null;
        var canvas=new BufferedImage(SIDE,SIDE,BufferedImage.TYPE_INT_ARGB);
        var g=canvas.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            var run=font.createGlyphVector(g.getFontRenderContext(),ALPHABET);
            var glow=new java.awt.BasicStroke(4.8f,java.awt.BasicStroke.CAP_ROUND,java.awt.BasicStroke.JOIN_ROUND);
            var line=new java.awt.BasicStroke(1.2f,java.awt.BasicStroke.CAP_ROUND,java.awt.BasicStroke.JOIN_ROUND);
            for(int i=0;i<run.getNumGlyphs() && i<COLS*COLS;i++) {
                var glyph=run.getGlyphOutline(i);
                var box=glyph.getBounds2D();
                var origin=g.getTransform();
                g.translate((i%COLS+.5)*TILE,(i/COLS+.5)*TILE);
                double scale=Math.min(1.12,(TILE-8)/Math.max(1,Math.max(box.getWidth(),box.getHeight())));
                g.scale(scale,scale);
                g.translate(-box.getCenterX(),-box.getCenterY());
                g.setStroke(glow);
                g.setColor(new Color(0x87080808,true));
                g.draw(glyph);
                g.setColor(Color.WHITE);
                g.setStroke(line);
                g.fill(glyph);
                g.draw(glyph);
                g.setTransform(origin);
            }
        } finally { g.dispose(); }
        return canvas;
    }
}
