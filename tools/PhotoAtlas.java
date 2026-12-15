import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Rebuild the three 32px item sprites with java tools/PhotoAtlas.java. */
public final class PhotoAtlas {
    static final int INK=0x211d28, GOLD=0xc49057, LIGHT=0xffe4ad;
    final BufferedImage image=new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB);
    final Graphics2D pen=image.createGraphics();
    void box(int x,int y,int w,int h,int c) {
        pen.setColor(new Color(c));
        pen.fillRect(x,y,w,h);
    }
    void ring(int x,int y,int r,int color) {
        for (int j=-r;j<=r;j++) for (int i=-r;i<=r;i++)
            if (i*i+j*j<=r*r+r/2) box(x+i,y+j,1,1,color);
    }
    void save(String name) throws Exception {
        pen.dispose();
        ImageIO.write(image,"png",Path.of("src/main/resources/assets/abovethememe/textures/item/"+name+".png").toFile());
    }
    void camera() throws Exception {
        box(4,6,7,4,INK); box(5,6,5,2,GOLD); box(5,6,4,1,LIGHT);
        box(12,4,10,5,INK); box(13,5,8,4,GOLD); box(14,6,6,3,INK); box(15,6,4,2,0x426c7c);
        box(1,9,30,16,INK); box(2,8,28,18,INK); box(2,10,28,14,0x654238);
        box(2,9,28,4,GOLD); box(2,9,24,1,LIGHT); box(2,13,28,1,INK);
        for (int i=3;i<30;i+=2) box(i,15,1,7,0x51332e);
        box(2,23,28,2,GOLD); box(3,23,24,1,LIGHT);
        box(4,10,6,2,INK); box(5,10,2,1,0xcdf1e5);
        box(26,10,2,2,0xaa342d); box(26,10,1,1,0xffca73);
        ring(17,18,10,INK); ring(17,18,9,0x825137); ring(17,17,8,LIGHT); ring(17,18,8,GOLD);
        ring(17,18,7,INK); ring(17,18,6,0x53636a); ring(17,18,5,0x20323f); ring(17,18,4,0x121827);
        box(14,14,3,2,0x97e4d4); box(13,15,2,2,0xd6ffed);
        box(19,21,2,1,0x61b2b4); box(18,22,2,1,0x468086); box(18,17,1,1,0xeda458);
        save("memory_camera");
    }
    void photo() throws Exception {
        pen.rotate(.15,16,16);
        box(5,3,23,27,INK); box(6,4,21,25,0xb59b85);
        pen.rotate(-.32,16,16);
        box(3,2,23,27,INK); box(4,3,21,25,0xffecc6); box(5,4,19,18,0x253046);
        box(5,8,19,5,0x626181); box(5,12,19,5,0xd58869); ring(18,11,3,0xffdf92);
        for (int i=0;i<19;i++) {
            int h=8-Math.abs(5-i)/2;
            box(5+i,21-h,1,h,0x364353);
            if (i>6) box(5+i,15+Math.abs(i-16)/2,1,7-Math.abs(i-16)/2,0x192c3b);
        }
        box(12,14,3,3,INK); box(12,17,3,5,0x0e1720); box(12,15,1,1,LIGHT);
        box(18,24,5,1,0xa16554); box(19,25,2,1,0xa16554);
        save("living_photo");
    }
    void finger() throws Exception {
        pen.rotate(.63,16,16);
        box(13,2,6,28,INK); box(12,6,8,6,INK); box(12,16,8,7,INK);
        box(14,1,4,2,INK); box(14,3,4,26,0x7f5141); box(13,6,6,5,0xb97d55);
        box(13,17,6,5,0x9c6143); box(14,11,3,17,0xce9460); box(14,10,1,16,0xf0c288);
        box(14,4,4,5,0x512e2b); box(14,4,3,4,0x935037); box(14,4,2,1,0xe2a369);
        for (int y:new int[]{11,13,18,21,26}) { box(15,y,3,1,0x754739); box(14,y-1,2,1,0xffd28e); }
        box(16,22,1,4,0x8e5b40); box(15,28,2,3,0xe4bc87);
        box(11,22,1,4,0xe7e2d3); box(10,25,1,3,0x9b988f);
        box(19,23,1,4,0xfff0ce); box(20,26,1,3,0xb9ada0);
        save("nietzsche_finger");
    }
    public static void main(String[] args) throws Exception {
        new PhotoAtlas().camera(); new PhotoAtlas().photo(); new PhotoAtlas().finger();
    }
}
