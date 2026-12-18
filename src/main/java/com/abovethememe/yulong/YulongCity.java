package com.abovethememe.yulong;

import com.abovethememe.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.Arrays;
import static com.abovethememe.yulong.ModuleType.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

/**
 * Chunk-local architecture for the Yulong dimension. No structure pasting at login, no
 * forced tickets and no catch-up pass over old chunks. Coordinates are relative to the
 * public plaza deck. North is the cliff and observatory, south is the inhabited basin.
 */
public final class YulongCity extends Feature<NoneFeatureConfiguration> {
    public static final int DECK_Y=64;
    public static final BlockPos BED=new BlockPos(2,65,-30);
    static final BlockPos[] STAFF={new BlockPos(-8,65,10),new BlockPos(5,65,-23),
            new BlockPos(-6,65,52),new BlockPos(7,65,89),new BlockPos(-6,65,105)};
    private static final int LOW=-16, HIGH=154;

    public YulongCity() { super(NoneFeatureConfiguration.CODEC); }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level=context.level();
        if (level.getLevel().dimension()!=Transit.YULONG) return false;
        var origin=context.origin();
        var pos=new BlockPos.MutableBlockPos();
        var c=new Column();
        for(int x=origin.getX();x<origin.getX()+16;x++) for(int z=origin.getZ();z<origin.getZ()+16;z++) {
            c.draw(x,z);
            for(int h=LOW;h<=c.high;h++) {
                var state=c.blocks[h-LOW];
                if(state!=null) level.setBlock(pos.set(x,DECK_Y+h,z),state,Block.UPDATE_NONE);
            }
        }
        return true;
    }

    // The towers have independent setbacks, elliptical floor plates and alternating crowns.
    private record Tower(int x,int z,int rx,int rz,int height,int cut) {}
    private static final Tower[] TOWERS={
        new Tower(-31,62,10,13,54,0),new Tower(33,65,11,13,78,1),
        new Tower(-65,56,13,10,92,2),new Tower(69,54,14,13,54,3),
        new Tower(-48,101,14,11,68,1),new Tower(45,102,12,12,52,0),
        new Tower(-82,90,13,15,61,3),new Tower(83,89,14,12,106,2),
        new Tower(-29,133,11,13,94,2),new Tower(28,133,12,13,72,3),
        new Tower(-68,141,15,14,119,1),new Tower(66,143,15,14,81,0),
        new Tower(0,165,14,14,108,1),new Tower(-41,183,13,13,49,2),
        new Tower(46,181,13,14,68,3)
    };
    private static final class Column {
        final BlockState[] blocks=new BlockState[HIGH-LOW+1];
        int x,z,a,high;
        double radius;

        void at(int y,ModuleType id) { at(y,id,Direction.NORTH); }
        void at(int y,ModuleType id,Direction facing) {
            if (y<LOW || y>HIGH) return;
            blocks[y-LOW]=ModBlocks.station(id).defaultBlockState().setValue(HORIZONTAL_FACING,facing);
            high=Math.max(high,y);
        }
        void fill(int from,int to,ModuleType id) {
            from=Math.max(from,LOW);
            to=Math.min(to,HIGH);
            if(from>to)return;
            Arrays.fill(blocks,from-LOW,to-LOW+1,id==null?null:ModBlocks.station(id).defaultBlockState());
            high=Math.max(high,to);
        }
        void clear(int from,int to) { fill(from,to,null); }

        void draw(int x,int z) {
            this.x=x;this.z=z;a=Math.abs(x);high=LOW-1;
            radius=Math.hypot(x,z);
            Arrays.fill(blocks,null);
            // Hand-shaped ridge protects the underground room. Snow is a custom
            // mineral cap. The same escarpment continues behind the skyline.
            int cliff=34+(int)(Math.max(0,a-14)*.15+3*Math.sin(x*.14)+1.6*Math.sin(x*.42));
            double edge=Math.min(Math.min(z-cliff,103-a),207-z);
            double strata=3*Math.sin(x*.20+z*.08)+2*Math.cos(x*.63-z*.09)+Math.sin(x*.89+z*.57);
            if(edge<=0) {
                int top=(int)Math.min(124,20+Math.sqrt(-edge)*6+strata+6*Math.sin(z*.12+x*.1)
                        +Math.min(25,-edge*.36)*Math.cos(x*.092)*Math.cos(z*.054));
                top=Math.max(a<29 && z<28 && z>=-53 ? 39:3,top);
                fill(LOW,top,STONE);
                for(int i=-12;i<top;i+=12) {
                    int ledge=i+(int)strata;
                    fill(ledge,Math.min(top,ledge+1),SLATE);
                }
                if(top>35+strata) fill(top-2,top,ICE);
                else if(top>18)at(top,SLATE);
            }
            if(z>=30 && a<=103 && z<=204) district();
            if(radius<28) rotunda();
            if(z<=-18 && z>=-45 && a<=14) clinic();
            if(z>=18 && z<=44 && a<=20) mouth();
            for(var marker:STAFF)
                if(x==marker.getX() && z==marker.getZ())at(0,WAYMARK);
        }

        void rotunda() {
            double r=radius;
            double sector=Math.abs(Math.sin(Math.atan2(x,z)*8))*r;
            int roof=(int)Math.round(18+10*Math.sqrt(Math.max(0,1-r*r/(25*25))));
            fill(-6,0,FOG);
            clear(1,roof);
            fill(roof+1,roof+3,PEARL);
            if(r>24.3) {
                fill(1,roof,PEARL);
                fill(3,6,WINDOW);
                fill(11,15,WINDOW);
                at(9,SEAM);
                at(16,FROST);
                if(sector<6) fill(1,roof,PEARL);
            }
            // Circumferential illuminated balconies and a continuous white coved ceiling.
            if(r>18.4 && r<=25.5) {
                at(8,PEARL);at(9,PEARL);
                if(r>19.4 && r<20.7) at(7,FROST);
                if(r<19.6) {at(8,SEAM);at(10,GLASS);at(11,SLAB);}
                if(r>22) {at(16,PEARL);at(17,PEARL);}
                if(r>21.4 && r<=22.6) at(16,RIM);
            }
            if(r>21 && sector<4.4) {
                fill(1,roof,PEARL);
                if(r<22.5) {fill(4,7,FOG);fill(12,15,FOG);}
                if(sector<1.25){fill(2,7,FROST);fill(11,16,FROST);}
            }
            if(r>11 && r<22 && sector<4) {
                int y=roof-(int)((r-11)*.28);
                fill(y,roof,PEARL);
                if(sector<1.3)at(y,FROST);
            }
            if(r<=9) {
                fill(26,29,JET);
                if(r<7.5)at(26,FROST);
                if(r<4)at(26,BLUE);
                if(r<2)at(26,FROST);
            }
            if(r>8.7 && r<10.9){fill(23,26,PEARL);at(23,r<9.7?FROST:PEARL);}
            if(r>12.8 && r<14.3){fill(21,22,PEARL);at(21,r<13.5?RIM:PEARL);}
            if(r>17.5 && r<19.6){fill(18,19,PEARL);at(18,SEAM);}
            // Three hovering ceramic annuli. The moving gimbal is drawn only while in view.
            if(r>=5.1 && r<6.45) {at(16,PEARL);at(15,r<5.8?BLUE:FIN);}
            if(r>=8.0 && r<9.45) {at(18,PEARL);at(17,r<8.75?FROST:FIN);}
            if(r>16.8 && r<=18.1 && sector<4) {fill(13,15,PEARL);at(12,LENS);}
            at(0,r<17.3?PEARL:FOG);
            if(r>=11.5 && r<12.5 || r>=16.9&&r<17.7)at(0,JET);
            if(r>11.65&&r<12.12 || r>17&&r<17.48)at(0,BLUE);
            if(a<=2 || Math.abs(z)<=2)at(0,FOG);
            if(a==3 && Math.abs(z)>6 || Math.abs(z)==3 && a>6) at(0,SEAM,Direction.EAST);
            if(a==0 && z>=6 && z<=16 && z%3==0)at(0,MAT);
            if(r<5.2) {
                at(0,JET);
                if(r<4.4)at(1,SLAB);
                if(r<3.6)at(1,PEARL);
                if(r<2.6)at(1,BLUE);
                if(r<1.55)at(1,JET);
                if(r<.6)at(1,CORE);
                if(r>=2.9 && r<4 && sector<2 && a!=0 && z!=0) at(3,LENS);
            }
            if(x==0 && z==6)at(1,RECEIVER,Direction.SOUTH);
            // Arrival and departure bays, with clear landing space in front of each arch.
            if(a>=17 && a<=24) {
                if(z>=-11&&z<=-3) arch(z+7,x<0?SUMMIT_GATE:HALL_GATE);
                if(z>=3&&z<=11) arch(z-7,x<0?RETURN_GATE:CITY_GATE);
            }
            if(a>=11 && a<=15 && Math.abs(z)==14) {
                at(1,SEAT,z>0?Direction.NORTH:Direction.SOUTH);
                if(a==11 || a==15)at(1,SLAB);
            }
            if(a==20 && z==0) {
                clear(1,7);clear(10,13);at(0,LIFT);at(9,LIFT);
            }
        }

        void arch(int dz,ModuleType gate) {
            int d=Math.abs(dz);
            var towards=x<0?Direction.EAST:Direction.WEST;
            if(a>=21) {fill(1,7,JET);return;}
            if(a==19 || a==20) {
                int cap=7-Math.max(0,d-1);
                fill(1,7,PEARL);
                if(d<4) {
                    for(int y=1;y<=cap;y++) at(y,a==20?JET:gate,towards);
                    at(cap+1,a==19?FROST:PEARL);
                }
                if(d==4 && a==19)fill(1,5,SEAM);
            }
            if(a==18) {
                if(d==4)fill(1,6,PEARL);
                if(d==3)fill(1,5,FROST);
                if(d<=3)at(7-Math.max(0,d-1),FROST);
            }
            if(a==17&&d<=2)at(0,gate==RETURN_GATE?SUN:BLUE);
        }

        void clinic() {
            if(z>=-24 && a>6) return;
            fill(-1,0,PEARL);
            int roof=z>=-24 ? 8-Math.max(0,a-3):10-Math.max(0,a-9);
            clear(1,roof);
            fill(roof+1,roof+2,PEARL);
            if(a==5 || a==10 || z==-37 || z==-23) at(roof+1,FROST);
            if(a==3)at(0,SEAM,Direction.EAST);
            if(z>=-24) {
                if(z==-21 && a<4)at(8,RIM);
                return;
            }
            if(z==-45 || a>=13) {
                fill(1,roof,PEARL);
                fill(3,Math.min(6,roof),z==-45?WINDOW:FOG);
                if(z==-45 && a<6){fill(1,roof,JET);at(6,SEAM);}
                if(z==-45 && a==0)at(4,NUMBER,Direction.SOUTH);
                return;
            }
            if(z==-27) {
                fill(1,roof,PEARL);
                if(a<=1) {
                    for(int y=1;y<=3;y++) at(y,GATE,Direction.SOUTH);
                    at(4,FROST);
                } else if(a==2 || a==10){
                    fill(1,6,FOG);at(5,RIM);
                } else if(a<10){
                    fill(2,5,GLASS);at(6,SEAM);
                }
                if(a==0)at(5,NUMBER,Direction.SOUTH);
            }
            if(a<=1 && (z==-28 || z==-26))at(0,MAT,z==-26?Direction.NORTH:Direction.SOUTH);
            if(z==-26 && a==4)at(1,x<0?RECORDER:SCANNER,Direction.SOUTH);
            if(z==-26 && (a==5 || a==3))at(1,BENCH,Direction.SOUTH);
            if(x==4 && z==-32)at(1,MEDIC,Direction.WEST);
            if(x==4 && (z==-31 || z==-33))at(1,BENCH,Direction.WEST);
            if(z<=-31 && z>=-40 && (a==8 || a==11)) {
                at(1,CAPSULE,z%2==0?Direction.SOUTH:Direction.NORTH);
                if(z%2==0){at(2,GLASS);at(3,FIN);}
                else at(3,LENS);
            }
            if(z==-41 && a>=7 && a<12){
                for(int y=1;y<5;y++)at(y,RACK,Direction.SOUTH);
                at(5,FROST);
            }
            if(z<=-29 && z>=-33 && x==-4) at(1,SEAT,Direction.EAST);
            if(z==-30 && x==2)at(0,WAYMARK); // One-time admission marker, consumed on first visit.
        }

        void mouth() {
            // A vault cut through the cliff. At its southern end only the iris projects out.
            int ceiling=11-Math.max(0,a-5);
            if (z<=27 && a<=9) {
                at(0,a<3 ? FOG:PEARL);
                clear(1,ceiling);
                fill(ceiling+1,ceiling+2,PEARL);
                if(z==22 || z==26)at(ceiling+1,FROST);
                if(a==3)at(0,SEAM,Direction.EAST);
                if(a==9)fill(1,6,WINDOW);
            }
            if(z>=27 && z<=44){
                int top=(int)Math.floor(Math.sqrt(Math.max(0,16*16-x*x)))+4;
                if(a<=16 && z<=40) {
                    fill(-3,top,PEARL);
                    if(a<12) {
                        int opening=(int)Math.sqrt(144-x*x)+3;
                        clear(1,opening);
                        at(0,a<4?FOG:PEARL);
                        if(a==4)at(0,SEAM,Direction.EAST);
                        if(z%4==0)at(opening+1,FROST);
                        if(a==11)fill(1,3,SEAM);
                        if(a==10 && z%4==0)fill(1,3,FROST);
                    }
                    if(z==40){
                        if(a<12){
                            int h=(int)Math.sqrt(144-x*x)+3;
                            at(h+1,BLUE);at(h+2,JET);
                        }
                        if(a==12)fill(1,6,BLUE);
                        if(a==13)fill(1,6,JET);
                        if(a<=2)at(18,a==0?SEAL:RIM,Direction.SOUTH);
                    }
                }
                if(a>16 && a<=19 && z<39 && z>=32) {
                    fill(-3,10-(a-16),JET);
                    fill(1,5,FOG);
                    if(z==38)fill(2,4,FROST);
                }
                if(a<=11 && z>=41){
                    clear(1,18);at(0,a<=3?FOG:PEARL);
                    if(a==4)at(0,SEAM,Direction.EAST);
                }
            }
        }

        void district() {
            // Raised pedestrian decks, two intersecting boulevards and a lower service level.
            int dz=Math.abs(z-96);
            double plaza=Math.hypot(x,z-96);
            boolean city=z<=194 && a<=96;
            boolean cross=dz<=9 || Math.abs(z-115)<=4 || Math.abs(z-45)<=5 || Math.abs(z-154)<=5;
            boolean avenue=a<=10 || Math.abs(a-54)<=5;
            boolean canal=a>=12 && a<=18 || dz>=14 && dz<=19;
            if(city) {
                fill(-15,-8,SLATE);
                at(-7,canal?WINDOW:FOG);
                if(!canal || avenue || cross || plaza<25) {
                    fill(-4,-1,JET);
                    at(-3,SEAM);
                    at(0,avenue || cross?PEARL:FOG);
                    if(!avenue && !cross && ((a+2)%8==0 || (z+2)%8==0))at(0,JET);
                }
                if(canal && !avenue && !cross && plaza>=25) {
                    if(a==12 || a==18 || dz==14 || dz==19){fill(-6,0,PEARL);at(1,GLASS);}
                    else if(x%4==0 || z%4==0)at(-7,BLUE);
                }
                if(a<=7 && !cross)at(0,FOG);
                if((a==6 || a==8) && dz>15)at(0,a==6?RIM:JET,Direction.EAST);
                if(dz==6 && a>15)at(0,RIM);
                if(a==10 && z%9==1 && !cross) {
                    fill(1,5,PEARL);fill(2,4,FROST);at(6,SLAB);
                }
                if(a==9 && z%9==1 && !cross)at(5,LENS);
                if(a==9 && (z%9==3 || z%9==4) && !cross)at(1,SEAT,x<0?Direction.EAST:Direction.WEST);
            }
            if(plaza<20) {
                at(0,PEARL);
                if(plaza<16 && plaza>=14 || plaza<=11 && plaza>=9)at(0,JET);
                if(plaza>=13 && plaza<14 || plaza<10 && plaza>=9.4)at(0,BLUE);
                if(plaza<6){at(1,SLAB);if(plaza<5)at(1,PEARL);if(plaza<3)at(1,FROST);}
                if(plaza<1)at(1,CORE);
                if(plaza>16 && plaza<=17.6){at(17,FIN);at(18,PEARL);at(19,SEAM);}
                if(plaza>12.4 && plaza<=13.7)at(21,FROST);
                if(plaza<17.5 && plaza>16 && dz>9 && a>9)fill(1,17,PEARL);
                if(a==0 && z==88)at(1,RECEIVER,Direction.NORTH);
            }
            for(var tower:TOWERS) {
                if(Math.abs(tower.x-x)<=tower.rx+3 && Math.abs(tower.z-z)<=tower.rz+3) tower(tower);
            }
            // Crosswalks are continuous with the tower lobbies above the street.
            for(int center:new int[]{62,134}) {
                if(a<=32 && Math.abs(z-center)<=3) {
                    int w=Math.abs(z-center);
                    at(15,FIN);at(16,w==3?SEAM:PEARL);
                    clear(17,21);
                    if(w==3){at(17,GLASS);at(18,SLAB);}
                    if(w==0 && a==8) {at(0,LIFT);at(16,LIFT);}
                }
            }
            if(a<=2 && z==106){
                fill(1,6,a==2?PEARL:HALL_GATE);
                at(7,FROST);at(8,PEARL);
            }
        }

        void tower(Tower t) {
            int dx=x-t.x,dz=z-t.z;
            double ux=dx/(double)t.rx,uz=dz/(double)t.rz;
            double d=t.cut%2==0 ? Math.hypot(ux,uz) : Math.pow(Math.pow(ux,4)+Math.pow(uz,4),.25);
            if(d>1.19)return;
            int height=t.height+(int)(t.cut==0?3*Math.sin(ux*3):t.cut==1?ux*10:t.cut==2?uz*14:-ux*7);
            int level=Math.min(48,t.height/8*8-8);
            if(d<=1.06) {
                fill(-6,0,PEARL);
                clear(1,height);
                for(int y=8;y<level;y+=8)at(y,PEARL);
                for(int y=level;y<height;y+=4)at(y,FOG);
                at(height,PEARL);
            }
            for(int h=1;h<=height+1;h++) {
                double rim=1-.14*Math.max(0,h/(double)t.height-.45)*1.8;
                double v=d-rim;
                if(v<-.13 || v>.15)continue;
                // Slim, changing silhouettes. Dark glass is inset between white structural blades.
                boolean blade=Math.abs(Math.sin(Math.atan2(ux,uz)*(t.cut<2?3:4)+.012*h))<.21;
                if(v<=.015 && v>=-.13) {
                    if(h%8==0 && h<level || h>=height-3)at(h,PEARL);
                    else if(h%8==7 && h<level)at(h,SEAM);
                    else at(h,(h/4+Math.floorDiv(dx+dz,3)+t.x)%7==0?SUITE:WINDOW);
                }
                if(blade && v<=.115)at(h,PEARL);
                if(h>=height-2 && v<=.08)at(h,h==height-1?BLUE:PEARL);
                if((h==8||h==16)&&v>=.01 && v<=.13)at(h,PEARL);
            }
            boolean pass=Math.abs(dx)<=2 && Math.abs(dz)>=t.rz-4 || Math.abs(dz)<=2 && Math.abs(dx)>=t.rx-4;
            if(pass) {
                clear(1,5);at(0,PEARL);
                if(d>=.88&&d<1.03)at(6,FROST);
            }
            if(d<.8) {
                if(Math.abs(dx)==4 && Math.abs(dz)==4)fill(1,level,PEARL);
                if(Math.abs(dx)==3 || Math.abs(dz)==3)for(int h=7;h<level;h+=8)at(h,FROST);
                if(dx==0 && dz==0)for(int h=0;h<level;h+=8)at(h,LIFT);
                if(Math.abs(dx)==5 && Math.abs(dz)<3)at(1,SEAT,dx<0?Direction.EAST:Direction.WEST);
                if(dx==0 && dz==-5)at(1,BENCH,Direction.SOUTH);
            }
        }
    }
}
