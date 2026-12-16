package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A real recording, projected twice at one timestamp. Only run in the isolated photo client. */
final class PhotoCueTest {
    private static volatile int phase=-1;
    private static int previous,wait,stamp;
    private static Sheep subject;
    private static Photo film;
    private static void check(boolean valid,String msg) {
        if (!valid) throw new AssertionError("CUE-FAIL "+phase+" "+msg);
    }
    static void tick(Minecraft mc,int tick) {
        if (tick>480 || phase>=8) {
            System.out.println(phase==8?"CUE-PASS":"CUE-FAIL stopped in "+phase);
            mc.stop();
            return;
        }
        int step=phase;
        if (step!=previous) { previous=step;wait=0; }
        int time=++wait;
        if (time==19 && (step==3 || step==4 || step==6 || step==7)) {
            try {
                if (step==3 || step==6) {
                    var field=Viewer.class.getDeclaredField("animals");
                    field.setAccessible(true);
                    var ghost=(Sheep)((Map<?,?>)field.get(null)).get(subject.getUUID());
                    check(ghost!=null && ghost.getHeadEatPositionScale(0)>.9f,"head not lowered");
                    check(mc.level.getEntity(ghost.getId())==null,"real sheep generated");
                }
                Screenshot.grab(mc.gameDirectory,"cues-"+step+".png",mc.getMainRenderTarget(),msg->{});
            } catch (Throwable ex) { ex.printStackTrace(); phase=99;return; }
        }
        if (time<32) return;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            if (phase!=step) return;
            try {
                advance(server.getPlayerList().getPlayers().get(0));
                System.out.println("CUE-STEP "+phase+(film==null?"":" time="+film.time+" markers="+film.markers));
                phase++;
            } catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }
    private static void advance(ServerPlayer p) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        var packet=new CompoundTag();
        if (film!=null) packet.putUUID("Id",film.id);
        switch (phase) {
            case -1 -> {
                sl.setDayTime(1000);
                for (int x=0;x<16;x++) for (int z=0;z<16;z++)
                    sl.setBlock(new BlockPos(x,-61,z),Blocks.GRASS_BLOCK.defaultBlockState(),2);
                p.connection.teleport(8.5,-60,5.5,0,13);
                subject=EntityType.SHEEP.create(sl);
                subject.moveTo(8.5,-60,9.5,110,0);
                subject.yBodyRot=110;
                subject.setYHeadRot(110);
                subject.setNoAi(true);
                sl.addFreshEntity(subject);
                p.getPersistentData().putInt("OobBefore",1);
                p.getPersistentData().putInt("OobAfter",1);
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            }
            case 0 -> {
                PhotoActions.begin(p,p.getMainHandItem(),false,null);
            }
            case 1 -> {
                film=m.album.active.values().stream().filter(f->f.subjects.contains(subject.getUUID())).findFirst().orElseThrow();
                check(film.data.getByteArray("Print").length==4*PhotoCatalog.BYTES,"missing lens exposure");
                film.data.putString("Title","低头的一刻");
                sl.broadcastEntityEvent(subject,(byte)10);
                sl.broadcastEntityEvent(subject,(byte)18);
                sl.playSound(null,subject.blockPosition(),net.minecraft.sounds.SoundEvents.SHEEP_AMBIENT,
                        net.minecraft.sounds.SoundSource.NEUTRAL,1,1);
                sl.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME,7.25,-59,9,12,.3,.3,.3,.02);
            }
            case 2 -> {
                check(sl.getEntity(subject.getUUID())==subject,"record mode removed subject");
                stamp=film.cues.entrySet().stream().filter(e->e.getValue().stream().anyMatch(
                        r->r.getString("Cue").equals("Graze"))).findFirst().orElseThrow().getKey();
                m.seek(film,stamp+9);
                m.enter(p,film,new Vec3(8.5,-60,5.5),false);
            }
            case 3 -> {
                check(m.inside(p)==film,"no studio");
                PhotoActions.request(p,"prevCue",packet);
                check(film.time==stamp,"previous event");
                PhotoActions.request(p,"nextTick",packet);
                check(film.time==stamp+1,"single step");
                m.seek(film,stamp-5);
                packet.putInt("Speed",2);
                PhotoActions.request(p,"speed",packet);
            }
            case 4 -> {
                check(film.playing && film.speed==2 && film.time>stamp,"slow forward");
                packet.putInt("Speed",-4);
                PhotoActions.request(p,"speed",packet);
            }
            case 5 -> {
                check(film.time<stamp,"reverse");
                packet.putInt("Time",stamp+9);
                PhotoActions.request(p,"seek",packet);
                check(!film.playing && film.time==stamp+9,"seek");
            }
            case 6 -> {
                m.leave(p,film);
                var paper=PhotoCatalog.paper(film.card());
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,paper);
                PhotoActions.open(p,paper);
            }
            case 7 -> {
                check(p.level()==sl && sl.getEntity(subject.getUUID())==subject,"lost original");
                var file=m.album.export(film);
                var read=new Photo(PhotoPort.read(file),90);
                check(read.cues.size()==film.cues.size() && read.markers.equals(film.markers),"incomplete event package");
                System.out.println("CUE-FILE "+file.toAbsolutePath()+" stamp="+stamp);
                subject.discard();
            }
        }
    }
}
