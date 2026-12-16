package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Record an encounter that ended before the shutter and one that begins after it. */
final class EncounterTest {
    private static volatile int phase=-1;
    private static int previous,wait,early,late,hit,playerHit;
    private static Sheep before,after;
    private static Wolf first,second;
    private static Cow witness;
    private static Photo film;
    private static void check(boolean ok,String what) {
        if (!ok) throw new AssertionError("ENCOUNTER-FAIL step="+phase+" "+what);
    }
    static void tick(Minecraft mc,int tick) {
        int step=phase;
        if (tick>700 || step>=14) {
            System.out.println(step==14?"ENCOUNTER-PASS":"ENCOUNTER-FAIL stopped at "+step);
            mc.stop();
            return;
        }
        if (step!=previous) { previous=step;wait=0; }
        if (++wait==18 && step>=7) {
            try {
                view(mc,step);
                Screenshot.grab(mc.gameDirectory,"encounter-"+step+".png",mc.getMainRenderTarget(),msg->{});
            } catch (Throwable ex) { ex.printStackTrace();phase=99;return; }
        }
        if (wait<28) return;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            if (phase!=step) return;
            try {
                advance(server.getPlayerList().getPlayers().get(0));
                System.out.println("ENCOUNTER-STEP "+step+(film==null?"":" time="+film.time+" end="+film.end));
                phase++;
            } catch (Throwable ex) { ex.printStackTrace(); phase=99; }
        });
    }
    private static void view(Minecraft mc,int step) {
        int time=Viewer.clock().getInt("Time");
        boolean past=step==7 || step==8 || step==12;
        var target=Viewer.figure((past?before:after).getUUID());
        check(Viewer.figure(witness.getUUID())!=null,"no witness");
        if (step==11) {
            check(target==null && Viewer.figure(before.getUUID())==null,"stale corpse");
            return;
        }
        if (step==13) {
            var self=Viewer.figure(mc.player.getUUID());
            check(self!=null,"missing player");
            AvatarPlayer.position(self,time,false);
            check(self.hurtTime==8,"player hurt phase "+self.hurtTime);
            return;
        }
        check(target instanceof Sheep && mc.level.getEntity(target.getId())==null,"target missing or alive");
        var source=Viewer.figure((past?first:second).getUUID());
        check(source instanceof Wolf,"missing source");
        AvatarPlayer.position(target,time,false);
        AvatarPlayer.position(source,time,false);
        if (step==8) {
            check(target.deathTime==0 && target.hurtTime==0 && source.attackAnim==0,"future reaction");
        } else if (step==9) {
            check(target.deathTime==0 && target.hurtTime==8 && source.attackAnim>.3f,"hit reaction");
        } else {
            check(target.deathTime==8 && target.hurtTime==3,"fall phase "+target.deathTime+" / "+target.hurtTime);
        }
    }
    private static <T extends Mob> T spawn(ServerLevel sl,T actor,double x,double z,float yaw) {
        actor.moveTo(x,-60,z,yaw,0);
        actor.yBodyRot=yaw;
        actor.setYHeadRot(yaw);
        actor.setNoAi(true);
        sl.addFreshEntity(actor);
        return actor;
    }
    private static void strike(Wolf source,Sheep target,float amount) {
        source.swing(InteractionHand.MAIN_HAND);
        check(target.hurt(source.damageSources().mobAttack(source),amount),"damage not accepted");
        target.setDeltaMovement(Vec3.ZERO);
    }
    private static int at(String kind,LivingEntity actor) {
        return film.cues.entrySet().stream().filter(e->e.getValue().stream().anyMatch(r->
                kind.equals(r.getString("Cue")) && r.hasUUID("Actor") && actor.getUUID().equals(r.getUUID("Actor"))))
                .findFirst().orElseThrow(()->new AssertionError("Missing "+kind+" "+actor.getType())).getKey();
    }
    private static void verify(Photo f) {
        for (int t:new int[]{early+7,late+7,early-1,hit+2,late+24,early+7}) {
            f.time=t;
            var list=FrameHistory.poses(f);
            var keys=new HashSet<UUID>();
            for (var raw:list) check(keys.add(((CompoundTag)raw).getUUID("Key")),"duplicate");
            check(keys.contains(before.getUUID())==(t<0) && keys.contains(after.getUUID())==(t>0 && t<=late+7),
                    "wrong actors at "+t);
        }
        check(!f.subjects.contains(first.getUUID()) && !f.subjects.contains(after.getUUID()),"expanded cast footprint");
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
                witness=spawn(sl,EntityType.COW.create(sl),7.0,10.5,160);
                first=spawn(sl,EntityType.WOLF.create(sl),10,9.5,90);
                before=spawn(sl,EntityType.SHEEP.create(sl),8.5,9.5,160);
                p.getPersistentData().putInt("OobBefore",1);
                p.getPersistentData().putInt("OobAfter",1);
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            }
            case 0 -> strike(first,before,30);
            case 1 -> {
                check(sl.getEntity(before.getUUID())==null,"first death unfinished");
                first.discard();
            }
            case 2 -> PhotoActions.begin(p,p.getMainHandItem(),false,null);
            case 3 -> {
                film=m.album.active.values().stream().filter(f->f.subjects.contains(witness.getUUID())).findFirst().orElseThrow();
                film.data.putString("Title","谁动了牧场");
                second=spawn(sl,EntityType.WOLF.create(sl),10,9.5,90);
                after=spawn(sl,EntityType.SHEEP.create(sl),8.5,9.5,160);
                after.setColor(DyeColor.YELLOW);
                p.setGameMode(GameType.SURVIVAL);
            }
            case 4 -> {
                strike(second,after,1);
                check(p.hurt(sl.damageSources().generic(),1),"player damage");
                p.setGameMode(GameType.CREATIVE);
            }
            case 5 -> strike(second,after,30);
            case 6 -> {
                early=at("Death",before);
                late=at("Death",after);
                hit=at("Hurt",after);
                playerHit=at("Hurt",p);
                check(early<0 && hit>0 && hit<late && at("Strike",second)==hit,"timeline");
                check(sl.getEntity(after.getUUID())==null,"second death unfinished");
                film.commit();
                verify(new Photo(film.data.copy(),43));
                System.out.println("ENCOUNTER-STAMPS early="+early+" hit="+hit+" late="+late+" player="+playerHit);
                m.seek(film,early+7);
                m.enter(p,film,new Vec3(8.5,-60,5.5),false);
            }
            case 7 -> m.seek(film,early-1);
            case 8 -> m.seek(film,hit+2);
            case 9 -> m.seek(film,late+7);
            case 10 -> m.seek(film,late+24);
            case 11 -> m.seek(film,early+7);
            case 12 -> m.seek(film,playerHit+2);
            case 13 -> {
                check(m.inside(p)==film,"outside studio");
                check(p.serverLevel().getEntitiesOfClass(Mob.class,p.getBoundingBox().inflate(12)).isEmpty(),"live re-enactment");
                m.leave(p,film);
                var path=m.album.export(film);
                verify(new Photo(PhotoPort.read(path),55));
                System.out.println("ENCOUNTER-EXPORT bytes="+java.nio.file.Files.size(path));
            }
        }
    }
}
