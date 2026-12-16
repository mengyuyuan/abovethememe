package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Real arrow, drops, pickup and XP in a throwaway client world. Run only with OOB_QA_PROPS=1. */
final class PropTest {
    private static volatile int phase=-2;
    private static int previous,wait,stamp,impact,pickup;
    private static Sheep subject;
    private static Arrow arrow;
    private static ItemEntity diamond;
    private static ExperienceOrb orb;
    private static Photo film;
    private static void check(boolean valid,String msg) {
        if (!valid) throw new AssertionError("PROPS-FAIL "+phase+" "+msg);
    }
    static void tick(Minecraft mc,int tick) {
        if (tick>570 || phase>=9) {
            System.out.println(phase==9?"PROPS-PASS":"PROPS-FAIL stopped in "+phase);
            mc.stop();
            return;
        }
        int step=phase;
        if (step!=previous) { previous=step;wait=0; }
        int time=++wait;
        if (time==18) mc.getToasts().clear();
        if (time==21 && (step==3 || step==4 || step==7 || step==8)) {
            try {
                var field=Viewer.class.getDeclaredField("clock");
                field.setAccessible(true);
                var packet=(CompoundTag)field.get(null);
                var rows=packet.getList("Props",10);
                var visible=new HashSet<Integer>();
                for (var raw:rows) {
                    var row=(CompoundTag)raw;
                    if (PhotoProps.pose(rows,row,packet.getInt("Time"))!=null) visible.add(row.getInt("Kind"));
                }
                System.out.println("PROPS-CLIENT step="+step+" at="+packet.getInt("Time")+" kinds="+visible);
                if (step!=4) check(visible.containsAll(List.of(PhotoProps.ARROW,PhotoProps.DROP,PhotoProps.XP)),"missing object");
                else check(visible.contains(PhotoProps.ARROW) && !visible.contains(PhotoProps.DROP),"pickup or stuck arrow");
                Screenshot.grab(mc.gameDirectory,"props-"+step+".png",mc.getMainRenderTarget(),msg->{});
            } catch (Throwable ex) { ex.printStackTrace();phase=99;return; }
        }
        if (time<34) return;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            if (phase!=step) return;
            try {
                advance(server.getPlayerList().getPlayers().get(0));
                System.out.println("PROPS-STEP "+phase+(film==null?"":" time="+film.time+" markers="+film.markers));
                phase++;
            } catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }
    private static int cue(String kind,Entity target) {
        for (var e:film.cues.entrySet()) for (var row:e.getValue())
            if (kind.equals(row.getString("Cue")) && (target==null || row.hasUUID("Object") &&
                    target.getUUID().equals(row.getUUID("Object")))) return e.getKey();
        throw new AssertionError("Missing "+kind+" "+film.markers);
    }
    private static void advance(ServerPlayer p) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        var packet=new CompoundTag();
        if (film!=null) packet.putUUID("Id",film.id);
        switch (phase) {
            case -2 -> {
                sl.setDayTime(1000);
                for (int x=0;x<16;x++) for (int z=0;z<16;z++)
                    sl.setBlock(new BlockPos(x,-61,z),Blocks.GRASS_BLOCK.defaultBlockState(),2);
                for (int y=-60;y<=-57;y++) sl.setBlock(new BlockPos(11,y,9),Blocks.TARGET.defaultBlockState(),2);
                p.connection.teleport(8.5,-60,5.5,0,13);
                subject=EntityType.SHEEP.create(sl);
                subject.moveTo(8.5,-60,10.6,110,0);
                subject.yBodyRot=110; subject.setYHeadRot(110); subject.setNoAi(true);
                sl.addFreshEntity(subject);
                p.getPersistentData().putInt("OobBefore",1);
                p.getPersistentData().putInt("OobAfter",1);
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
                for (int i=0;i<2;i++) {
                    var item=new ItemEntity(sl,6.5,-59,10.5,new ItemStack(Items.EMERALD));
                    item.setDeltaMovement(Vec3.ZERO);
                    sl.addFreshEntity(item);
                }
            }
            case -1 -> { }
            case 0 -> {
                for (var item:sl.getEntitiesOfClass(ItemEntity.class,subject.getBoundingBox().inflate(4))) item.discard();
                PhotoActions.begin(p,p.getMainHandItem(),false,null);
            }
            case 1 -> {
                film=m.album.active.values().stream().filter(f->f.subjects.contains(subject.getUUID())).findFirst().orElseThrow();
                check(film.data.getByteArray("Print").length==4*PhotoCatalog.BYTES,"missing exposure");
                check(cue("Merge",null)<0,"pre-roll");
                film.data.putString("Title","离弦之后");
                p.getInventory().selected=4;
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(4));
                arrow=EntityType.ARROW.create(sl);
                arrow.setPos(5,-58.95,9.5);
                arrow.setOwner(p);
                arrow.shoot(1,.29,0,.68f,0);
                sl.addFreshEntity(arrow);
                sl.playSound(null,arrow.blockPosition(),net.minecraft.sounds.SoundEvents.ARROW_SHOOT,
                        net.minecraft.sounds.SoundSource.PLAYERS,1,1);
                diamond=new ItemEntity(sl,10,-59,8.6,new ItemStack(Items.DIAMOND,3));
                diamond.setDeltaMovement(-.06,.16,0);
                sl.addFreshEntity(diamond);
                orb=new ExperienceOrb(sl,7,-59,8.5,17);
                orb.setDeltaMovement(.01,.17,0);
                sl.addFreshEntity(orb);
                sl.broadcastEntityEvent(subject,(byte)10);
            }
            case 2 -> {
                stamp=cue("Launch",arrow);
                impact=cue("Impact",arrow);
                check(impact>stamp+4 && !arrow.isRemoved() && arrow.getX()>10.7,"no target impact");
                check(cue("Land",diamond)>stamp,"drop never landed");
                diamond.playerTouch(p);
                if (!orb.isRemoved()) orb.playerTouch(p);
                check(diamond.isRemoved() && p.getInventory().countItem(Items.DIAMOND)==3,"pickup");
                m.seek(film,stamp+4);
                m.enter(p,film,new Vec3(8.5,-60,5.5),false);
            }
            case 3 -> {
                check(m.inside(p)==film,"not in studio");
                pickup=cue("Pickup",diamond);
                check(cue("Pickup",orb)>stamp,"XP pickup");
                m.seek(film,pickup+1);
            }
            case 4 -> {
                m.seek(film,impact+5);
                packet.putInt("Speed",-2);
                PhotoActions.request(p,"speed",packet);
            }
            case 5 -> {
                check(film.playing && film.time<impact,"reverse");
                packet.putInt("Speed",2);
                PhotoActions.request(p,"speed",packet);
            }
            case 6 -> {
                check(film.playing && film.time>stamp,"forward");
                packet.putInt("Time",stamp+4);
                PhotoActions.request(p,"seek",packet);
            }
            case 7 -> {
                for (Entity e:m.studio().getAllEntities()) check(!PropHistory.eligible(e),"spawned a real prop");
                check(p.getInventory().countItem(Items.DIAMOND)==3,"duplicated pickup");
                m.leave(p,film);
                var paper=PhotoCatalog.paper(film.card());
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,paper);
                PhotoActions.open(p,paper);
            }
            case 8 -> {
                var file=m.album.export(film);
                var read=new Photo(PhotoPort.read(file),90);
                check(read.markers.equals(film.markers),"portable markers");
                read.time=stamp+4;
                var window=new CompoundTag();
                read.props.window(read,PhotoLens.from(read).eye(),window);
                check(window.getList("Props",10).size()>=3,"missing exported props");
                var wire=new java.io.ByteArrayOutputStream();
                NbtIo.write(window,new java.io.DataOutputStream(wire));
                System.out.println("PROPS-FILE "+file.toAbsolutePath()+" launch="+stamp+" impact="+impact+
                        " pickup="+pickup+" prop-window-nbt="+wire.size()+" pages="+read.list("Props").size());
                subject.discard(); arrow.discard();
            }
        }
    }
}
