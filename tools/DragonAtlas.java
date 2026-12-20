import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/** Build original tintable tiles for the longji rig and the tiny inventory silhouette. */
public final class DragonAtlas {
    private static final int S=16;
    private static int rgb(int c) {
        c=Math.min(255, Math.max(0,c));
        return 0xff000000|c*0x10101;
    }
    private static boolean scroll(int x,int y) {
        return x>=1 && x<=13 && y<=2 || x>=12 && x<=13 && y<=13
                || y>=12 && y<=13 && x>=2 && x<=13 || x>=2 && x<=3 && y>=5 && y<=12
                || y>=5 && y<=6 && x>=2 && x<=9 || x>=8 && x<=9 && y>=5 && y<=9
                || x>=6 && x<=9 && y>=8 && y<=9;
    }
    private static void atlas(Path folder) throws Exception {
        BufferedImage a=new BufferedImage(128,16,BufferedImage.TYPE_INT_ARGB);
        Random rng=new Random(0x209);
        for(int tile=0;tile<8;tile++) {
            int[][] clusters=new int[8][8];
            for(int i=0;i<8;i++) for(int j=0;j<8;j++) clusters[i][j]=rng.nextInt(36);
            for(int y=0;y<S;y++) for(int x=0;x<S;x++) {
                int ix=x/2,iy=y/2, grain=clusters[ix][iy], edge=y==0||x==0?24:y==15||x==15?-32:0;
                int fine=rng.nextInt(18)-8;
                int tone=switch(tile) {
                    case 0 -> 211+grain+fine+edge-(((x+(y/4%2)*4)%8/2+y%4==5)?26:0);
                    case 1 -> 237+grain/3+fine/2+edge;
                    case 2 -> 201+clusters[ix][iy/3]+grain/3+fine/2+edge-(x%5==3?19:0);
                    case 3 -> 225+fine+edge+(y<3||x==2||x+y==9?21:y>11?-18:0);
                    case 4 -> scroll(x,y)?245+fine:91+grain;
                    case 5 -> 177+grain*2+fine+edge;
                    case 6 -> x==0||x==15||y==0||y==15?238:255;
                    default -> scroll(x%8*2,y)?236+fine:0;
                };
                int pixel=rgb(tone);
                if(tile==7 && tone==0) pixel=0xff325b54;
                a.setRGB(tile*S+x,y,pixel);
            }
        }
        ImageIO.write(a,"png",folder.resolve("entity/dragon_spine.png").toFile());
    }

    private static void item(Path folder) throws Exception {
        BufferedImage a=new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB);
        String[] bones={
            "  ## o## ",
            " #yg#ywg#",
            "#hygawgo#",
            "#goawago#",
            " #gawag# ",
            "  #gag#  ",
            "   #a#   "
        };
        int[] swatch={0x251b29,0x5a3427,0xbd712c,0xeca63e,0xffda68,0xfffbcd,0x1d776c};
        for(int i=0;i<6;i++) {
            int u=3+4*i, v=24-4*i;
            for(int y=0;y<bones.length;y++) for(int x=0;x<bones[y].length();x++) {
                int idx="#ogaywh".indexOf(bones[y].charAt(x));
                if(idx>=0 && u+x<32) a.setRGB(u+x,v+y,0xff000000|swatch[idx]);
            }
        }
        for(int i=0;i<4;i++) {
            a.setRGB(2+i,30-i,0xff7c4430);
            a.setRGB(2+i,29-i,0xffffd172);
            a.setRGB(28-i,1+i,0xfffff7c3);
            a.setRGB(29-i,1+i,0xffae6b32);
        }
        ImageIO.write(a,"png",folder.resolve("item/dragon_spine.png").toFile());
    }

    public static void main(String[] args) throws Exception {
        Path dir=Path.of("src/main/resources/assets/abovethememe/textures");
        Files.createDirectories(dir.resolve("entity"));
        atlas(dir);
        item(dir);
    }
}
