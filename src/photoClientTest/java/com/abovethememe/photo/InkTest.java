package com.abovethememe.photo;

import com.abovethememe.core.authorbrush.*;
import com.abovethememe.registry.ModItems;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Actual brush casts in the disposable photo client world. OOB_QA_INK=1. */
final class InkTest {
    private static volatile int phase=-3;
    private static int previous,wait;
    private static Mob pig,sheep,cow;
    private static Photo film;
    private static void check(boolean valid,String why) {
        if (!valid) throw new AssertionError("INK-FAIL "+phase+" "+why);
    }
    static void tick(Minecraft mc,int tick) {
        if (tick>1150 || phase>=22) {
            System.out.println(phase==22?"INK-PASS":"INK-FAIL stopped in "+phase);
            mc.stop();
            return;
        }
        int step=phase;
        if (step!=previous) { previous=step;wait=0; }
        int time=++wait;
        if (time==14) mc.getToasts().clear();
        if (time==22 && step>=13 && step!=19) {
            try {
                inspect(step);
                Screenshot.grab(mc.gameDirectory,"ink-"+step+".png",mc.getMainRenderTarget(),msg->{});
            } catch (Throwable ex) { ex.printStackTrace();phase=99;return; }
        }
        if (time!=36) return;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            if (phase!=step) return;
            try {
                advance(server.getPlayerList().getPlayers().get(0));
                System.out.println("INK-STEP "+phase+(film==null?"":" time="+film.time+" marks="+film.markers.size()));
                phase++;
            } catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }
    private static void inspect(int step) {
        var packet=Viewer.clock();
        int t=packet.getInt("Time");
        var expected=switch(step) {
            case 13 -> "Ripple";
            case 14 -> "Write";
            case 15 -> "Ash";
            case 16,20,21 -> "Rise";
            case 17 -> "Dragon";
            case 18 -> "Ground";
            default -> throw new AssertionError();
        };
        var phases=new HashSet<String>();
        for (var raw:packet.getList("Ink",10)) {
            var row=(CompoundTag)raw;
            var cue=row.getString("Cue");
            int age=t-row.getInt("T")+row.getInt("Age");
            if (age<0 || ("Prison".equals(cue)?t>=row.getInt("Stop"):age>=row.getInt("Span"))) continue;
            phases.add(cue);
            if (cue.equals(expected) && step!=21 && ("Ash".equals(cue) || "Rise".equals(cue))) {
                var actor=Viewer.figure(row.getUUID("Actor"));
                var mesh=actor==null?null:Viewer.dissolve(actor);
                check(mesh!=null && mesh.rising()==cue.equals("Rise") && mesh.progress()>0 && mesh.progress()<1,
                        "body "+actor+" mesh="+mesh+" for "+row);
                System.out.println("INK-MESH "+mesh);
            }
        }
        System.out.println("INK-CLIENT "+step+" t="+t+" "+phases);
        check(phases.contains(expected),"missing "+expected+" "+phases);
        check(phases.contains("Prison")== (step==13 || step==14),"cage outside lifetime");
    }
    private static int event(String phase) {
        for (var e:film.cues.entrySet()) for (var row:e.getValue())
            if (phase.equals(row.getString("Phase"))) return e.getKey();
        throw new AssertionError("INK-FAIL missing "+phase+" "+film.markers);
    }
    private static Mob make(ServerLevel sl,EntityType<? extends Mob> kind,double x) {
        var mob=kind.create(sl);
        mob.setNoAi(true);
        mob.moveTo(x,-60,11.5,170,0);
        mob.yBodyRot=170; mob.setYHeadRot(170);
        sl.addFreshEntity(mob);
        return mob;
    }
    private static void cast(ServerPlayer p,AuthorCalligraphySpell spell,Mob subject) {
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.AUTHOR_BRUSH.get()));
        check(AuthorCalligraphyManager.startCalligraphyCast(p,InteractionHand.MAIN_HAND,spell,subject),"cast "+spell);
    }
    private static void advance(ServerPlayer p) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        var packet=new CompoundTag();
        if (film!=null) packet.putUUID("Id",film.id);
        switch (phase) {
            case -3 -> {
                p.connection.teleport(8.5,-60,2.4,0,4);
                sl.setDayTime(1000);
                for (int x=0;x<16;x++) {
                    for (int z=0;z<16;z++) sl.setBlock(new BlockPos(x,-61,z),Blocks.GRASS_BLOCK.defaultBlockState(),2);
                    sl.setBlock(new BlockPos(x,-60,14),Blocks.OAK_FENCE.defaultBlockState(),3);
                    if (x%4==1) sl.setBlock(new BlockPos(x,-60,13),Blocks.POPPY.defaultBlockState(),2);
                }
                sheep=make(sl,EntityType.SHEEP,5);
                pig=make(sl,EntityType.PIG,8.5);
                pig.setCustomName(net.minecraft.network.chat.Component.literal("团子"));
                cow=make(sl,EntityType.COW,11.8);
                p.getPersistentData().putInt("OobBefore",1);
                p.getPersistentData().putInt("OobAfter",1);
            }
            case -2 -> cast(p,AuthorCalligraphySpell.IMPRISON,sheep);
            case -1 -> {
                check(VoidPrisonManager.isImprisoned(sheep.getUUID()),"cage");
                check(VoidPrisonManager.shouldBlockDirectTeleport(sheep,5,-60,2,sl.dimension()),"escape");
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            }
            case 0 -> PhotoActions.begin(p,p.getMainHandItem(),false,null);
            case 1 -> {
                film=m.album.active.values().stream().filter(f->f.subjects.contains(pig.getUUID())).findFirst().orElseThrow();
                film.data.putString("Title","笔下余生");
                check(film.data.getByteArray("Print").length==PhotoCatalog.BYTES*4,"missing landscape");
                check(film.subjects.containsAll(List.of(sheep.getUUID(),cow.getUUID())),"subjects");
                check(event("Prison")<event("Ripple") && event("Ripple")<0,"pre-roll");
                p.connection.teleport(6.1,-60,5.9,-23,9);
                cast(p,AuthorCalligraphySpell.DEATH,pig);
            }
            case 2 -> VoidPrisonManager.release(m.server,sheep.getUUID());
            case 4 -> {
                check(!pig.isAlive(),"death");
                cast(p,AuthorCalligraphySpell.LIFE,sheep);
            }
            case 7 -> {
                check(event("Rise")>event("Ash") && event("Free")>event("Ash"),"revival");
                p.connection.teleport(6.1,-60,5.9,-45,9);
                cast(p,AuthorCalligraphySpell.LIGHTNING,cow);
            }
            case 12 -> {
                check(event("Ground")>event("Dragon"),"lightning");
                p.getInventory().selected=4;
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(4));
                m.seek(film,event("Ripple")+5);
                m.enter(p,film,new Vec3(8.5,-60,2.4),false);
            }
            case 13 -> {
                check(m.inside(p)==film,"entry");
                p.connection.teleport(8.6+film.dx,-60,2.1+film.dz,9,-5);
                m.seek(film,event("Ash")-4);
            }
            case 14 -> {
                p.connection.teleport(10.2+film.dx,-60,7.4+film.dz,22,2);
                m.seek(film,event("Ash")+27);
            }
            case 15 -> m.seek(film,event("Rise")+27);
            case 16 -> {
                p.connection.teleport(5.5+film.dx,-60,1.8+film.dz,-29,-38);
                m.seek(film,event("Dragon")+29);
            }
            case 17 -> {
                p.connection.teleport(10.2+film.dx,-60,4.2+film.dz,-5,4);
                m.seek(film,event("Ground")+8);
            }
            case 18 -> {
                packet.putInt("Speed",-4);
                PhotoActions.request(p,"speed",packet);
            }
            case 19 -> {
                check(film.time<event("Ground"),"reverse");
                p.connection.teleport(10.2+film.dx,-60,7.4+film.dz,22,2);
                packet.putInt("Time",event("Rise")+27);
                PhotoActions.request(p,"seek",packet);
            }
            case 20 -> {
                check(!VoidPrisonManager.hasActivePrisons() && AuthorElementalSpellManager.getActiveCount()==0,"live spell");
                for (var e:m.studio().getAllEntities()) check(!(e instanceof Mob),"replayed a live mob");
                m.leave(p,film);
                var paper=PhotoCatalog.paper(film.card());
                p.setItemInHand(InteractionHand.MAIN_HAND,paper);
                PhotoActions.open(p,paper);
            }
            case 21 -> {
                m.seek(film,0);
                var file=m.album.export(film);
                var read=new Photo(PhotoPort.read(file),27);
                check(read.data.getByteArray("Cover").length==PhotoCatalog.BYTES,"lost cover");
                read.time=event("Dragon")+29;
                var window=new CompoundTag();
                read.ink.window(read,PhotoLens.from(read).eye(),window);
                var wire=new java.io.ByteArrayOutputStream();
                NbtIo.write(window,new java.io.DataOutputStream(wire));
                check(read.markers.equals(film.markers),"portable markers");
                check(window.getList("Ink",10).stream().anyMatch(r->"Dragon".equals(((CompoundTag)r).getString("Cue"))),"portable dragon");
                System.out.println("INK-FILE "+file+" ink-window-nbt="+wire.size()+" bytes="+java.nio.file.Files.size(file));
            }
        }
    }
}
