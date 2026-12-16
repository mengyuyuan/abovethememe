package com.abovethememe.photo;

import com.abovethememe.core.conceptknife.RuleLayer;
import com.abovethememe.core.egg.EggBond;
import com.abovethememe.core.egg.EggCord;
import com.abovethememe.client.egg.EggMouth;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.registry.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** OOB_QA_CONTACT=1. Only the isolated, newly created flat test save. */
final class ContactTest {
    private static volatile int phase=-3;
    private static int previous,wait,bite,join,touch,recover,release,left,right;
    private static Mob pig;
    private static ImpostorEntity imp;
    private static Photo film;
    private static UUID player;
    private static String name;
    private static ItemStack spare;
    private static void check(boolean valid,String why) {
        if (!valid) throw new AssertionError("CONTACT-FAIL "+phase+" "+why);
    }
    static void tick(Minecraft mc,int tick) {
        if (tick==2 || tick==12) {
            var target=mc.getMainRenderTarget();
            System.out.println("CONTACT-IMAGE "+target.width+"x"+target.height);
            if (tick==12 && (target.width<=1 || target.height<=1)) {
                System.out.println("CONTACT-FAIL framebuffer unavailable");
                mc.stop();
                return;
            }
        }
        if (tick>950 || phase>=16) {
            System.out.println(phase==16?"CONTACT-PASS":"CONTACT-FAIL stopped in "+phase);
            mc.stop();
            return;
        }
        int step=phase;
        if (step!=previous) { previous=step;wait=0; }
        int time=++wait;
        if (mc.screen!=null) mc.setScreen(null);
        if (time==12) mc.getToasts().clear();
        if ((time==16 || step==8 && time==23) && step>=6 && step!=14) {
            try {
                inspect(step);
                if (time==16) Screenshot.grab(mc.gameDirectory,"contact-"+step+".png",mc.getMainRenderTarget(),msg->{});
            } catch (Throwable ex) { ex.printStackTrace();phase=99;return; }
        }
        if (time!=(step==4?256:26)) return;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            if (phase!=step) return;
            try {
                advance(server.getPlayerList().getPlayers().get(0));
                System.out.println("CONTACT-STEP "+phase+(film==null?"":" time="+film.time+" end="+film.end));
                phase++;
            } catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }

    private static void inspect(int step) {
        var packet=Viewer.clock();
        int tick=packet.getInt("Time");
        var face=Viewer.figure(imp.getUUID());
        var wearer=Viewer.figure(player);
        var friend=Viewer.figure(pig.getUUID());
        check(wearer!=null && face!=null && friend!=null,"missing figure "+wearer+" "+face+" "+friend);
        var human=Viewer.gesture(wearer);
        var animal=Viewer.gesture(friend);
        boolean exposed=tick>=touch && tick<recover;
        System.out.println("CONTACT-VIEW "+step+" t="+tick+" head="+human.roll()+" pig="+animal.roll()+" bite="+animal.bite()
                +" finger="+human.age()+" reach="+human.reach()+" face="+face.getType());
        check(EggMouth.has(wearer)==(tick<release) && EggMouth.has(friend)==(tick>=bite && tick<release),"shell");
        check(!EggMouth.has(face) && !Viewer.gesture(face).joined(),"shared skin received live effects");
        check(human.joined()==(tick>=join && tick<release),"finger");
        check(exposed?face instanceof ImpostorEntity actor && actor.isExposed():
                face instanceof com.abovethememe.client.slice.PhotoDouble,"disguise at "+tick);
        var msg=new CompoundTag();
        msg.putInt("Number",1);msg.putUUID("Subject",imp.getUUID());
        check(PhotoView.name(msg).equals(name+" · 1"),"tracking label "+PhotoView.name(msg));
        if (step==6) check(tick==bite+2 && animal.bite()==2,"opening "+animal.bite());
        if (step==7) check(human.age()>=8 && human.age()<=10,"joining");
        if (step==8 || step==15) check(tick==touch+4 && human.reach()>.99,"press");
        if (step==9) check(human.roll()==20,"left");
        if (step==10) check(human.roll()==60,"right");
    }
    private static int cue(String kind) {
        for (var group:film.cues.entrySet()) for (var row:group.getValue())
            if (kind.equals(row.getString("Cue"))) return group.getKey();
        throw new AssertionError("CONTACT-FAIL missing "+kind+" marks="+film.markers);
    }
    private static CompoundTag pose(Photo f,UUID who,int at) {
        f.time=at;
        for (var raw:FrameHistory.poses(f)) {
            var row=(CompoundTag)raw;
            if (row.getUUID("Key").equals(who)) return row;
        }
        throw new AssertionError("Missing pose "+who+" at "+at);
    }
    private static void watch(ServerPlayer p,double x,double z,float yaw,float pitch,int tick) {
        p.connection.teleport(film.dx+x,-60,film.dz+z,yaw,pitch);
        Photos.current.seek(film,tick);
    }
    private static void advance(ServerPlayer p) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        switch (phase) {
            case -3 -> {
                player=p.getUUID();name=p.getGameProfile().getName();
                sl.setDayTime(10500);
                for (int x=0;x<16;x++) {
                    for (int z=0;z<16;z++) sl.setBlock(new BlockPos(x,-61,z),Blocks.GRASS_BLOCK.defaultBlockState(),2);
                    sl.setBlock(new BlockPos(x,-60,14),Blocks.OAK_FENCE.defaultBlockState(),3);
                    if (x%3==0) sl.setBlock(new BlockPos(x,-60,13),Blocks.POPPY.defaultBlockState(),2);
                }
                p.connection.teleport(8.5,-60,4,0,6);
                pig=EntityType.PIG.create(sl);
                pig.setNoAi(true);pig.moveTo(7.4,-60,10.4,180,0);pig.setYHeadRot(180);
                sl.addFreshEntity(pig);
                imp=ModEntities.IMPOSTOR.get().create(sl);
                imp.moveTo(10.2,-60,10.4,180,0);imp.setYHeadRot(180);
                imp.setNoAi(true);imp.setPersistenceRequired();sl.addFreshEntity(imp);
                imp.setMimicIdentity(player,name,new ItemStack(Items.APPLE));
                p.getPersistentData().putInt("OobBefore",1);
                p.getPersistentData().putInt("OobAfter",1);
            }
            case -2 -> {
                p.setItemInHand(MAIN_HAND,new ItemStack(ModItems.QUANTUM_EGG.get()));
                check(EggBond.place(p,p,p.getMainHandItem()),"first shell");
                spare=p.getMainHandItem();
                p.setItemInHand(MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            }
            case -1 -> PhotoActions.begin(p,p.getMainHandItem(),false,null);
            case 0 -> {
                film=m.album.active.values().stream().filter(f->f.subjects.contains(pig.getUUID())).findFirst().orElseThrow();
                film.data.putString("Title","嘴里藏了什么");
                check(cue("Bite")<0,"first bite");
                p.connection.teleport(8.5,-60,7.2,17,9);
                p.setItemInHand(MAIN_HAND,spare);
            }
            case 1 -> {
                check(EggBond.place(p,pig,p.getMainHandItem()),"second shell");
                p.connection.teleport(8.5,-60,7.2,-28,2);
            }
            case 2 -> {
                p.setItemInHand(MAIN_HAND,new ItemStack(ModItems.NIETZSCHE_FINGER.get()));
                p.getMainHandItem().getItem().use(sl,p,MAIN_HAND);
                check(Finger.attached(p),"join");
                p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            }
            case 3 -> {
                Finger.touch(p,imp.getId());
                check(Finger.quiet(imp,5),"pressure");
            }
            case 4 -> {
                check(!Finger.quiet(imp,5),"restore");
                p.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                var focus=new RuleLayer.Focus(p,OpenTraitSeverScreenPacket.MODE_ENTITY,pig,BlockPos.ZERO,ItemStack.EMPTY);
                var cord=new EggCord();
                var entries=new ArrayList<OpenTraitSeverScreenPacket.TraitEntry>();
                cord.list(focus,entries);
                check(entries.size()==1,"egg relation");
                var shells=cord.cut(focus,entries.get(0).keyId().substring(cord.prefix().length()));
                check(EggBond.paired(shells) && !EggBond.wearing(pig) && !EggBond.wearing(p),"release");
                p.setItemInHand(MAIN_HAND,shells);
                Finger.attach(p,false);
            }
            case 5 -> {
                for (var group:film.cues.entrySet()) for (var row:group.getValue())
                    if (group.getKey()>0 && "Bite".equals(row.getString("Cue"))) bite=group.getKey();
                join=cue("Join");touch=cue("Touch");recover=cue("RestoreFace");release=cue("Spit");
                check(bite>0 && join>bite && touch>join && Math.abs(recover-touch-240)<=1 && recover<=release,"events "+film.markers);
                var anchor=pose(film,player,touch+18);
                left=anchor.getInt("T")+Math.floorMod(21-(anchor.getInt(PhotoGesture.MOUTH)&127),80);
                right=left+40;
                p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                m.seek(film,bite+2);
                m.enter(p,film,new Vec3(7.4,-60,8.45),false);
                watch(p,7.4,8.45,0,26,bite+2);
            }
            case 6 -> watch(p,10.5,6.5,46,9,join+9);
            case 7 -> watch(p,11.8,6.1,45,8,touch+4);
            case 8 -> watch(p,8.96,8.08,152,3,left);
            case 9 -> watch(p,8.96,8.08,152,3,right);
            case 10 -> watch(p,10.2,8.45,0,6,recover-3);
            case 11 -> watch(p,10.2,8.45,0,6,recover+1);
            case 12 -> watch(p,8.96,8.08,152,3,release+6);
            case 13 -> {
                var msg=new CompoundTag();
                msg.putUUID("Id",film.id);msg.putInt("Speed",-4);
                PhotoActions.request(p,"speed",msg);
            }
            case 14 -> {
                check(film.time<release,"reverse");
                var msg=new CompoundTag();
                msg.putUUID("Id",film.id);msg.putInt("Time",touch+4);
                PhotoActions.request(p,"seek",msg);
                watch(p,11.8,6.1,45,8,touch+4);
            }
            case 15 -> {
                check(!EggBond.wearing(p) && !EggBond.wearing(pig) && !Finger.attached(p) && !Finger.quiet(imp,5),"replayed authority");
                m.leave(p,film);m.seek(film,0);
                var file=m.album.export(film);
                var data=PhotoPort.read(file);
                var imported=new Photo(data,22);
                var host=pose(imported,player,touch+4);
                var animal=pose(imported,pig.getUUID(),touch+4);
                check(host.contains(PhotoGesture.HAND) && host.contains(PhotoGesture.MOUTH) && animal.contains(PhotoGesture.MOUTH)
                        && !pose(imported,player,release+6).contains(PhotoGesture.MOUTH),"export");
                String frames=data.getList("Frames",10).toString();
                for (String key:List.of("abovethememe:shell","OobNietzsche","Nietzsche5","lastWords","lastPos","bound","giver"))
                    check(!frames.contains(key),"exported "+key);
                System.out.println("CONTACT-FILE "+file+" bytes="+java.nio.file.Files.size(file)+" bite="+bite+
                        " join="+join+" touch="+touch+" recover="+recover+" release="+release+" cheeks="+left+","+right);
            }
        }
    }
}
