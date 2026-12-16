package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Real breeding, one frame on either side of the birth, and a portable copy. */
final class LambTest {
    private static volatile int phase=-1;
    private static int previous,wait,birth,shear,fleece;
    private static Sheep first,second,child;
    private static Photo film;
    private static void check(boolean ok,String msg) {
        if (!ok) throw new AssertionError("LAMB-FAIL step="+phase+" "+msg);
    }
    static void tick(Minecraft mc,int tick) {
        if (tick>520 || phase>=11) {
            System.out.println(phase==11?"LAMB-PASS":"LAMB-FAIL stopped in "+phase);
            mc.stop();
            return;
        }
        int step=phase;
        if (step!=previous) { previous=step;wait=0; }
        if (++wait==18 && step>=6) {
            try {
                var adult=(Sheep)Viewer.figure(first.getUUID());
                var baby=(Sheep)Viewer.figure(child.getUUID());
                check(adult!=null && adult.getColor()==DyeColor.BLUE && adult.isSheared()==(step!=8),"wrong fleece");
                check(Viewer.figure(second.getUUID())!=null,"missing mate");
                if (step==6 || step==9) check(baby==null,"early lamb");
                else check(baby!=null && baby.isBaby() && mc.level.getEntity(baby.getId())==null,"missing or live lamb");
                Screenshot.grab(mc.gameDirectory,"lamb-"+step+".png",mc.getMainRenderTarget(),msg->{});
            } catch (Throwable ex) { ex.printStackTrace(); phase=99;return; }
        }
        if (wait<28) return;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            if (phase!=step) return;
            try {
                advance(server.getPlayerList().getPlayers().get(0));
                System.out.println("LAMB-STEP "+phase+(film==null?"":" time="+film.time+" end="+film.end+" markers="+film.markers));
                phase++;
            } catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }
    private static int stamp(String kind,Sheep actor) {
        return film.cues.entrySet().stream().filter(e->e.getValue().stream().anyMatch(r->
                kind.equals(r.getString("Cue")) && r.hasUUID("Actor") && actor.getUUID().equals(r.getUUID("Actor"))))
                .findFirst().orElseThrow(()->new AssertionError("Missing "+kind)).getKey();
    }
    private static long count(Photo f,int time) {
        f.time=time;
        return FrameHistory.poses(f).stream().map(CompoundTag.class::cast).filter(row->
                row.getUUID("Key").equals(child.getUUID()) && row.getBoolean("Baby")).count();
    }
    private static void advance(ServerPlayer p) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        switch (phase) {
            case -1 -> {
                sl.setDayTime(1000);
                for (int x=0;x<16;x++) for (int z=0;z<16;z++)
                    sl.setBlock(new BlockPos(x,-61,z),Blocks.GRASS_BLOCK.defaultBlockState(),2);
                p.connection.teleport(8.5,-60,5.5,0,13);
                first=EntityType.SHEEP.create(sl);
                second=EntityType.SHEEP.create(sl);
                for (var sheep:List.of(first,second)) {
                    float yaw=sheep==first?-130:130;
                    sheep.moveTo(sheep==first?9.75:7.25,-60,9.7,yaw,0);
                    sheep.yBodyRot=yaw;
                    sheep.setYHeadRot(yaw);
                    sheep.setNoAi(true);
                    sl.addFreshEntity(sheep);
                }
                p.getPersistentData().putInt("OobBefore",1);
                p.getPersistentData().putInt("OobAfter",1);
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            }
            case 0 -> PhotoActions.begin(p,p.getMainHandItem(),false,null);
            case 1 -> {
                film=m.album.active.values().stream().filter(f->f.subjects.contains(first.getUUID())).findFirst().orElseThrow();
                check(film.subjects.contains(second.getUUID()),"only one parent in shot");
                film.data.putString("Title","牧场的新成员");
                first.setColor(DyeColor.BLUE);
            }
            case 2 -> {
                first.shear(SoundSource.PLAYERS);
                first.setInLove(null);
                second.setInLove(null);
            }
            case 3 -> {
                first.spawnChildFromBreeding(sl,second);
                child=sl.getEntitiesOfClass(Sheep.class,first.getBoundingBox().inflate(2),Sheep::isBaby).get(0);
                child.setNoAi(true);
            }
            case 4 -> {
                child.moveTo(8.5,-60,9,170,0);
                child.yBodyRot=170;
                child.setYHeadRot(170);
                first.ate();
            }
            case 5 -> {
                check(sl.getEntity(child.getUUID())==child,"recording removed lamb");
                shear=stamp("Shear",first);
                birth=stamp("Birth",child);
                fleece=stamp("Fleece",first);
                check(stamp("Dye",first)<shear && shear<birth && birth<fleece,"event order");
                check(film.cues.get(shear).stream().anyMatch(r->"minecraft:entity.sheep.shear".equals(r.getString("Sound"))),"missing shears");
                film.commit();
                var resume=new Photo(film.data.copy(),30);
                var shot=resume.takes.get(0);
                check(shot.localActors.contains(child.getUUID()) && !shot.subjects.contains(child.getUUID()),"wrong resume role");
                check(count(resume,birth-1)==0 && count(resume,birth)==1,"wrong birth on resume");
                m.seek(film,birth-1);
                m.enter(p,film,new Vec3(8.5,-60,5.5),false);
            }
            case 6 -> {
                check(m.inside(p)==film,"not in studio");
                m.seek(film,birth);
            }
            case 7 -> m.seek(film,fleece+6);
            case 8 -> m.seek(film,birth-1);
            case 9 -> m.seek(film,birth+12);
            case 10 -> {
                m.leave(p,film);
                var file=m.album.export(film);
                var copy=new Photo(PhotoPort.read(file),31);
                check(count(copy,birth-1)==0 && count(copy,birth)==1 && count(copy,fleece+6)==1,"portable birth");
                check(copy.markers.containsKey(birth) && copy.terrain.size()==film.terrain.size(),"lost timeline or footprint");
                System.out.println("LAMB-EXPORT "+file+" bytes="+java.nio.file.Files.size(file));
            }
        }
    }
}
