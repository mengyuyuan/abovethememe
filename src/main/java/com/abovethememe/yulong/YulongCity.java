package com.abovethememe.yulong;

import com.abovethememe.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.Arrays;

import static com.abovethememe.yulong.ModuleType.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HALF;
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

    // The towers have stepped setbacks, chamfered floor plates and alternating crowns.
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
        void fill(int from,int to,ModuleType id,Direction facing) {
            for(int h=from;h<=to;h++)at(h,id,facing);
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

        // The octagon follows a 2:5 rise. Every edge is an integer cell or a
        // half-height tread, so the large volumes can be rebuilt from the tab.
        static int oct(int dx,int dz) {
            int a=Math.abs(dx), b=Math.abs(dz);
            return Math.max(Math.max(a,b),(5*(a+b)+3)/7);
        }

        static Direction toward(int dx,int dz) {
            if(Math.abs(dx)>Math.abs(dz))return dx<0?Direction.EAST:Direction.WEST;
            return dz<0?Direction.SOUTH:Direction.NORTH;
        }

        void stair(int h,ModuleType kind,Direction front,boolean inverted) {
            at(h,kind,front);
            blocks[h-LOW]=blocks[h-LOW].setValue(HALF,inverted?Half.TOP:Half.BOTTOM);
        }

        void planter(boolean tall) {
            at(1,PLANTER);
            at(2,LEAF);
            if(tall)at(3,LEAF);
        }

        void rotunda() {
            int b=Math.abs(z),r=oct(a,b),run=Math.min(a,b);
            Direction inward=toward(x,z);
            boolean corner=Math.abs(5*run-2*Math.max(a,b))<=4;
            boolean spoke=run<=1 || Math.abs(a-b)<=1;
            int roof=26-Math.max(0,r-7)/2-Math.max(0,r-17);
            roof=Math.max(17,roof);
            fill(-6,0,FOG);
            clear(1,roof);
            fill(roof+1,roof+3,PEARL);

            // Octagonal compression dome: a luminous well, shadow gaps, inverted
            // treads and eight broad ribs. The entire ceiling is part of the world.
            if(r<=22) {
                if(r<=2)at(roof+1,r==2?BLUE:FROST);
                if(r==3)at(roof+1,ALLOY);
                if(r==4||r==9||r==15)at(roof+1,spoke?FROST:COFFER,inward);
                if(r==5||r==10||r==16)at(roof+1,FOG);
                if(r>=7&&r<18&&r%2==0 && !spoke)stair(roof,STAIR,inward,true);
                if(spoke && r>=6 && r<=20) {
                    at(roof,run==0 || a==b?ALLOY:PEARL);
                    at(roof-1,r%5==0?SILL:FIN,inward);
                }
                if(r==18)at(roof,FASCIA);
            }
            // The lower suspended frame is a set of stepped physical housings.
            if(r>=5&&r<=7) {
                at(16,r==6?RIM:ALLOY);
                if(r==6)at(15,COFFER,inward);
                else stair(15,STAIR,r==5?inward:inward.getOpposite(),true);
                if(r==7&&spoke)at(17,SLAB);
            }
            if(r>=10&&r<=11) {
                at(19,r==10?FASCIA:JET);
                if(r==10)stair(18,TITANIUM_STAIR,inward,true);
                else at(18,spoke?SILL:FIN);
            }

            if(r>=23) {
                fill(1,roof,PEARL);
                fill(2,6,WINDOW);
                fill(11,15,WINDOW);
                if((run+2)%7<4) {
                    at(5,SUITE);
                    at(14,((x<0)==(z>0))?CABIN:SUITE);
                }
                at(1,ALLOY);at(7,SILL);at(10,FOG);at(16,FASCIA);
                if(corner || run==0) {
                    fill(1,roof,PEARL);
                    fill(3,5,JADE);fill(11,14,JADE);
                    at(2,FASCIA);at(15,SILL);
                }
            }
            if(r>=21 && r<=22 && (corner || run==0)) {
                fill(1,roof,PEARL);
                for(int h:new int[]{2,3,4,5,11,12,13,14})at(h,BRACE,inward);
                at(1,ALLOY);at(6,FASCIA);at(15,SILL);
                at(10,FOG);
            }
            if(r>=18 && r<=23) {
                at(8,ALLOY);at(9,PEARL);
                if(r==18) {
                    stair(8,TITANIUM_STAIR,inward,true);
                    at(9,FASCIA);at(10,GLASS);
                }
                if(r==19) {
                    at(7,corner || spoke?SILL:COFFER,inward);
                    at(8,FOG);
                }
                if(r==20)stair(7,STAIR,inward,true);
                if(r==21 && !corner)at(7,FIN);
                if(r==19 || r==20) {
                    at(17,PEARL);
                    if(r==19)stair(16,STAIR,inward,true);
                    else at(16,corner?SILL:COFFER,inward);
                }
            }

            // Inlaid pedestrian lanes. Stagger pale seams with graphite pavers
            // so strip lights only appear where they can actually illuminate a path.
            at(0,r>16?FOG:PEARL);
            if(r==11 || r==16)at(0,corner?SILL:ALLOY);
            if((r==10 || r==15) && (spoke || corner))at(0,JADE);
            if(run<=2 && r>4)at(0,FOG);
            if(run==3 && r>=6)at(0,SEAM,a==3?Direction.EAST:Direction.NORTH);
            if(run==4 && r>=7)at(0,ALLOY);
            if(a==0 && z>=8 && z<=16 && z%3==0)at(0,INLAY,Direction.NORTH);
            if(r>5 && r%5==1 && run==2)at(0,FROST);
            if(r==5 && run<=2)at(0,JET);
            if(r<=4) {
                at(0,JET);
                if(r==4)stair(1,TITANIUM_STAIR,inward.getOpposite(),false);
                if(r==3)at(1,spoke?FASCIA:PEARL);
                if(r==2)at(1,corner?RIM:ALLOY);
                if(r==1)at(1,BLUE);
                if(r==0)at(1,CORE);
            }
            if(x==0 && z==6)at(1,RECEIVER,Direction.SOUTH);
            if(a>=17 && a<=24) {
                if(z>=-11&&z<=-3) arch(z+7,x<0?SUMMIT_GATE:HALL_GATE);
                if(z>=3&&z<=11) arch(z-7,x<0?RETURN_GATE:CITY_GATE);
            }
            if(b==14 && a>=9 && a<=14) {
                if(a==9 || a>=13)planter(a==14);
                else at(1,SEAT,z>0?Direction.NORTH:Direction.SOUTH);
            }
            if(b==15 && a>=9 && a<=14) {
                at(1,ALLOY);at(2,a%3==0?SILL:LEAF);
            }
            if(a==20 && z==0) {
                clear(1,7);clear(10,13);at(0,LIFT);at(9,LIFT);
            }
        }

        void arch(int dz,ModuleType gate) {
            int d=Math.abs(dz),cap=6-Math.max(0,d-1);
            Direction towards=x<0?Direction.EAST:Direction.WEST;
            Direction center=dz>0?Direction.NORTH:Direction.SOUTH;
            ModuleType lamp=switch(gate) {
                case RETURN_GATE -> SUN;
                case SUMMIT_GATE -> FROST;
                case CITY_GATE -> JADE;
                default -> BLUE;
            };
            if(a>=20) {fill(1,7,JET);return;}
            if(a==19) {
                fill(1,7,ALLOY);
                if(d<4) {
                    for(int y=1;y<=cap;y++)at(y,gate,towards);
                    at(cap+1,lamp);
                } else {
                    fill(1,6,PEARL);at(1,ALLOY);at(5,lamp);
                }
            }
            if(a==18) {
                clear(1,7);
                if(d==4) {
                    fill(1,7,PEARL);
                    for(int h=2;h<=5;h++)at(h,BRACE,towards);
                    at(1,ALLOY);at(6,FASCIA);
                } else {
                    if(d==3)stair(1,TITANIUM_STAIR,center,false);
                    if(d<=1)at(7,COFFER,towards);
                    else stair(cap+1,TITANIUM_STAIR,center,true);
                    if(d>=2)fill(cap+2,7,PEARL);
                }
            }
            if(a==17) {
                if(d<=2)at(0,d==2?lamp:ALLOY);
                if(d==4) {
                    stair(1,STAIR,towards,false);
                    stair(6,STAIR,towards,true);at(7,PEARL);
                }
            }
        }

        void clinic() {
            if(z>=-24 && a>6) return;
            fill(-1,0,a<=2?FOG:PEARL);
            if(a==4||a==12)at(0,ALLOY);
            int roof=z>=-24 ? 8-Math.max(0,a-3):10-Math.max(0,a-9);
            clear(1,roof);
            fill(roof+1,roof+2,PEARL);
            if(a==5 || a==10)at(roof+1,COFFER);
            if(a==0 || a==6)at(roof+1,ALLOY);
            if(z==-37 || z==-23 || z==-30 || z==-43) {
                at(roof+1,ALLOY);
                at(roof,a%4==1?COFFER:FIN,Direction.EAST);
            }
            if(a==3)at(0,SEAM,Direction.EAST);
            if(z>=-24) {
                if(z==-21 && a<4)at(8,FASCIA);
                if(a>=4)stair(roof,STAIR,x<0?Direction.EAST:Direction.WEST,true);
                return;
            }
            if(z==-45 || a>=13) {
                fill(1,roof,PEARL);
                fill(3,Math.min(6,roof),z==-45?WINDOW:FOG);
                at(1,ALLOY);
                if(a==13 && z%4==0) {
                    fill(2,6,BRACE,x>0?Direction.WEST:Direction.EAST);
                    at(6,SILL);
                }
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
                    fill(2,5,GLASS);at(6,FASCIA);at(1,ALLOY);
                    if(a==6||a==7)at(7,JADE);
                }
                if(a==0)at(5,NUMBER,Direction.SOUTH);
                if(a==1)at(5,JADE);
                if(a==2)for(int h=1;h<=4;h++)at(h,BRACE);
                if(a>=3 && a<=9)at(8,WINDOW);
            }
            if((z==-26 || z==-28) && a==1)stair(4,STAIR,x>0?Direction.WEST:Direction.EAST,true);
            if(z==-26 && a==6)planter(false);
            if(z==-43 && a>=8 && a<=11)planter(a==8||a==11);
            if(a<=1 && (z==-28 || z==-26))at(0,MAT,z==-26?Direction.NORTH:Direction.SOUTH);
            if(z==-26 && a==4)at(1,x<0?RECORDER:SCANNER,Direction.SOUTH);
            if(z==-26 && (a==5 || a==3))at(1,BENCH,Direction.SOUTH);
            if(x==4 && z==-32)at(1,MEDIC,Direction.WEST);
            if(x==4 && (z==-31 || z==-33))at(1,BENCH,Direction.WEST);
            if(z<=-31 && z>=-40 && (a==8 || a==11)) {
                at(1,CAPSULE,z%2==0?Direction.SOUTH:Direction.NORTH);
                if(z%2==0){at(2,GLASS);at(3,COFFER);}
                else at(3,FIN);
                if(z==-31 || z==-40) {at(2,BRACE);at(3,FASCIA);}
            }
            if(z==-41 && a>=7 && a<12){
                for(int y=1;y<5;y++)at(y,RACK,Direction.SOUTH);
                at(5,FROST);
            }
            if(z<=-29 && z>=-33 && x==-4) at(1,SEAT,Direction.EAST);
            if(z==-30 && x==2)at(0,WAYMARK); // One-time admission marker, consumed on first visit.
        }

        void mouth() {
            Direction inward=x<0?Direction.EAST:Direction.WEST;
            if(z<=27 && a<=9) {
                int ceiling=11-Math.max(0,a-5);
                at(0,a<3?FOG:PEARL);
                clear(1,ceiling);
                fill(ceiling+1,ceiling+2,PEARL);
                boolean pier=z==18 || z==23 || z==27;
                if(pier) {
                    at(ceiling+1,ALLOY);
                    if(a>=5)stair(ceiling,STAIR,inward,true);
                    else at(ceiling,a==4?SILL:FIN);
                } else if(a==4)at(ceiling+1,COFFER,Direction.NORTH);
                if(a==3)at(0,SEAM,Direction.EAST);
                if(a==4)at(0,ALLOY);
                if(a==9) {
                    fill(1,6,pier?PEARL:WINDOW);
                    at(1,ALLOY);at(5,pier?FASCIA:SUITE);
                }
                if(a==8 && pier) {
                    stair(1,TITANIUM_STAIR,inward,false);
                    stair(6,STAIR,inward,true);
                }
            }
            if(z>=27 && z<=44){
                // A monumental stepped mouth with an inset inner frame. At the rim
                // the two material bands are separated by a full block of shadow.
                int h=15-Math.max(0,a-4);
                int outer=20-Math.max(0,a-6);
                if(a<=17 && z<=40) {
                    fill(-3,outer,PEARL);
                    if(a<=11) {
                        clear(1,h);
                        at(0,a<=2?FOG:PEARL);
                        if(a==3)at(0,SEAM,Direction.EAST);
                        if(a==4||a==10)at(0,ALLOY);
                        if(z%5==0) {
                            at(h+1,ALLOY);
                            if(a>=5)stair(h,STAIR,inward,true);
                            else at(h,a<3?SILL:COFFER);
                            if(a==11) {
                                for(int k=1;k<h;k++)at(k,BRACE,inward);
                                at(1,ALLOY);at(5,BLUE);
                            }
                            if(a==10)stair(1,TITANIUM_STAIR,inward,false);
                        } else {
                            if(a==4)at(h+1,FASCIA);
                            if(a==11 && z%5==2)at(0,FROST);
                        }
                    }
                    if(a==12) {
                        fill(1,6,WINDOW);
                        at(1,ALLOY);at(5,z%5==2?SILL:SUITE);
                    }
                    if(z==40) {
                        if(a<=11) {at(h+1,BLUE);at(h+2,ALLOY);}
                        if(a==12) {fill(1,8,BLUE);at(9,ALLOY);}
                        if(a>=13) {fill(1,8,ALLOY);at(6,SILL);}
                    }
                }
                if(z>=41 && z<=44 && a<=19) {
                    at(0,a<=2?FOG:PEARL);
                    if(a==3)at(0,SEAM,Direction.EAST);
                    if(a==4||a==10)at(0,ALLOY);
                    if(a<=11)clear(1,20);
                    if(z==41 || z==42) {
                        if(a<=12) {
                            fill(h+2,outer,ALLOY);
                            if(z==42) {
                                fill(h+3,outer,PEARL);
                                if(a<=5)at(h+3,SILL);
                                else stair(h+2,TITANIUM_STAIR,inward,true);
                                if(a==0)at(19,SEAL,Direction.SOUTH);
                                if(a==1||a==2)at(19,JADE);
                            }
                        } else if(a<=17) {
                            fill(1,outer,z==41?ALLOY:PEARL);
                            if(a==13) {
                                fill(1,7,JADE);
                                at(8,FASCIA);
                            }
                            if(a==15 && z==42) {
                                fill(1,outer-1,BRACE);
                                at(4,SILL);at(outer-1,FASCIA);
                            }
                            if(a==17)fill(1,outer-1,ALLOY);
                        }
                    }
                    if(z==43 && a>=13 && a<=17) {
                        stair(1,TITANIUM_STAIR,Direction.SOUTH,false);
                        if(a==15)at(2,BEACON);
                    }
                    if(z==44&&a>=14&&a<=16)planter(a==15);
                }
                if(a>17 && a<=19 && z<40 && z>=32) {
                    fill(-3,10-(a-16),JET);
                    fill(1,5,FOG);
                    if(z==38)fill(2,4,FROST);
                }
            }
        }

        // A straight lamp standard built out of the same cornices as the arcade.
        void boulevardLamp() {
            Direction front=x<0?Direction.EAST:Direction.WEST;
            if(a==10) {
                at(1,ALLOY);fill(2,4,BRACE,front);at(5,FASCIA);at(6,SLAB);
            }
            if(a==9) {stair(4,TITANIUM_STAIR,front,true);at(5,PEARL);}
            if(a==8) {at(5,COFFER,front);at(6,SLAB);}
        }

        void district() {
            int dz=Math.abs(z-96);
            int plaza=oct(a,dz);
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
                    if(!avenue && !cross && ((a+2)%8==0 || (z+2)%8==0))at(0,ALLOY);
                }
                if(canal && !avenue && !cross && plaza>=25) {
                    if(a==12 || a==18 || dz==14 || dz==19){fill(-6,0,ALLOY);at(1,GLASS);}
                    else if(x%4==0 || z%4==0)at(-7,BLUE);
                }
                if(a<=2 && (!cross || z<=50))at(0,FOG);
                if(dz>15) {
                    if(a==3)at(0,SEAM,Direction.EAST);
                    if(a==4 || a==7)at(0,ALLOY);
                    if(a==4 && z%6==0)at(0,SILL);
                }
                if(dz==6 && a>15)at(0,SEAM);
                if(z>=45 && !cross && plaza>20) {
                    if(z%10==3 && z>53)boulevardLamp();
                    if(a==9 && z%10>=5 && z%10<=7)at(1,SEAT,x<0?Direction.EAST:Direction.WEST);
                    if(a==10 && z%10>=4 && z%10<=8)planter(z%10==4||z%10==8);
                    if(a==9 && (z%10==4 || z%10==8))at(1,SLAB);
                }
            }
            if(plaza<=20)square(plaza,dz);
            for(var tower:TOWERS) {
                if(Math.abs(tower.x-x)<=tower.rx+3 && Math.abs(tower.z-z)<=tower.rz+3) tower(tower);
            }
            // The lower chords and upside-down treads are the actual bridge,
            // leaving all five blocks of the upper gangway clear at both ends.
            for(int center:new int[]{62,134}) {
                int w=Math.abs(z-center);
                if(a<=32 && w<=3) {
                    at(15,ALLOY);at(16,w==3?FASCIA:w==2?FOG:PEARL);
                    clear(17,21);
                    if(w==3) {
                        at(17,GLASS);
                        stair(15,STAIR,z<center?Direction.NORTH:Direction.SOUTH,true);
                        if(a%7==0)at(17,BEACON);
                    } else if(w==2)at(15,SILL);
                    if(w==0 && a%6==0)at(14,COFFER,Direction.EAST);
                    if(w==0 && a==8) {at(0,LIFT);at(16,LIFT);}
                }
            }
            if(a<=2 && z==106){
                fill(1,6,a==2?PEARL:HALL_GATE);
                if(a==2){fill(2,5,BRACE);at(1,ALLOY);}
                at(7,FASCIA);at(8,SLAB);
            }
        }

        void square(int r,int dz) {
            Direction inward=toward(x,z-96);
            int side=Math.min(a,dz);
            at(0,r>16?FOG:PEARL);
            if(r==9||r==14)at(0,side<=2?SEAM:ALLOY,side==a?Direction.EAST:Direction.NORTH);
            if(r==13&&side%4==0)at(0,SUN);
            if(r==6)stair(1,TITANIUM_STAIR,inward.getOpposite(),false);
            if(r<=5) {
                at(1,r==5?FASCIA:r==4?PEARL:r==3?ALLOY:r==2?BLUE:FROST);
                if(r==0)at(1,CORE);
            }
            // Four hollow piers, teal spines and a continuous stepped crown.
            if(r>=15&&r<=18) {
                at(18,r==16?ALLOY:PEARL);at(19,r==17?RIM:FASCIA);
                if(r==15||r==18)stair(17,STAIR,r==15?inward:inward.getOpposite(),true);
                else at(17,side%5==0?SILL:ALLOY);
            }
            if(r>=12&&r<=13){at(21,r==12?FASCIA:PEARL);at(20,r==12?FIN:COFFER,inward);}
            if(r>=15&&r<=18 && side>=9) {
                fill(1,17,PEARL);
                fill(1,2,ALLOY);at(3,FASCIA);
                for(int h=4;h<16;h++) {
                    if(side==9)at(h,BRACE,inward);
                    else if(r==15 || r==18)at(h,a==dz?SILL:JADE);
                }
                at(15,FASCIA);at(16,ALLOY);
            }
            if(r==14&&side>=9) {
                stair(1,STAIR,inward,false);stair(15,STAIR,inward,true);
                at(16,PEARL);at(17,FASCIA);
            }
            if(r==13&&side>=8)planter(side==9);
            if(a==0 && z==88)at(1,RECEIVER,Direction.NORTH);
        }

        void tower(Tower t) {
            int dx=x-t.x,dz=z-t.z;
            int u=Math.abs(dx),v=Math.abs(dz);
            int sx=t.rx-u,sz=t.rz-v;
            int chamfer=3+t.cut;
            int inset=Math.min(Math.min(sx,sz),sx+sz-chamfer);
            if(inset< -2)return;
            int pitch=switch(t.cut) {
                case 0 -> -Math.abs(dx)/4;
                case 1 -> Math.floorDiv(dx,4);
                case 2 -> Math.floorDiv(dz,4);
                default -> -Math.floorDiv(dx,4);
            };
            int height=t.height+pitch*3;
            int level=Math.min(48,t.height/8*8-8);
            Direction outside=toward(dx,dz).getOpposite();
            boolean corner=sx+sz<=chamfer+1;
            int along=sx<sz?dz:dx;
            int trim=Math.abs(sx-sz);
            boolean rib=corner && trim>=chamfer-1;
            boolean upright=Math.abs(along)==3||Math.abs(along)==8||rib;
            ModuleType accent=switch(t.cut){
                case 1 -> JADE;
                case 2 -> FOG;
                case 3 -> ALLOY;
                default -> PEARL;
            };
            if(inset>=0) {
                fill(-6,0,PEARL);
                clear(1,height);
                for(int y=8;y<level;y+=8)at(y,PEARL);
                for(int y=level;y<height;y+=4)at(y,FOG);
                // Close the vertical face of each three-block setback at the roof.
                fill(height-3,height-1,ALLOY);
                at(height,PEARL);
            }
            // Window banks sit one block behind staggered structural ribs.
            // A few amber offices interrupt the cold reflection of the basin.
            if(inset>=-2&&inset<=1)for(int h=1;h<=height;h++) {
                int skin=h>t.height*3/4?1:0,offset=inset-skin;
                int bank=Math.floorMod(Math.floorDiv(along+3,4)*5+Math.floorDiv(h-1,4)*3+t.x,11);
                if(offset==0) {
                    ModuleType part=WINDOW;
                    if(h%4==0)part=ALLOY;
                    else if(corner&&h>16&&trim<=2&&h%8==2)part=t.cut%2==1?SUITE:CABIN;
                    else if(h%4==3&&bank<=3)part=bank==1||bank==2?CABIN:SUITE;
                    if(h%16==0)part=FASCIA;
                    if(h==1||h==9)part=ALLOY;
                    if(h==height-2)part=RIM;
                    if(h>=height-1)part=PEARL;
                    at(h,part);
                } else if(offset==-1) {
                    if(upright)at(h,rib&&h>16?accent:PEARL);
                    if(corner && !rib && h>16 && trim<=1) {
                        if(t.cut==0 || t.cut==2)at(h,h%8==6?SUITE:WINDOW);
                        else if(h%16<4)at(h,h%16==3?SILL:accent);
                    }
                    if(h%16==0)at(h,FASCIA);
                    if(h%16==15 && !upright)stair(h,TITANIUM_STAIR,outside,true);
                    if(h==8)at(h,SILL);
                    if(h==height-1 || h==height)at(h,h==height?PEARL:ALLOY);
                } else if(offset==-2 && h%16==0)at(h,SLAB);
            }
            boolean pass=u<=2&&sz<4 || v<=2&&sx<4;
            if(pass) {
                clear(1,5);at(0,PEARL);
                if(inset==0)at(6,COFFER,outside);
                if(inset==-1 && Math.abs(along)==2)stair(5,STAIR,outside,true);
            }
            if(inset>1) {
                if(u==4&&v==4)fill(1,level,BRACE);
                if(u==3||v==3)for(int h=7;h<level;h+=8)at(h,COFFER);
                if(dx==0&&dz==0)for(int h=0;h<level;h+=8)at(h,LIFT);
                if(u==5&&v<3)at(1,SEAT,dx<0?Direction.EAST:Direction.WEST);
                if(u==5&&v==3)planter(false);
                if(dx==0&&dz==-5)at(1,BENCH,Direction.SOUTH);
            }
        }
    }
}
