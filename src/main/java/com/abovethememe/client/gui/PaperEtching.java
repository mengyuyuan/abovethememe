package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.PaperContent;

import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.Random;

/** The ink is derived from the paper, never from a preview entity or from its saved model. */
final class PaperEtching {
    private static final int NAVY=0x192E45, GOLD=0xAA7335, WHITE=0xFFF9E2;
    private static final int[] INKS={0x3B4A97,0x326595,0x6336A2,0x096673,0x8A4C2A,0x844B88,
            0x266652,0xA14A24,0x46469D,0x2E5F93,0x6E47A5,0x933448};
    private final Graphics2D g;
    private final PaperContent text;
    private final int ink;
    private final Random random;

    private PaperEtching(Graphics2D g,PaperContent text) {
        this.g=g;
        this.text=text;
        ink=ink(text);
        random=new Random(text.title().hashCode()*37L+text.key().hashCode());
    }

    static BufferedImage paint(PaperContent text) {
        var image=new BufferedImage(512,768,BufferedImage.TYPE_INT_ARGB);
        var g=image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            var pen=new PaperEtching(g,text);
            pen.paper();
            pen.engrave();
            pen.star();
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
        for(int y:new int[]{145,409,565}) {
            g.setPaint(new GradientPaint(0,y-14,new Color(0x003F2114,true),0,y,new Color(0x135E3B14,true)));
            g.fillRect(0,y-14,512,14);
            pen(0xFFFFF1,123,2);
            g.drawLine(0,y+1,510,y+1);
        }
        pen(GOLD,156,2);
        g.drawRect(21,24,467,604);
        pen(ink,175,3);
        g.drawLine(32,43,32,604);
        g.drawLine(478,42,478,607);
        for(int xx:new int[]{32,478}) for(int yy:new int[]{40,608}) {
            diamond(xx,yy,8,12);
            g.drawLine(xx,yy,xx+(xx==32?23:-23),yy);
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

    private void engrave() {
        pen(ink,255,1);
        g.fill(shape(53,10,120,9,120,124,87,106,53,125));
        pen(0xFFD686,255,3);
        g.draw(shape(87,33,108,64,87,95,66,64));
        diamond(87,64,8,17);
        pen(GOLD,244,2);
        g.drawLine(134,116,445,116);
        g.drawLine(139,123,438,123);
        diamond(447,116,8,6);
        var before=g.getTransform();
        g.translate(256,272);
        compass();
        icon();
        g.setTransform(before);
        for (int x:new int[]{24,487}) {
            pen(NAVY,245,2);
            diamond(x,328,16,19);
            pen(0xFBD273,255,2);
            diamond(x,328,11,14);
            pen(WHITE,255,2);
            diamond(x,328,6,8);
        }
        pen(GOLD,255,3);
        g.drawLine(59,419,449,419);
        diamond(257,419,10,7);
        pen(GOLD,126,2);
        g.drawLine(57,491,449,491);
        pen(GOLD,235,2);
        for (int y:new int[]{457,526}) g.drawLine(170,y-18,170,y+18);
        pen(GOLD,177,2);
        g.drawLine(60,609,365,609);
        g.rotate(.12,426,588);
        pen(0xA32C22,228,4);
        g.drawRoundRect(388,552,74,69,8,8);
        g.fillRoundRect(395,559,60,55,5,5);
        g.rotate(-.12,426,588);
    }

    static int ink(PaperContent text) {
        return INKS[Math.floorMod(text.tone(),INKS.length)];
    }

    private void compass() {
        // Two broken orbits, bearings and a constellation unique to the inscription.
        pen(ink,34,2);
        g.fillOval(-114,-114,228,228);
        pen(ink,105,2);
        g.drawLine(-196,0,196,0);
        g.drawLine(0,-139,0,138);
        g.drawOval(-122,-122,244,244);
        g.drawOval(-97,-97,194,194);
        g.drawOval(-91,-91,182,182);
        pen(ink,200,3);
        for(int n=0;n<4;n++) g.drawArc(-110,-110,220,220,7+90*n,67);
        pen(GOLD,255,3);
        for(int n=0;n<48;n++) {
            g.drawLine(0,-121,0,n%6==0?-103:-115);
            g.rotate(Math.PI/24);
        }
        for(int side:new int[]{1,-1}) {
            diamond(0,side*122,9,15);
            diamond(122*side,0,14,9);
            diamond(183*side,0,7,7);
            int x=133*side,y=-74;
            for(int i=0;i<6;i++) {
                int u=side*(131+random.nextInt(64)),v=-95+i*38;
                pen(ink,134,2);
                g.drawLine(x,y,u,v);
                pen(ink,198,2);
                diamond(u,v,4,5);
                x=u;y=v;
            }
        }
        pen(GOLD,164,2);
        g.rotate(-.3);
        g.drawOval(-170,-44,340,88);
        g.rotate(.3);
    }

    private void icon() {
        pen(ink,255,6);
        if (text.key().equals("minecraft:squid") || text.key().equals("minecraft:glow_squid")) {
            g.rotate(-.14);
            g.fill(shape(-46,-57,-36,-57,-36,-66,36,-66,36,-57,46,-57,46,11,-46,11));
            for (int i=-3;i<=3;i+=2) {
                int x=i*11, y=Math.abs(i)==3?43:61;
                g.fillRect(x-7,9,14,24);
                g.fillRect(x-7+i*3,30,14,y-25);
                g.fillRect(x-7+i*5,y-4,14,12);
            }
            pen(WHITE,250,2);
            g.fillRect(-37,-24,23,18);g.fillRect(14,-24,23,18);
            pen(NAVY,255,1);
            g.fillRect(-26,-22,11,13);g.fillRect(15,-22,11,13);
            pen(WHITE,90,4);
            g.drawLine(-33,-48,-16,-48);
        } else if (text.key().equals("bio:scale")) {
            g.fillRect(-21,-52,42,41);
            g.fillRect(-22,-4,44,42);
            g.fillRect(-22,30,18,35);g.fillRect(4,30,18,35);
            g.fillRect(-41,-4,14,39);g.fillRect(27,-4,14,39);
            pen(GOLD,255,4);
            g.drawLine(60,-54,60,53);
            for(int d:new int[]{-1,1}) g.fill(shape(47,d*39,73,d*39,60,d*59));
        } else switch (text.tone()) {
            case 4 -> {
                for(int i=0;i<8;i++) {
                    g.fillRect(-13,-72,26,26);
                    g.rotate(Math.PI/4);
                }
                g.fillOval(-57,-57,114,114);
                pen(WHITE,250,2);g.fillOval(-29,-29,58,58);
                pen(GOLD,240,2);diamond(0,0,16,16);
            }
            case 7 -> {
                g.fillOval(-60,-38,74,89);g.fillOval(-14,-38,74,89);
                g.fillOval(-44,-20,88,85);
                g.fill(shape(-8,-38,-22,-68,-7,-68,2,-38));
                g.fill(shape(4,-41,19,-65,49,-68,33,-46));
                pen(WHITE,228,7);g.drawLine(-38,-10,-34,-17);
            }
            case 9 -> {
                for(int j=-1;j<=1;j++) {
                    int height=74+j*31;
                    g.fillRect(j*38-12,46-height,25,height);
                }
                g.drawLine(-53,57,53,57);
                pen(GOLD,240,3);diamond(-31,-42,12,19);
            }
            case 10 -> {
                g.fill(shape(-71,-34,-49,-57,0,-40,49,-57,71,-34,71,48,0,65,-71,48));
                pen(WHITE,240,5);
                g.drawLine(-53,-34,-53,34);g.drawLine(53,-34,53,34);
                g.drawLine(-53,34,0,47);g.drawLine(53,34,0,47);
                diamond(0,-5,19,35);
            }
            case 3 -> {
                g.fill(shape(-79,0,-38,-34,0,-46,38,-34,79,0,38,34,0,46,-38,34));
                pen(WHITE,255,1);g.fillOval(-33,-33,66,66);
                pen(ink,255,1);diamond(0,0,19,32);
                pen(GOLD,255,1);diamond(0,0,7,16);
            }
            case 1 -> {
                for(int i=-4;i<=4;i++){
                    int h=14+random.nextInt(50);
                    g.fillRect(i*16-5,-h,10,2*h);
                }
            }
            case 5 -> {
                g.fillRect(-26,-65,52,18);
                g.draw(shape(-17,-47,-17,-23,-56,17,-56,44,-35,65,35,65,56,44,56,17,17,-23,17,-47));
                g.fill(shape(-45,17,-19,12,18,24,45,17,45,40,30,55,-30,55,-45,40));
                g.fillOval(5,-4,14,14);
            }
            case 2 -> g.fill(shape(17,-73,-57,14,-5,14,-22,74,64,-14,12,-14,43,-73));
            default -> {
                g.draw(shape(0,-71,62,-35,62,35,0,71,-62,35,-62,-35));
                g.drawLine(-62,-35,0,0);g.drawLine(0,0,62,-35);g.drawLine(0,0,0,71);
                pen(ink,215,2);
                g.fill(shape(0,-59,46,-33,0,-10,-46,-33));
                g.fill(shape(11,5,50,-19,50,29,11,51));
                pen(GOLD,233,2);
                diamond(-29,16,12,19);
            }
        }
    }

    private void star() {
        for(int r=50;r>0;r-=3) {
            pen(0xFFCD68,6,1);
            g.fillOval(54-r,711-r,2*r,2*r);
        }
        pen(0xFFF8D7,246,1);
        g.fill(shape(54,658,59,704,92,711,59,717,54,764,48,717,16,711,48,704));
    }
}
