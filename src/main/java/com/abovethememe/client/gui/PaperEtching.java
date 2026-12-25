package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.PaperContent;

import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.Random;

/** The ink is derived from the paper, never from a preview entity or from its saved model. */
final class PaperEtching {
    private static final int NAVY=0x192E45, GOLD=0xAA7335, WHITE=0xFFF9E2;
    private static final int[] INKS={0x343976,0x1A537B,0x512581,0x085463,0x713E22,0x6D316E,
            0x1C4D40,0x8F3B1B,0x343484,0x22427D,0x512C89,0x83283E};
    private final Graphics2D g;
    private final int ink;
    private final Random random;

    private PaperEtching(Graphics2D g,PaperContent text) {
        this.g=g;
        ink=ink(text);
        random=new Random(text.hashCode()*733L);
    }

    static BufferedImage paint(PaperContent text) {
        var image=new BufferedImage(512,768,BufferedImage.TYPE_INT_ARGB);
        var g=image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            var pen=new PaperEtching(g,text);
            pen.paper();
            pen.whorl();
            pen.lights();
        } finally {
            g.dispose();
        }
        return image;
    }

    private void pen(int rgb,int alpha,float size) {
        g.setColor(new Color((alpha<<24)|rgb,true));
        g.setStroke(new BasicStroke(size,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
    }

    private static Path2D shape(int... xy) {
        var p=new Path2D.Float();
        p.moveTo(xy[0],xy[1]);
        for (int i=2;i<xy.length;i+=2) p.lineTo(xy[i],xy[i+1]);
        p.closePath();
        return p;
    }

    private void diamond(int x,int y,int w,int h) {
        g.fill(shape(x,y-h,x+w,y,x,y+h,x-w,y));
    }

    private void paper() {
        // Rough deckle, a little brass on the reverse, and the shadow of a dog-ear.
        var rim=shape(4,13,86,8,172,10,230,6,424,8,451,6,503,60,505,166,500,174,505,181,503,387,
                506,452,505,563,501,641,442,644,410,641,393,647,241,644,189,648,111,644,
                43,649,10,645,7,562,9,415,5,270,11,258,6,251);
        g.translate(3,5);
        pen(0x603B21,200,6);
        g.fill(rim);
        g.draw(rim);
        g.translate(-3,-5);
        g.setPaint(new GradientPaint(71,24,new Color(0xFFFFF0),382,650,new Color(0xEBD5AA)));
        g.fill(rim);
        pen(0xFFE4A6,255,5);
        g.draw(rim);
        g.setClip(rim);
        for(int i=0;i<2600;i++) {
            int x=random.nextInt(512),y=random.nextInt(655);
            g.setColor(i%3==0?new Color(0x19FFFDF9,true):new Color(0x0F856444,true));
            g.fillRect(x,y,1+random.nextInt(9),1+random.nextInt(3));
        }
        // Light creases and interrupted metallic leaf along the torn edge.
        g.setPaint(new GradientPaint(0,0,new Color(0x4653290F,true),50,0,new Color(0x0053290F,true)));
        g.fillRect(0,0,50,656);
        g.setPaint(new GradientPaint(380,0,new Color(0x0053290F,true),510,0,new Color(0x606A421B,true)));
        g.fillRect(380,0,132,656);
        for(int y:new int[]{159,501}) {
            g.setPaint(new GradientPaint(0,y-20,new Color(0x00412807,true),0,y,new Color(0x19412807,true)));
            g.fillRect(0,y-20,512,20);
            pen(0xFFFBDB,160,2);
            g.drawLine(0,y+1,512,y+1);
        }
        for (int i=0;i<2;i++) {
            pen(GOLD,165,2);
            g.drawLine(27,96,27,552);
            g.drawLine(34,190,34,452);
            pen(ink,178,3);
            g.drawLine(26,61,26,119);
            g.drawLine(26,530,26,584);
            diamond(26,125,4,8);
            diamond(26,524,4,8);
            pen(GOLD,235,3);
            g.drawLine(53,35,215,35);
            g.drawLine(297,35,459,35);
            diamond(256,35,12,12);
            diamond(230,35,4,4);
            diamond(282,35,4,4);
            g.rotate(Math.PI,256,328);
        }
        for (int x:new int[]{26,486}) {
            pen(NAVY,255,3);
            diamond(x,328,14,25);
            pen(0xF7C373,255,2);
            diamond(x,328,10,18);
            pen(WHITE,255,2);
            diamond(x,328,5,10);
        }
        pen(0x613306,55,2);
        g.fill(shape(447,9,436,82,511,67));
        g.setPaint(new GradientPaint(441,69,new Color(0xDBC28B),481,29,new Color(0xFFFEF1)));
        g.fill(shape(449,7,443,68,503,60));
        pen(GOLD,192,2);
        g.drawLine(444,68,504,60);
        g.drawLine(444,68,450,8);
        g.setClip(null);
    }

    static int ink(PaperContent text) {
        return INKS[Math.floorMod(text.tone(),INKS.length)];
    }

    private void whorl() {
        var old=g.getTransform();
        g.translate(256,305);
        g.setPaint(new RadialGradientPaint(0,0,207,new float[]{0,.48f,1},new Color[]{
                new Color(0x9B000000|ink,true),new Color(0x24000000|ink,true),new Color(ink,true)}));
        g.fillOval(-207,-207,414,414);
        // Broken streams of ink rather than radial tick marks. The centre is the only seal.
        for (int i=0;i<78;i++) {
            double a=random.nextDouble()*Math.PI*2;
            double r=18+random.nextDouble()*87;
            double extent=.7+random.nextDouble()*2.4;
            var p=new Path2D.Double();
            for(int j=0;j<=36;j++) {
                double t=j/36d, angle=a+t*extent, radius=r*(1.45-.61*t);
                double x=Math.cos(angle)*radius, y=Math.sin(angle)*radius;
                if(j==0)p.moveTo(x,y);else p.lineTo(x,y);
            }
            pen(i%7==0?GOLD:ink,45+random.nextInt(104),i%8==0?5:1.8f);
            g.draw(p);
        }
        for(int i=0;i<6;i++) {
            pen(i%2==0?ink:GOLD,213,i%3==0?4:2);
            g.drawArc(-107,-107,214,214,i*60+3,51);
            pen(GOLD,207,3);
            g.drawArc(-151,-151,302,302,i*60,46);
        }
        pen(ink,114,1.5f);
        g.drawOval(-157,-157,314,314);
        for(int i=0;i<8;i++) {
            pen(ink,222,2);
            diamond(0,158,7,i%2==0?19:11);
            pen(0xF4BB62,255,2);
            diamond(0,158,4,7);
            g.rotate(Math.PI/4);
        }
        for(int i=0;i<2;i++) {
            pen(ink,176,2);
            g.drawLine(171,0,206,0);
            diamond(194,0,5,5);
            pen(GOLD,175,2);
            g.drawLine(174,-9,208,-9);
            g.drawLine(176,9,202,9);
            g.rotate(Math.PI);
        }
        for(int i=0;i<220;i++){
            double a=random.nextDouble()*Math.PI*2;
            int r=98+random.nextInt(106);
            pen(i%2==0?ink:GOLD,68+random.nextInt(105),1);
            int x=(int)(Math.cos(a)*r),y=(int)(Math.sin(a)*r);
            int w=1+random.nextInt(4);
            g.fillRect(x,y,w,w);
        }
        g.setPaint(new RadialGradientPaint(0,0,99,new float[]{0,.42f,.78f,1},new Color[]{
                new Color(0x0A1020),new Color(NAVY),new Color(ink),new Color(ink,true)}));
        g.fillOval(-99,-99,198,198);
        for (int i=0;i<85;i++) {
            double a=random.nextDouble()*6.283;
            int r=random.nextInt(91);
            pen(WHITE,70+random.nextInt(155),1);
            int k=random.nextInt(3)+1;
            g.fillRect((int)(r*Math.cos(a)),(int)(r*Math.sin(a)),k,k);
        }
        pen(0xFFD894,190,2);
        g.draw(shape(0,-84,47,0,0,84,-47,0));
        g.draw(shape(0,-66,63,0,0,66,-63,0));
        pen(0xFFF4B9,235,2);
        g.fill(shape(0,-88,9,-10,50,0,9,10,0,88,-9,10,-50,0,-9,-10));
        g.setTransform(old);
    }

    // The empty strip of the paper atlas holds a flare, a soft halo and a section of the orbit.
    private void lights() {
        g.setPaint(new RadialGradientPaint(54,711,53,new float[]{0,.17f,.55f,1},new Color[]{
                Color.WHITE,new Color(0x99FFF5CD,true),new Color(0x29FFF7D9,true),new Color(0x00FFFFFF,true)}));
        g.fillOval(1,658,106,106);
        pen(0xFFF9DF,255,1);
        g.fill(shape(54,658,59,704,92,711,59,717,54,764,48,717,16,711,48,704));
        g.setPaint(new RadialGradientPaint(166,711,52,new float[]{0,.27f,.72f,1},new Color[]{
                Color.WHITE,new Color(0xA0FFFFFF,true),new Color(0x21FFFFFF,true),new Color(0x00FFFFFF,true)}));
        g.fillOval(114,659,104,104);
        int smoke=0x0C1A38;
        g.setPaint(new LinearGradientPaint(0,658,0,764,
                new float[]{0,.22f,.29f,.42f,.64f,.78f,1},new Color[]{
                new Color(ink,true),new Color(0x25000000|ink,true),new Color(0x54000000|ink,true),
                new Color(0xB5000000|smoke,true),new Color(0xAC000000|smoke,true),
                new Color(0x37000000|ink,true),new Color(ink,true)}));
        g.fillRect(234,658,32,106);
        pen(0xD2FCFF,196,2);
        g.drawLine(234,681,266,681);
        pen(0xFFF3BD,230,2);
        g.drawLine(234,742,266,742);
        g.setPaint(new LinearGradientPaint(0,658,0,764,new float[]{0,.38f,.48f,.52f,.68f,1},new Color[]{
                new Color(0x00FFFFFF,true),new Color(0x5EBFE5FF,true),Color.WHITE,Color.WHITE,
                new Color(0x45F1FCFF,true),new Color(0x00FFFFFF,true)}));
        g.fillRect(300,658,20,106);
    }
}
