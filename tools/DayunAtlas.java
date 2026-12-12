import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;

/** java -Djava.awt.headless=true tools/DayunAtlas.java from the repository root (JDK 17). */
public final class DayunAtlas {
    static final BufferedImage atlas=new BufferedImage(1024,1024,BufferedImage.TYPE_INT_RGB);
    static final Random random=new Random(6006);
    static Graphics2D g;
    static Color c(int hex) { return new Color(hex); }
    static void rect(int x,int y,int w,int h,int rgb) {
        g.setColor(c(rgb)); g.fillRect(x,y,w,h);
    }
    static void line(int x,int y,int a,int b,int rgb,int width) {
        g.setStroke(new BasicStroke(width)); g.setColor(c(rgb)); g.drawLine(x,y,a,b);
    }
    static void circle(int x,int y,int radius,int rgb) {
        g.setColor(c(rgb)); g.fillOval(x-radius,y-radius,radius*2,radius*2);
    }
    static void gradient(int x,int y,int w,int h,int...colors) {
        float[] stops=new float[colors.length];
        Color[] values=new Color[colors.length];
        for(int i=0;i<colors.length;i++) {
            stops[i]=(float)i/(colors.length-1);
            values[i]=c(colors[i]);
        }
        g.setPaint(new LinearGradientPaint(x,y,x,y+h,stops,values));
        g.fillRect(x,y,w,h);
    }
    static void stamp(String value,int x,int y,int size,int rgb) {
        g.setFont(new Font("Microsoft YaHei",Font.BOLD,size));
        g.setColor(c(rgb));
        g.drawString(value,x-g.getFontMetrics().stringWidth(value)/2,y);
    }
    static void tile(int i,int...colors) {
        if(g!=null) g.dispose();
        g=atlas.createGraphics();
        g.translate(i%4*256,i/4*256);
        g.setClip(0,0,256,256);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        gradient(0,0,256,256,colors);
    }
    static void bolt(int x,int y) {
        circle(x,y,6,0x15181e);
        circle(x,y-1,4,0x737d83);
        line(x-2,y-3,x+2,y-3,0xeff7f9,1);
        line(x-1,y+1,x+1,y-1,0x323841,2);
    }
    static void panel(int top,int bottom) {
        for(int i=1;i<5;i++) {
            line(i,i,255-i,i,top,1);
            line(i,255-i,255-i,255-i,bottom,1);
            line(i,i,i,255-i,top,1);
            line(255-i,i,255-i,255-i,bottom,1);
        }
    }

    public static void main(String[] args) throws Exception {
        tile(0,0x72201d,0xd94131,0xd82c23,0xba1d18,0x9c1315,0x6e1317);
        panel(0xef5941,0x521415);
        tile(1,0x111923,0x33526c,0x648597,0x283d4a,0x121921,0x1b252b);
        for (int x : new int[]{7,70,190,203}) {
            g.setColor(new Color(183,221,238,26));
            g.fillPolygon(new int[]{x,x+18,x+123,x+105},new int[]{0,0,256,256},4);
        }
        for(int i=0;i<17;i++) rect(i*16,120-random.nextInt(16),16,25,0x314657);
        gradient(0,140,256,116,0x253845,0x101820,0x202e37);
        for(int i=0;i<4;i++) line(0,20+i*3,255,20+i*3,0x141e27,1);
        panel(0x0b141d,0x131c23);
        tile(2,0x141a20,0x39434a,0x28333b,0x161b21);
        panel(0x53606a,0x080c0f);
        tile(3,0x596370,0xe9eff3,0x98a7b2,0x4e5760,0x79858a,0xd8d9d4,0x636a70);
        for(int i=0;i<130;i++) {
            int y=random.nextInt(256);
            g.setColor(new Color(248,251,255,random.nextInt(19)));
            g.drawLine(0,y,255,y);
        }
        tile(4,0x0c1117,0x232832);
        for(int y=6;y<252;y+=14) {
            for(int x=-5;x<254;x+=12) {
                int u=x+((y/14)%2)*6;
                rect(u,y,9,10,0x070a0d);
                line(u,y+10,u+8,y+10,0x364048,1);
            }
        }
        panel(0x111216,0x13171c);
        tile(5,0x2c383e,0xf7f6df,0x81847a,0xf7ebcd,0x3b403f);
        for(int x=39;x<256;x+=88) {
            for(int r=41;r>0;r-=2) {
                int v=(int)(134+116*Math.pow(1-r/42.,.33)+Math.cos(r*.54)*15);
                v=Math.min(255,v);
                g.setColor(new Color(v,v-6,v-32));
                g.fillOval(x-r,122-r*2,r*2,r*4);
            }
            rect(x-19,114,38,16,0xffffe4);
        }
        for(int i=0;i<256;i+=7) {
            g.setColor(new Color(255,255,235,45));
            g.drawLine(i,0,i,255);
        }
        gradient(5,211,246,28,0xffaf48,0xffe29a,0xc65906);
        panel(0x404448,0x232b30);
        tile(6,0xfeb943,0xe18813);
        for(int i=-250;i<600;i+=92) line(i,-70,i-144,334,0x181a1b,42);
        for(int y=0;y<256;y+=6) for(int x=0;x<256;x+=4) {
            g.setColor(new Color(255,255,250,30)); g.fillRect(x,y,2,2);
        }
        tile(7,0x101215,0x121619);
        for(int i=0;i<60;i++) {
            g.rotate(Math.PI/30,128,128);
            rect(124,-1,10,20,0x24282b);
        }
        int[] radii={120,117,111,107,104,81,78,75,71,68,63,58,51,36,33,22,19,14};
        int[] colors={0x101317,0x2c3034,0x15171a,0x282b2e,0x1a1e21,0x303338,0x101417,0x565964,0xd5d9da,0x515a60,0x272e35,0xa3a7a9,0x697278,0xc3cacb,0x475059,0x1e282f,0x78828a,0x515a62};
        for(int i=0;i<radii.length;i++) circle(128,128,radii[i],colors[i]);
        for(int j=0;j<10;j++) {
            g.rotate(Math.PI/5,128,128);
            circle(128,81,9,0xb2b6b7);
            circle(128,80,8,0x151d21);
            bolt(128,101);
            line(122,42,134,42,0x363a3d,2);
        }
        stamp("006",128,44,15,0x666769);
        tile(8,0x101416,0x1d2125);
        for(int x=0;x<256;x+=52) for(int y=-20;y<280;y+=46) {
            int yy=y+(x/52%2)*12;
            line(x+4,yy,x+45,yy+10,0x393d40,28);
            line(x+4,yy+3,x+45,yy+13,0x24292d,26);
            rect(x+46,yy-12,6,60,0x0f1214);
        }
        tile(9,0xd43725,0xad1614,0x751016);
        stamp("大 运",128,164,94,0x421316);
        stamp("大 运",127,160,94,0xf1ece3);
        stamp("D A Y U N",128,217,29,0xcac8bb);
        for(int i=0;i<3;i++) {
            int a=18+i*20;
            line(a,23+i*12,126,45+i*8,0xece8e2,5);
            line(256-a,23+i*12,130,45+i*8,0xece8e2,5);
        }
        tile(10,0x901f18,0xc23022,0x8e1a15,0x631512);
        for(int i=0;i<4;i++) {
            int x=i*64;
            rect(x,0,9,256,0x551710);
            gradient(x+10,7,38,232,0xeb6348,0xbf3022,0x902019);
            rect(x+11,7,3,225,0xe14432);
            rect(x+48,7,4,224,0x762013);
        }
        for(int y:new int[]{5,237}) gradient(0,y,256,13,0xe3553f,0x972219,0x5c1914);
        tile(11,0xd74330,0xad1618,0x821315);
        panel(0xe14c36,0x531315);
        stamp("006",128,135,99,0xeeeae0);
        stamp("HEAVY DUTY",128,172,26,0xe9ad78);
        line(0,212,256,194,0xf6d8ac,11);
        line(0,228,256,209,0xed8f25,7);
        tile(12,0x222d38,0x485a6b,0x334456,0x172431,0x111b25);
        panel(0x788997,0x080f15);
        for(int x:new int[]{19,237}) for(int y:new int[]{19,237}) bolt(x,y);
        tile(13,0x861810,0xff4d27,0xe82516,0xa8190e);
        gradient(177,5,74,246,0xee690f,0xffce65,0xda5115);
        for(int i=3;i<255;i+=10) {
            g.setColor(new Color(255,228,179,48));g.fillRect(i,0,3,256);
            g.setColor(new Color(64,16,1,62));g.fillRect(0,i,256,2);
        }
        tile(14,0x531517,0xf22614,0xff4819,0xffe0be,0xff391c,0xbc110b,0x451017);
        for(int i=1;i<255;i+=16) {g.setColor(new Color(52,5,0,75));g.fillRect(i,0,2,256);}
        tile(15,0x164794,0x142f60);
        panel(0xededdb,0xf2f1dd);
        g.scale(1,1.9);
        stamp("运·006",128,94,67,0xf9f9eb);
        g.dispose();
        for(int y=0;y<1024;y++) for(int x=0;x<1024;x++) {
            int col=atlas.getRGB(x,y);
            int delta=(int)(random.nextGaussian()*3.2);
            int out=0;
            for(int shift=0;shift<=16;shift+=8) out|=Math.min(255,Math.max(0,((col>>shift)&255)+delta))<<shift;
            atlas.setRGB(x,y,out);
        }
        ImageIO.write(atlas,"png",new File("src/main/resources/assets/abovethememe/textures/entity/dayun_assembly.png"));
    }
}
