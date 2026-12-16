package com.abovethememe.photo;

import com.abovethememe.core.dayun.DayunMotion;
import com.abovethememe.entity.DayunTruckEntity;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModItems;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Isolated test save, OOB_QA_DAYUN=1. Server runs the real truck AI. No poses are injected. */
final class DayunTest {
    private static volatile int phase=-3;
    private static int previous,wait;
    private static Mob cow;
    private static DayunTruckEntity mech,coast;
    private static Photo film;
    private static boolean wall,pressed;
    private static int viewTime;
    private static final String[] EVENTS={"DayunCharge","DayunTransform","DayunChase","DayunLift",
            "DayunSlam","DayunFold","DayunCoast","DayunBump","DayunCrash","DayunLift"};
    private static final int[] OFFSET={2,14,6,7,0,6,2,0,0,7};

    private static void check(boolean valid,String why) {
        if (!valid) throw new AssertionError("DAYUN-FAIL "+phase+" "+why);
    }
    static void server() {
        if (phase>=90 || mech==null) return;
        try {
            var level=(ServerLevel)mech.level();
            if (wall && mech.getDayunState()==DayunTruckEntity.STATE_MECH_TRANSFORM) barrier(level,false);
            if (coast!=null && !pressed && coast.getDayunState()==DayunTruckEntity.STATE_TRUCK_CHARGE
                    && coast.getStateTicks()==1) {
                var p=level.players().get(0);
                pressed=true;
                p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                p.connection.teleport(2.5,-60,4,-100,4);
                Finger.attach(p,true);
                Finger.touch(p,coast.getId());
                check(Finger.quiet(coast,5),"suppression");
                Finger.attach(p,false);
                p.connection.teleport(1.5,-60,8,-90,3);
            }
        } catch (Throwable ex) { ex.printStackTrace();phase=99; }
    }
    static void tick(Minecraft mc,int tick) {
        if (tick>1450 || phase>=16) {
            System.out.println(phase==16?"DAYUN-PASS":"DAYUN-FAIL stopped in "+phase);
            mc.stop();
            return;
        }
        int step=phase;
        if (step!=previous) { previous=step;wait=0; }
        int time=++wait;
        if (step<5 && mc.screen!=null) mc.setScreen(null);
        if (time==10) mc.getToasts().clear();
        if (time==22 && step>=5) {
            try {
                if (step<15) inspect(step);
                Screenshot.grab(mc.gameDirectory,"dayun-"+step+".png",mc.getMainRenderTarget(),msg->{});
            } catch (Throwable ex) { ex.printStackTrace();phase=99;return; }
        }
        if (time!=34) return;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            if (phase!=step) return;
            try {
                advance(server.getPlayerList().getPlayers().get(0),step);
                System.out.println("DAYUN-STEP "+phase+(film==null?"":" time="+film.time+" end="+film.end));
                phase++;
            } catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }
    private static PhotoProps.Pose truck(CompoundTag clock,double time) {
        var rows=clock.getList(PhotoProps.KEY,10);
        for (var raw:rows) {
            var row=(CompoundTag)raw;
            if (row.getInt("Kind")!=PhotoDayun.TRUCK) continue;
            var pose=PhotoProps.pose(rows,row,time);
            if (pose!=null && pose.truck()!=null && (time<cue("DayunCoast") || time>=cue("DayunCrash")
                    ?pose.truck().quiet()==0:pose.truck().quiet()>0)) return pose;
        }
        throw new AssertionError("DAYUN-FAIL missing pose "+time+" rows="+rows.size());
    }
    private static void inspect(int step) {
        var packet=Viewer.clock();
        int t=packet.getInt("Time");
        check(packet.getBoolean("Inside") && t==viewTime,"clock "+t+" expected "+viewTime);
        var pose=truck(packet,t);
        var rig=pose.truck();
        System.out.println("DAYUN-CLIENT "+step+" "+EVENTS[step-5]+" t="+t+" "+rig);
        if (step==6) check(rig.phase()>.45 && rig.phase()<.7,"transform");
        if (step==7) check(rig.weight()>.1 && pose.at().distanceTo(truck(packet,t+.5).at())>.02,"no motion");
        if (step==8 || step==14) check(rig.smash()==8,"seek into lift");
        if (step>=8 && step<=10 || step==14) {
            var animal=Viewer.figure(cow.getUUID());
            check(animal!=null,"no cow");
            var flat=Viewer.paperPose(animal);
            System.out.println("DAYUN-FLAT "+step+" "+(flat==null?"body":flat.getSurfaceMode()+" "+flat.getAttachedFace()));
            if (step==9 || step==10) check(flat!=null && flat.getAttachedFace()==Direction.UP,"missing impact");
            else check(flat==null,"early impact");
        }
        if (step==9) check(rig.smash()==DayunMotion.IMPACT,"wrong contact");
        if (step==10) check(rig.state()==4 && rig.ticks()==6,"fold");
        if (step==11 || step==12) check(rig.quiet()>0 && rig.ticks()==1 &&
                rig.spin()!=truck(packet,t+.5).truck().spin(),"coast");
        if (step==13) check(rig.state()==1 && rig.quiet()==0,"collision");
    }
    private static int cue(String kind) {
        for (var group:film.cues.entrySet()) for (var row:group.getValue())
            if (kind.equals(row.getString("Cue"))) return group.getKey();
        throw new AssertionError("DAYUN-FAIL missing "+kind+" markers="+film.markers);
    }
    private static Mob target(ServerLevel sl,EntityType<? extends Mob> kind,double x) {
        var mob=kind.create(sl);
        mob.setNoAi(true);
        mob.moveTo(x,-60,9.5,105,0);
        mob.yBodyRot=105; mob.setYHeadRot(105);
        sl.addFreshEntity(mob);
        return mob;
    }
    private static DayunTruckEntity vehicle(ServerLevel sl,Mob target) {
        var t=ModEntities.DAYUN_TRUCK.get().create(sl);
        t.moveTo(target.getX(),-60,1.5,0,0);
        t.beginAmbush(target,0);
        check(sl.addFreshEntity(t),"spawn");
        return t;
    }
    private static void barrier(ServerLevel level,boolean up) {
        wall=up;
        for (var pos:BlockPos.betweenClosed(8,-60,4,12,-57,4))
            level.setBlock(pos,up?Blocks.STONE_BRICKS.defaultBlockState():Blocks.AIR.defaultBlockState(),3);
    }
    private static void street(ServerLevel level) {
        level.setDayTime(11100);
        for (int x=0;x<=15;x++) for (int z=0;z<=15;z++) {
            var surface=x==4 || x==14?Blocks.WHITE_CONCRETE:x==8 && z%5<3?Blocks.YELLOW_CONCRETE:
                    x>=5 && x<14?Blocks.GRAY_CONCRETE:x>=3?Blocks.SMOOTH_STONE:Blocks.GRASS_BLOCK;
            level.setBlock(new BlockPos(x,-61,z),surface.defaultBlockState(),2);
            if (x==15) level.setBlock(new BlockPos(x,-60,z),Blocks.OAK_LEAVES.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT,true),2);
        }
        for (int z:new int[]{2,8,14}) {
            for (int y=-60;y<=-57;y++) level.setBlock(new BlockPos(15,y,z),Blocks.COBBLESTONE_WALL.defaultBlockState(),3);
            level.setBlock(new BlockPos(15,-56,z),Blocks.SEA_LANTERN.defaultBlockState(),2);
        }
        barrier(level,true);
    }
    private static void seek(ServerPlayer p,int step) {
        int i=step-5;
        viewTime=cue(EVENTS[i])+OFFSET[i];
        var m=Photos.current;
        m.seek(film,viewTime);
        if (step==5) m.enter(p,film,new Vec3(1.5,-60,8),false);
        else {
            var anchor=new CompoundTag();
            film.props.window(film,new Vec3(film.dx+8,-60,film.dz+8),anchor);
            var pos=truck(anchor,viewTime).at();
            boolean tall=i>=1 && i<=4 || step==14;
            double z=pos.z+(tall?4.6:5.0);
            double x=Math.max(film.dx+1,pos.x-(tall?7.4:6.7));
            p.connection.teleport(x,-59.5,Math.min(film.dz+14.8,z),-115,tall?-7:5);
        }
    }
    private static void advance(ServerPlayer p,int step) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        switch (step) {
            case -3 -> {
                p.connection.teleport(1.5,-60,8,-90,3);
                street(sl);
                cow=target(sl,EntityType.COW,10.5);
                p.getPersistentData().putInt("OobBefore",1);
                p.getPersistentData().putInt("OobAfter",1);
                p.setItemInHand(MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
                mech=vehicle(sl,cow);
            }
            case -2 -> PhotoActions.begin(p,p.getMainHandItem(),false,null);
            case -1 -> {
                film=m.album.active.values().stream().filter(f->f.subjects.contains(cow.getUUID())).findFirst().orElseThrow();
                film.data.putString("Title","刹不住了");
                check(film.data.getByteArray("Print").length==PhotoCatalog.BYTES*4,"background");
                check(cue("DayunCharge")<0,"pre-roll");
            }
            case 0 -> coast=vehicle(sl,target(sl,EntityType.PIG,6.5));
            case 1 -> {
                check(pressed,"finger");
                vehicle(sl,target(sl,EntityType.SHEEP,12.5));
            }
            case 2 -> check(cue("DayunSlam")>0 && cue("DayunBump")>0 && cue("DayunCrash")>0,"contacts");
            case 3 -> {
                System.out.println("DAYUN-MARKERS "+film.markers);
                check(film.cues.values().stream().flatMap(List::stream).filter(r->"DayunSlam".equals(r.getString("Cue"))).count()==1,
                        "slam repeated");
            }
            case 4,5,6,7,8,9,10,11,12,13 -> seek(p,step+1);
            case 14 -> {
                check(m.studio().getEntitiesOfClass(DayunTruckEntity.class,p.getBoundingBox().inflate(48)).isEmpty(),
                        "live truck in replay");
                m.leave(p,film);
                var paper=PhotoCatalog.paper(film.card());
                p.setItemInHand(MAIN_HAND,paper);
                PhotoActions.open(p,paper);
            }
            case 15 -> {
                var file=m.album.export(film);
                var data=PhotoPort.read(file);
                var imported=new Photo(data,22);
                imported.time=cue("DayunSlam");
                var window=new CompoundTag();
                imported.props.window(imported,PhotoLens.from(imported).eye(),window);
                check(truck(window,imported.time).truck().smash()==13,"portable pose");
                var wire=new java.io.ByteArrayOutputStream();
                NbtIo.write(window,new java.io.DataOutputStream(wire));
                System.out.println("DAYUN-FILE "+file+" props-window-nbt="+wire.size()+" bytes="+java.nio.file.Files.size(file));
            }
        }
    }
}
