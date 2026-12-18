import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/** Run with java tools/YulongAtlas.java from the repository root. No external art or fonts. */
public final class YulongAtlas {
    static final Path ROOT=Path.of("src/main/resources/assets/abovethememe/textures");
    static BufferedImage canvas;
    static final int INK=0x09171f, BLACK=0x111f2a, GUN=0x203444, RIM=0x435b6b,
            GREY=0x758d98, JADE=0x20d6bd, MINT=0x93fff1, ICE=0xdcfffc, SNOW=0xe4eeec,
            PEARL=0xc3d2d2, STEEL=0x93a9b1, ORANGE=0xff9d36, GOLD=0xffda7a;

    static void box(int x,int y,int w,int h,int c) {
        for(int j=y;j<y+h;j++) for(int i=x;i<x+w;i++)
            canvas.setRGB(i,j,c|0xff000000);
    }
    static void border(int x,int y,int w,int h,int c) {
        box(x,y,w,1,c);box(x,y,1,h,c);box(x+w-1,y,1,h,c);box(x,y+h-1,w,1,c);
    }
    static void tile(int c) {
        canvas=new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB);
        if(c!=0) box(0,0,32,32,c);
    }
    static void shade(int x,int y,int w,int h,int c,int upper,int lower) {
        box(x,y,w,h,c);
        box(x,y,w-1,1,upper);box(x,y,1,h-1,upper);
        box(x,y+h-1,w,1,lower);box(x+w-1,y,1,h,lower);
    }
    static int dim(int c,int d) {
        int value=0;
        for(int shift=0;shift<=16;shift+=8)
            value|=Math.min(255,Math.max(0,(c>>shift&255)+d))<<shift;
        return value;
    }
    static void glyph(String[] lines,int x,int y,int k,int c) {
        for(int j=0;j<lines.length;j++) for(int i=0;i<lines[j].length();i++)
            if(lines[j].charAt(i)=='#') box(x+i*k,y+j*k,k,k,c);
    }
    static void save(String name,int grain) throws IOException {
        var path=ROOT.resolve(name+".png");
        Files.createDirectories(path.getParent());
        var rnd=new Random(name.hashCode());
        if(grain>0) for(int y=0;y<canvas.getHeight();y++) for(int x=0;x<canvas.getWidth();x++) {
            int c=canvas.getRGB(x,y);
            if((c>>>24)>0) canvas.setRGB(x,y,0xff000000|dim(c,rnd.nextInt(grain*2+1)-grain));
        }
        ImageIO.write(canvas,"png",path.toFile());
    }
    static void done(String id) throws IOException {save("block/yulong_"+id,3);}
    static void bolts(int d,int c) {
        for(int x:new int[]{d,30-d}) for(int y:new int[]{d,30-d}) {
            box(x,y,2,2,c);
            box(x,y,1,1,dim(c,35));
        }
    }
    static void plate() {
        tile(GUN);shade(1,1,30,30,BLACK,RIM,INK);border(3,3,26,26,GUN);
        box(8,4,16,1,RIM);box(8,27,16,1,RIM);
    }
    static void architecture() throws IOException {
        tile(STEEL);shade(1,1,31,31,PEARL,SNOW,0x9cafb5);
        box(5,3,17,1,0xd2dfdd);box(3,5,1,17,0xd2dfdd);
        box(22,26,6,1,STEEL);box(25,28,3,1,STEEL);
        box(3,4,2,1,GREY);box(4,3,1,1,GREY);done("shell");
        tile(INK);shade(1,1,30,30,0x455965,0x637987,0x293b45);
        for(int x=5;x<29;x+=4) for(int y=4;y<28;y+=4) {
            box(x+(y%8==0?1:0),y,2,1,0x394c59);
            box(x+(y%8==0?1:0),y+1,2,1,0x516673);
        }
        bolts(2,GUN);done("deck");
        tile(INK);shade(0,0,32,32,GUN,RIM,BLACK);
        for(int x:new int[]{2,27}){
            box(x,0,3,32,BLACK);box(x+1,0,1,32,INK);
        }
        box(7,0,1,32,0x304656);box(23,0,2,32,0x182835);
        for(int y:new int[]{2,28}) shade(11,y,10,2,RIM,GREY,INK);
        done("strut");
        tile(BLACK);shade(0,0,32,31,0x1c2c33,0x334450,INK);
        box(0,6,32,2,INK);box(0,8,32,1,GUN);bolts(2,INK);done("plinth");
        tile(GUN);box(3,0,26,32,INK);
        for(int y=0;y<32;y+=4) shade(2,y,28,3,0x394d59,GREY,BLACK);
        done("rib");
        tile(BLACK);shade(0,0,32,10,GUN,RIM,INK);shade(0,22,32,10,GUN,RIM,INK);
        box(0,11,32,10,0x10535b);box(0,13,32,6,0x149388);box(0,14,32,4,JADE);box(0,15,32,2,MINT);
        done("band");
        tile(INK);border(0,0,32,32,RIM);
        for(int y=4;y<28;y++) for(int x=0;x<32;x++)
            if(((x+y/2)%16)<8) box(x,y,1,1,y==4?GOLD:ORANGE);
        done("caution");
        tile(BLACK);shade(1,1,30,30,STEEL,SNOW,RIM);
        for(int i=0;i<3;i++){
            int y=4+i*9;
            box(3,y-1,26,8,0x83bfc7);box(4,y,24,6,0xb4eeee);
            box(5,y+1,22,4,0xf2fffb);
        }
        done("light");
        tile(0);border(0,0,32,32,0x447480);
        box(0,0,9,1,0xa0dae0);box(0,1,1,7,0xa0dae0);
        for(int i=0;i<6;i++) {
            box(5+i,11-i,1,1,0xa9e9e6);box(23+i,28-i,1,1,0x69aebd);
        }
        box(4,14,1,1,0x8dd3dd);box(15,4,1,1,0x8dd3dd);done("glass");
        tile(INK);
        for(int y=1;y<31;y+=6) {
            shade(1,y,30,5,BLACK,RIM,INK);
            for(int x=4;x<19;x+=3) box(x,y+2,2,1,RIM);
            box(22,y+2,2,1,y==13?ORANGE:JADE);box(26,y+2,2,1,MINT);
        }
        done("rack");
        plate();glyph(new String[]{"###.###.##.","#.#.#.#.#.#","#.#.#.#.##.","#.#.#.#.#.#","###.###.##."},5,10,2,ICE);
        box(6,22,20,1,JADE);box(10,7,12,1,JADE);done("seal");
        plate();glyph(new String[]{"###..#..###","#.#.##....#","#.#..#...#.","#.#..#...#.","###.###..#."},5,11,2,GOLD);
        box(8,7,16,2,ORANGE);done("number");
        tile(GUN);shade(1,1,30,30,BLACK,RIM,INK);
        for(int y:new int[]{6,14,22}) for(int i=0;i<11;i++){
            box(5+i,y+5-i/2,1,2,JADE);box(26-i,y+5-i/2,1,2,JADE);
        }
        for(int x:new int[]{2,29})box(x,4,1,24,MINT);
        done("mat");
        tile(0);
        for(int y=2;y<32;y+=4) box(0,y,32,1,y%16==2?MINT:0x259b99);
        for(int i=0;i<32;i+=8) {
            box(i,0,1,32,0x1f8c90);
            for(int y=1;y<32;y+=8) box(i,y,2,2,0x99fff5);
        }
        done("gate");
        tile(0x264350);shade(1,1,30,30,0x344c59,0x617580,BLACK);
        box(0,24,32,3,0x152630);box(3,25,9,1,JADE);done("seat");
        tile(PEARL);box(0,24,32,8,RIM);box(0,26,32,2,MINT);done("bench");
        tile(GUN);box(0,20,32,6,0x95c8ce);box(0,22,32,2,ICE);done("capsule");
        tile(0x286461);box(2,1,28,30,JADE);box(5,2,22,28,MINT);box(8,4,16,24,ICE);
        for(int y:new int[]{3,14,26})box(0,y,32,2,0x49c8b5);
        done("beacon");
    }

    static void panels() throws IOException {
        tile(INK);shade(1,1,30,30,GUN,RIM,BLACK);
        for(int x:new int[]{3,25}){
            box(x,3,4,26,BLACK);box(x+1,5,2,14,RIM);box(x+1,21,2,4,GREY);
        }
        done("console");
        screen("receiver",0x59ffa3,new String[]{
            "..#####..",".#.....#.","#..#.#..#","#..#.#..#","#.......#","#.#...#.#","#..###..#",".#.....#.","..#####.."});
        screen("recorder",GOLD,new String[]{
            ".#####...",".#...##..",".#...###.",".#.....#.",".#.###.#.",".#.....#.",".#.##..#.",".#.....#.",".#######."});
        screen("scanner",0x61e4ff,new String[]{
            "###...###","#...#...#","#..###..#","..#...#..",".##.#.##.","..#...#..","#..###..#","#...#...#","###...###"});
        screen("medic",0xfaffff,new String[]{
            "...###...","...###...","...###...","#########","#########","#########","...###...","...###...","...###..."});
        tile(0x135c4d);shade(1,1,30,30,0x0a8061,0x67ffb3,0x104840);
        for(int turn=0;turn<4;turn++) {
            for(int x=4;x<=26;x+=4) {
                int length = x%8==0?7:5;
                box(x,2,1,length,0x83ffbb);box(x-1,1,3,2,0xf4ca64);
                box(x,length+2,2,2,0x8cedad);
            }
            var copy = new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB);
            for(int x=0;x<32;x++)for(int y=0;y<32;y++)copy.setRGB(31-y,x,canvas.getRGB(x,y));
            canvas=copy;
        }
        done("chip");
        tile(INK);shade(1,1,30,30,0x094138,0x96ffcf,JADE);
        glyph(new String[]{"#####","#...#","#.#.#","#...#","#####"},6,6,4,0x60ffba);
        box(14,14,4,4,0xf3fff4);done("core");
        canvas=new BufferedImage(4,4,BufferedImage.TYPE_INT_ARGB);
        box(0,0,4,4,0xffffff);save("misc/yulong_beam",0);
    }
    static void screen(String id,int line,String[] shape) throws IOException {
        tile(line);box(3,0,26,32,dim(line,-16));box(8,4,16,24,dim(line,9));done(id+"_line");
        tile(INK);shade(0,0,32,32,GUN,RIM,INK);
        box(2,2,28,28,INK);box(3,3,26,26,line);box(4,4,24,24,id.equals("medic")?0x168978:BLACK);
        glyph(shape,7,7,2,line);
        box(10,26,12,1,line);done(id);
    }
    static void uniform() throws IOException {
        canvas=new BufferedImage(64,64,BufferedImage.TYPE_INT_ARGB);
        int skin=0xe3b18e,shade=0xc18d75,hair=0x392f30,brown=0x52403a,
            suit=0xd66a36,mid=0xf38b41,shadow=0x8f3f29;
        // Face, short fringe and asymmetric tufts on the hat layer.
        box(0,0,32,16,hair);box(6,11,20,5,skin);box(7,14,18,2,shade);
        box(8,11,8,4,skin);box(9,15,6,1,skin);box(8,10,7,2,skin);
        for(int i=0;i<7;i++)box(8+i,8,1,new int[]{4,3,2,3,2,2,3}[i],i%2==0?hair:brown);
        box(8,12,2,1,SNOW);box(14,12,2,1,SNOW);
        for(int x:new int[]{9,14}){
            box(x,11,1,1,0x9b705c);box(x,12,1,1,INK);box(x,13,1,1,0x95685a);
        }
        box(11,14,2,1,0x9f6657);box(6,11,1,3,brown);box(17,11,2,3,brown);
        box(40,8,8,1,hair);box(40,9,2,1,brown);box(45,9,2,1,hair);
        box(49,12,2,3,BLACK);box(49,13,1,1,JADE);
        // Orange issued jumpsuit with zipper, printed ID, boots and unpaired wrist reader.
        box(16,16,24,16,suit);box(20,20,8,11,mid);box(16,29,24,3,GUN);
        box(22,20,4,2,BLACK);box(23,20,2,1,skin);box(23,22,1,7,shadow);
        box(24,22,1,7,suit);box(25,23,3,3,SNOW);box(25,24,2,1,BLACK);box(25,25,3,1,JADE);
        box(20,26,3,2,suit);box(22,29,3,2,GREY);box(23,29,1,1,INK);
        box(32,22,8,4,INK);box(33,23,5,2,PEARL);box(34,28,4,1,JADE);
        for(int[] p: new int[][]{{40,16},{32,48}}){
            int x=p[0],y=p[1];box(x,y,16,16,suit);box(x+4,y+4,4,7,mid);
            box(x,y+6,16,1,GOLD);box(x,y+7,16,1,shadow);
            box(x,y+11,16,2,BLACK);box(x,y+13,16,3,skin);box(x,y+15,16,1,shade);
            if(x==32)box(x+8,y+11,3,1,JADE);
        }
        for(int[] p:new int[][]{{0,16},{16,48}}) {
            int x=p[0],y=p[1];box(x,y,16,16,0xb45532);box(x+4,y+4,4,7,suit);
            box(x+4,y+9,4,2,shadow);box(x,y+11,16,1,ORANGE);
            box(x,y+12,16,4,GUN);box(x+4,y+13,4,1,RIM);box(x,y+15,16,1,INK);
            box(x+8,y+6,3,3,shadow);
        }
        save("entity/yulong_d017",4);
        // Lab whites, with a dark undersuit. Reuse only the hand-painted skin layout.
        for(int n=0;n<2;n++){
            int cloth=n==0?0xe8eeee:0x284662,trim=n==0?0x16374c:0xadc5d4,accent=n==0?0x36c5d6:0xffb461;
            box(16,16,24,16,cloth);box(22,20,4,4,trim);box(23,20,2,1,skin);
            box(23,24,1,8,trim);box(24,25,1,7,STEEL);
            box(21,21,1,2,accent);box(25,23,3,3,trim);box(25,24,3,1,accent);box(26,25,1,1,SNOW);
            box(29,25,2,3,trim);box(16,30,24,1,dim(cloth,-19));box(32,22,8,3,trim);box(34,23,4,1,accent);
            for(int[] p: new int[][]{{40,16},{32,48}}){
                int x=p[0],y=p[1];box(x,y,16,13,cloth);box(x,y+4,16,2,trim);
                box(x,y+6,16,1,accent);box(x,y+11,16,2,trim);box(x+4,y+11,3,1,accent);
            }
            for(int[] p:new int[][]{{0,16},{16,48}}){
                int x=p[0],y=p[1];box(x,y,16,16,GUN);box(x,y+4,16,3,cloth);
                box(x,y+6,16,1,dim(cloth,-22));box(x+4,y+7,1,5,RIM);
                box(x,y+12,16,4,INK);box(x+4,y+12,4,1,trim);box(x,y+15,16,1,BLACK);
            }
            if(n==0){
                box(8,12,8,1,0x23506a);box(9,12,2,1,0x78eaff);box(13,12,2,1,0x78eaff);
                box(8,14,8,2,0xd2dfdf);box(9,15,6,1,SNOW);box(8,10,3,1,hair);
            }else{
                box(0,0,32,10,0xaabac5);box(16,10,16,5,0x8999a7);box(0,10,8,5,0x8999a7);
                box(40,8,8,1,0xd0d7db);box(40,9,2,2,STEEL);box(45,9,2,1,SNOW);
                box(8,11,8,5,skin);box(9,12,1,2,INK);box(14,12,1,2,INK);
                box(11,14,2,1,0x825f50);box(7,12,1,2,accent);
            }
            save("entity/yulong_"+(n==0?"lab":"city"),3);
        }
    }

    static void city() throws IOException {
        tile(0xe8eef1);save("block/yulong_pearl",1);
        tile(0x9aadb8);save("block/yulong_fog",2);
        tile(0x152334);save("block/yulong_jet",1);
        tile(0xedf2f4);box(0,21,32,3,0xa0b7c5);box(0,23,32,2,0x5e8393);
        box(0,24,32,1,0x486576);box(0,25,32,3,0xadf6ff);box(0,26,32,1,ICE);
        save("block/yulong_seam",1);
        tile(0xe6f0f6);box(0,13,32,6,0x426075);box(0,14,32,4,0x54cbe7);box(0,15,32,2,ICE);
        save("block/yulong_line",1);
        tile(0xf3ffff);save("block/yulong_frost",0);
        tile(0x79defe);save("block/yulong_blue",1);
        tile(0xffcf85);save("block/yulong_sun",1);
        tile(0x13253a);box(0,9,32,14,0x386582);box(0,10,32,12,0x65b0d0);
        box(0,12,32,8,0x82dbfa);box(0,14,32,4,0xc6f9ff);save("block/yulong_rim",1);
        tile(0x193650);
        for(int y=0;y<32;y++)box(0,y,32,1,dim(0x193650,(int)(7*Math.cos(y*.19))));
        box(0,0,32,1,0x112c42);box(0,1,1,31,0x122f47);
        box(2,2,1,28,0x28516e);box(10,28,18,1,0x2a506a);save("block/yulong_window",1);
        tile(0x294256);box(1,1,31,29,0x4f8da6);box(1,4,31,25,0x75b5c8);
        box(1,4,31,3,0xbfe7ed);box(4,7,11,18,0x8ac7d2);
        box(1,26,31,4,0x558aa1);box(17,0,1,32,0x193449);done("suite");
        tile(INK);box(0,1,32,30,0x374965);box(0,4,32,24,PEARL);box(0,6,32,5,SNOW);box(0,26,32,2,STEEL);done("spine");
        for(String id:new String[]{"stone","slate","ice"}){
            int base=id.equals("stone")?0x46566a:id.equals("slate")?0x334355:0xd5e3ed;
            tile(base);var rnd=new Random(base);
            for(int i=0;i<65;i++){
                int x=rnd.nextInt(32),y=rnd.nextInt(32);
                int w=1+rnd.nextInt(10),h=1+rnd.nextInt(5);
                box(x,y,Math.min(32-x,w),Math.min(32-y,h),dim(base,rnd.nextInt(19)-10));
            }
            save("block/yulong_"+id,5);
        }
        for(String id:new String[]{"waymark","core","lift","hatch"}){
            boolean hatch=id.equals("hatch");
            tile(hatch?0x695c50:0xe9edf0);
            for(int x=0;x<32;x++)for(int y=0;y<32;y++){
                double d=Math.hypot(x-15.5,y-15.5);
                if(d>15.45)continue;
                int c=d>14?INK:d>13?(hatch?0x857c6c:0x49c9fa):d>12?BLACK:hatch?0x473f3b:0x103449;
                if(hatch && d<11 && ((x+y)%7<2 || (x-y+35)%7<2))c=0x625852;
                if(d<9.5 && !hatch)c=d<8?0x16435d:MINT;
                box(x,y,1,1,c);
            }
            if(hatch) {
                box(11,12,10,8,0x322f2d);box(12,14,8,1,0x9f9476);box(14,17,4,1,0x96daff);
                for(int x:new int[]{5,26})box(x,15,2,2,0x897a68);
            }else if(id.equals("lift")) {
                glyph(new String[]{"...#...","..###..",".##.##.","##...##",".......","##...##",".##.##.","..###..","...#..."},12,11,1,ICE);
            }else {
                box(13,13,6,6,0x80dcff);box(14,14,4,4,ICE);
                for(int x:new int[]{3,26})box(x,15,3,2,0x8de4ff);
            }
            done(id);
        }
        ripple("film",0x2e90d0,true);
        ripple("return_gate",0x805334,false);
        ripple("city_gate",0x308aa7,false);
        ripple("hall_gate",0x2e69aa,false);
        ripple("summit_gate",0x635ba5,false);
    }

    static void ripple(String id,int color,boolean lens) throws IOException {
        int n=64,count=24;
        canvas=new BufferedImage(n,n*count,BufferedImage.TYPE_INT_ARGB);
        for(int k=0;k<count;k++){
            double time=Math.PI*2*k/count;
            for(int x=0;x<n;x++)for(int y=0;y<n;y++){
                double u=(x+.5)/n,v=(y+.5)/n;
                double r=Math.hypot(x-31.5,y-31.5);
                if(lens && r>31.6)continue;
                double phase=lens?r*.75-time+Math.sin((x+y)*.15+time)*.24:
                        2*Math.PI*(u+v)+1.4*Math.sin(v*6.283+time)+Math.sin(6.283*u-time)+time;
                double wave=Math.cos(phase);
                int glow=(int)(27*wave+16*Math.cos(phase*2)+52*Math.pow(Math.max(0,wave),12));
                if(lens)glow+=(int)(.85*r);
                if(!lens) glow=(int)(glow*.11+3*Math.sin(u*Math.PI*2)+4*Math.sin(4*Math.PI*v+time))-26;
                int pixel=dim(color,glow);
                if(lens&&r>=30.5)pixel=0xbefbff;
                if(!lens && (x+67*y)%241==0 && k%15<6)pixel=0xc7fbff;
                box(x,y+k*n,1,1,pixel);
            }
        }
        save("block/yulong_"+id,0);
        Files.writeString(ROOT.resolve("block/yulong_"+id+".png.mcmeta"),"{\"animation\":{\"frametime\":2,\"interpolate\":true}}\n");
    }
    public static void main(String[] args) throws IOException {
        city();
        architecture();
        panels();
        uniform();
    }
}
