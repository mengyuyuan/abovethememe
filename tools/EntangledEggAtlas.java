import java.awt.image.BufferedImage;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import static java.lang.Math.*;

/** Run "java tools/EntangledEggAtlas.java" from the project root to rebuild both item strips. */
public final class EntangledEggAtlas {
    static final int SIZE = 32, FRAMES = 20;
    static final int INK = 0x252039;
    static final int[] SUN = {0x9f5d56,0xce825d,0xf1b06e,0xffcf8a,0xffdfa5,0xffedc4,0xfff6dc,0xfffff3};
    static final int[] MOON = {0x514383,0x7366a1,0x8986c1,0x99bbe2,0xbbe7f3,0xd9f7f7,0xf0fdfc,0xffffff};
    static final int[] AQUA = {0x18465f,0x1595aa,0x46f3ef,0xd7ffff};
    static final int[] AMBER = {0x723b50,0xd86a30,0xffbb4b,0xfff3b3};
    final BufferedImage atlas = new BufferedImage(SIZE, SIZE * FRAMES, BufferedImage.TYPE_INT_ARGB);
    int frame;

    void dot(int x, int y, int color) {
        if (x>=0 && y>=0 && x<SIZE && y<SIZE) atlas.setRGB(x,y+frame*SIZE,0xff000000|color);
    }

    void shell(double x0, double y0, double a, double b, double tilt, int[] palette) {
        for (int y=0;y<SIZE;y++) for (int x=0;x<SIZE;x++) {
            double dx=x-x0, dy=y-y0;
            double v=(-dx*sin(tilt)+dy*cos(tilt))/b;
            double u=(dx*cos(tilt)+dy*sin(tilt))/(a*(1+.18*v));
            double r=u*u+v*v;
            if (r>1) continue;
            int col=INK;
            if (r<.98-1.92/a) {
                double z=sqrt(1-r);
                double value=.89*z-.48*v-.35*u;
                int shade=(int)max(0,min(palette.length-1,floor(6.6*value-.4)));
                if (v>.55 && r>.55) shade+=1;
                col=palette[shade];
                if (r>.52 && u>.32 && v<.34) col=palette==SUN?0xffdb8a:0x98d9ec;
                if (pow((u+.36)/.16,2)+pow((v+.49)/.18,2)<1) col=0xffffff;
                if ((x*5+y*7)%29==0 && abs(v-.17)<.57) col=palette[max(0,shade-1)];
            }
            dot(x,y,col);
        }
    }

    void star(int x, int y, int[] c, double intensity) {
        if (intensity<.12) return;
        int radius=intensity>.82?2:intensity>.48?1:0;
        for (int i=-radius;i<=radius;i++) {
            dot(x,y+i,c[abs(i)==2?1:2]);
            if (abs(i)<2) dot(x+i,y,c[2]);
        }
        dot(x,y,c[3]);
    }

    // A figure eight has two depth crossings. Paint its back arcs before the shells.
    void orbit(boolean twin, boolean front, double phase) {
        for (int layer=0;layer<3;layer++) for (int i=0;i<480;i++) {
            double angle=i*2*PI/480;
            boolean back = cos(angle)<0;
            if (back == front && !(front && twin && back)) continue;
            double dx=14*sin(angle);
            double dy=twin?5.15*sin(2*angle):3.7*cos(angle);
            int x=(int)round(15.5+dx);
            int y=(int)round(16.1+dy-.29*dx+.54*cos(phase)*cos(angle));
            int[] c=twin && ((dx<0) != back)?AMBER:AQUA;
            // The far strand is thinner and passes under the near strand at the knot.
            if (twin && back && front) {
                if (abs(dx)<1.7 || abs(dx)>13.4) continue;
                if (layer==0) { dot(x,y+1,c[0]);dot(x,y-1,c[0]); }
                if (layer==1) dot(x,y,c[cos(2*angle-phase)>.6?3:2]);
                continue;
            }
            if (layer==0) {
                dot(x,y+1,c[0]);dot(x,y-1,c[0]);dot(x+1,y,c[0]);dot(x-1,y,c[0]);
            } else if (layer==1) {
                dot(x,y+1,c[1]);
            } else {
                double light=cos(2*angle-phase);
                dot(x,y,c[light>.67?3:light<-.77?1:2]);
            }
        }
    }

    void generate(boolean twin, Path file) throws Exception {
        for (frame=0;frame<FRAMES;frame++) {
            double p=2*PI*frame/FRAMES;
            orbit(twin,false,p);
            if (twin) {
                shell(9.6,17,8,10.5,-.34,SUN);
                shell(21.4,14,8,10.5,.34,MOON);
            } else {
                shell(15.5,15.5,9.5,13.5,.1,MOON);
            }
            orbit(twin,true,p);
            if (twin) star(15,16,AQUA,.6+.39*cos(p));
            star(4,twin?7:10,twin?AMBER:AQUA,.52+.47*sin(p));
            star(26,twin?25:24,AQUA,.54+.46*cos(p-.4));
            star(14,4,AQUA,.5-.47*cos(p));
        }
        ImageIO.write(atlas,"png",file.toFile());
    }

    public static void main(String[] args) throws Exception {
        Path dir=Path.of("src/main/resources/assets/abovethememe/textures/item");
        new EntangledEggAtlas().generate(false,dir.resolve("quantum_egg.png"));
        new EntangledEggAtlas().generate(true,dir.resolve("quantum_egg_pair.png"));
    }
}
