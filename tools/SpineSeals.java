import java.awt.*;
import java.awt.font.GlyphVector;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** Build the nine in-world seals. Run with a Kai font and a bold Chinese sans font on the build machine. */
public class SpineSeals {
    private static final String[] NAMES={"西斯龙","氧雄龙","康力龙","曲托龙","康复龙","美替诺龙","斯滕伯龙","醋酸群勃龙","群勃龙"};
    private static final String[] PARTS={"三角肌","胸大肌","肱二头肌","腹外斜肌","股四头肌","肱三头肌","斜方肌","前臂屈肌群","背阔肌"};
    private static final String NUM="壹贰叁肆伍陆柒捌玖";
    private static final int[] TINT={0xe54a37,0xe17919,0xb7d8fb,0x65e3df,0x99d048,0x81d7fe,0xda8afa,0xd2e747,0xffc159};
    private static Font brush,caption;
    private static final int W=640,H=176;

    private static void ink(Graphics2D g,Font font,String text,int x,int y,int width,int height,Paint paint,float stroke) {
        GlyphVector v=font.createGlyphVector(g.getFontRenderContext(),text);
        Shape glyph=v.getOutline();
        var b=glyph.getBounds2D();
        AffineTransform transform=new AffineTransform();
        transform.translate(x,y);
        transform.scale(width/b.getWidth(),height/b.getHeight());
        transform.translate(-b.getMinX(),-b.getMinY());
        glyph=transform.createTransformedShape(glyph);
        g.setStroke(new BasicStroke(stroke,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.setPaint(paint);
        g.fill(glyph);
        g.draw(glyph);
    }

    private static BufferedImage render(int i) {
        BufferedImage image=new BufferedImage(W,H,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=image.createGraphics();
        Random rng=new Random(209L+i);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        Color accent=new Color(TINT[i]);
        int count=NAMES[i].length(),span=count*92;
        int start=(W-span)/2+31, end=start+span;
        // Broken ink edge, tapered bristles and a lighter edge in the corresponding dragon's palette.
        int w=span+68;
        for(int j=0;j<186;j++) {
            int y=18+rng.nextInt(131);
            double taper=Math.pow(Math.abs((y-84)/70.0),2);
            int x=start-76-rng.nextInt(37)+(int)(taper*34);
            int right=x+w+rng.nextInt(103)-(int)(taper*41);
            g.setColor(new Color(14+rng.nextInt(7),16,25,65+rng.nextInt(103)));
            g.setStroke(new BasicStroke(1+rng.nextFloat()*6));
            g.drawLine(x,y+4,right,y-4);
        }
        for(int j=0;j<54;j++) {
            int x=start-81+rng.nextInt(w+52), y=rng.nextBoolean()?17:149;
            g.setColor(new Color(accent.getRed(),accent.getGreen(),accent.getBlue(),70+rng.nextInt(130)));
            g.setStroke(new BasicStroke(.8f+rng.nextFloat()*1.7f));
            g.drawLine(x,y+rng.nextInt(16)-9,x+rng.nextInt(29),y-3+rng.nextInt(11));
        }
        int x=start-62;
        g.setColor(new Color(161,38,32));g.fillRoundRect(x,32,48,81,6,6);
        g.setColor(new Color(252,181,129));g.setStroke(new BasicStroke(1.2f));g.drawRoundRect(x+3,35,42,75,4,4);
        ink(g,brush,"药",x+9,39,31,32,Color.WHITE,1);
        ink(g,brush,"名",x+9,75,30,31,Color.WHITE,1);
        for(int j=0;j<count;j++) {
            String letter=NAMES[i].substring(j,j+1);
            int py=25+(j%2==0?1:7), px=start+92*j;
            ink(g,brush,letter,px,py+3,86,83,new Color(17,9,10),7);
            ink(g,brush,letter,px,py,86,83,
                    new GradientPaint(0,35,new Color(255,252,226),0,117,new Color(255,191,92)),2.35f);
        }
        int mw=PARTS[i].length()*24+50, mid=(x+end)/2;
        int left=mid-mw/2, right=mid+mw/2;
        g.setColor(accent);g.setStroke(new BasicStroke(2));
        g.drawLine(x+4,133,left-14,133);g.drawLine(right+14,133,end-5,133);
        for(int pos:new int[]{left-13,right+13})
            g.fillPolygon(new int[]{pos-6,pos,pos+6,pos},new int[]{133,127,133,139},4);
        ink(g,caption,NUM.substring(i,i+1),left,121,23,23,accent,1);
        g.fillRect(left+34,125,2,17);
        ink(g,caption,PARTS[i],left+48,121,mw-48,23,new Color(250,235,201),.7f);
        g.dispose();
        return image;
    }

    public static void main(String[] args) throws Exception {
        brush=Font.createFont(Font.TRUETYPE_FONT,new File(args[0])).deriveFont(120f);
        caption=Font.createFont(Font.TRUETYPE_FONT,new File(args[1])).deriveFont(48f);
        File output=new File(args[2]);
        output.mkdirs();
        var glow=new BufferedImage(96,96,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<96;y++) for(int x=0;x<96;x++) {
            double u=(x-47.5)/48,v=(y-47.5)/48,r=u*u+v*v;
            double iris=.63*Math.exp(-6.9*r)+.47*Math.exp(-56*r);
            double flare=.44*Math.exp(-3.6*r-510*v*v)+.23*Math.exp(-6.1*r-270*u*u);
            int light=(int)(255*Math.min(1,iris+flare)*Math.max(0,1-r));
            glow.setRGB(x,y,0xff000000|light*0x10101);
        }
        ImageIO.write(glow,"png",new File(output,"fire.png"));
        for(int i=0;i<NAMES.length;i++) ImageIO.write(render(i),"png",new File(output,"name_"+i+".png"));
    }
}
