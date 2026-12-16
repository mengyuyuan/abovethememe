package com.abovethememe.photo;

import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.registry.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Two independent actors borrow the player's appearance in an isolated test save. */
final class PhotoFaceTest {
    private static volatile int phase;
    private static int prev,age,first,second,reveal;
    private static ImpostorEntity left,right;
    private static UUID borrowed,other;
    private static Photo film;

    private static void check(boolean ok,String why) {
        if (!ok) throw new AssertionError("Face "+phase+" "+why);
    }
    private static void next(String name) {
        System.out.println("FACE-STEP "+phase+" "+name);
        phase++;
    }
    @SuppressWarnings("unchecked")
    private static Map<UUID,LivingEntity> actors(String field) throws ReflectiveOperationException {
        var f=Viewer.class.getDeclaredField(field);
        f.setAccessible(true);
        return (Map<UUID,LivingEntity>)f.get(null);
    }
    static void tick(Minecraft mc,int ticks) {
        if (ticks>540 || phase>=9) {
            if (phase!=9) System.out.println("FACE-FAIL "+phase);
            mc.stop();
            return;
        }
        if (prev!=phase) { prev=phase;age=0; }
        int t=++age,step=phase;
        var server=mc.getSingleplayerServer();
        if (t==22 && step>=4) {
            try {
                var players=actors("ghosts");
                var mobs=actors("animals");
                UUID a=left.getUUID(),b=right.getUUID();
                if (step==4 || step==5 || step==6) {
                    check(players.get(a) instanceof RemotePlayer l &&
                            l.getGameProfile().getId().equals(step==5?other:borrowed),"wrong skin");
                    check(players.get(b) instanceof RemotePlayer r &&
                            r.getGameProfile().getId().equals(borrowed) && r.getMainHandItem().is(Items.CARROT),"lost twin");
                    if (step==4) check(players.get(a).getMainHandItem().is(Items.APPLE),"hand");
                } else {
                    check(mobs.get(a) instanceof ImpostorEntity imp && imp.isExposed() && imp.isPlayerDisguise(),"exposure");
                    check(mobs.get(b)!=null && mobs.get(b).getType()==EntityType.COW,"animal");
                    check(!players.containsKey(a) && !players.containsKey(b),"duplicate ghosts");
                    if (step==8) check(mc.level.dimension()==Photos.STUDIO && mc.screen==null,"enter");
                }
                Screenshot.grab(mc.gameDirectory,"faces-"+step+".png",mc.getMainRenderTarget(),s->{});
                System.out.println("FACE-CLIENT "+step+" players="+players.size()+" creatures="+mobs.size());
            } catch (Throwable ex) { ex.printStackTrace();phase=99;return; }
        }
        if (t<31) return;
        if (step==7 && mc.screen!=null) mc.setScreen(null);
        server.execute(()->{
            if (step!=phase) return;
            try { run(server.getPlayerList().getPlayers().get(0),t); }
            catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }

    private static ImpostorEntity pose(ServerPlayer p,double x,Item hand) {
        var imp=ModEntities.IMPOSTOR.get().create(p.level());
        imp.moveTo(x,-60,11.5,180,0);
        imp.setYHeadRot(180);
        imp.setNoAi(true);
        imp.setPersistenceRequired();
        check(p.level().addFreshEntity(imp),"spawn");
        // Natural spawns intentionally avoid duplicate faces. Set both test costumes after registration.
        imp.setMimicIdentity(borrowed,p.getGameProfile().getName(),new ItemStack(hand));
        return imp;
    }
    private static int frame(UUID skin,boolean exposed) {
        for (var entry:film.frames.entrySet()) {
            if (entry.getKey()>=-2) continue;
            for (var row:entry.getValue()) if (row.getUUID("Key").equals(left.getUUID()) &&
                    row.hasUUID("Skin") && row.getUUID("Skin").equals(skin) && row.getBoolean("Revealed")==exposed)
                return entry.getKey();
        }
        throw new AssertionError("Missing frame "+skin+" "+exposed+" frames="+film.frames.size());
    }

    private static void run(ServerPlayer p,int t) {
        var m=Photos.current;
        var sl=m.server.overworld();
        switch (phase) {
            case 0 -> {
                p.getInventory().clearContent();
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
                p.getPersistentData().putInt("OobBefore",1);
                p.getPersistentData().putInt("OobAfter",0);
                sl.setDayTime(1000);
                for (int x=0;x<16;x++) for (int z=0;z<16;z++)
                    sl.setBlock(new BlockPos(x,-61,z),Blocks.BIRCH_PLANKS.defaultBlockState(),2);
                p.connection.teleport(8.5,-60,7.5,0,9);
                borrowed=p.getGameProfile().getId();
                other=UUID.nameUUIDFromBytes("FaceTester".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                left=pose(p,9.55,Items.APPLE);
                right=pose(p,7.45,Items.CARROT);
                next("twins");
            }
            case 1 -> {
                left.setMimicIdentity(other,"Guest",new ItemStack(Items.BREAD));
                next("different face");
            }
            case 2 -> {
                left.setMimicIdentity(borrowed,p.getGameProfile().getName(),new ItemStack(Items.APPLE));
                left.getPersistentData().putLong("Nietzsche5",sl.getGameTime()+80);
                right.setMobDisguise("minecraft:cow","Cow");
                next("suppression and cow");
            }
            case 3 -> {
                if (t==31) {
                    left.getPersistentData().remove("Nietzsche5");
                    right.setMimicIdentity(borrowed,p.getGameProfile().getName(),new ItemStack(Items.CARROT));
                    PhotoActions.begin(p,p.getMainHandItem(),false,null);
                    return;
                }
                var paper=p.getInventory().getItem(1);
                if (PhotoCatalog.id(paper)==null && t<100) return;
                film=m.album.get(PhotoCatalog.id(paper));
                check(film!=null && film.subjects.contains(left.getUUID()) && film.subjects.contains(right.getUUID()),"shutter");
                check(film.loaded.isEmpty() && PhotoPortrait.display(film,m.studio()).size()==2,"dormant");
                first=frame(borrowed,false);
                second=frame(other,false);
                reveal=frame(borrowed,true);
                check(first<second && second<reveal,"order");
                p.setItemInHand(InteractionHand.MAIN_HAND,paper.copy());
                p.getInventory().setItem(1,ItemStack.EMPTY);
                PhotoActions.open(p,p.getMainHandItem());
                next("open "+first+" "+second+" "+reveal);
            }
            case 4,5,6 -> {
                check(film.loaded.isEmpty(),"preview woke the room");
                m.watch(p,film);
                m.seek(film,phase==4?second:phase==5?first:reveal);
                m.sync(p,film);
                next("seek "+film.time);
            }
            case 7 -> {
                m.enter(p,film,new Vec3(8.5,-60,7.5),false);
                // Move the living cast out of the shot. Their earlier selves must stay put.
                for (var actor:new ImpostorEntity[]{left,right}) {
                    check(!actor.isRemoved() && actor.level()==m.server.overworld(),"impostor taken by shutter");
                    actor.moveTo(2,-60,4,0,0);
                }
                p.connection.teleport(film.dx+8.5,-60,film.dz+7.5,0,9);
                m.sync(p,film);
                next("inside");
            }
            case 8 -> {
                check(m.inside(p)==film && film.time==reveal,"history changed");
                PhotoActions.command(p,"exit");
                check(m.inside(p)==null,"exit");
                next("FACE-PASS two tracks, changed skin, revealed and cow, exit");
            }
        }
    }
}
