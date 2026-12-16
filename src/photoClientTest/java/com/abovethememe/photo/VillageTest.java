package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.npc.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** OOB_QA_VILLAGE=1. Optional OOB_QA_ITEM points to an existing same-version FilmClientTest print. */
final class VillageTest {
    private static volatile int phase=-3;
    private static int previous,wait,draw;
    private static Villager farmer;
    private static Mob archer,guard;
    private static Photo film;
    private static String item;
    private static void check(boolean valid,String why) {
        if (!valid) throw new AssertionError("VILLAGE-FAIL "+phase+" "+why);
    }
    static void tick(Minecraft mc,int tick) {
        if (tick>575 || phase>=9) {
            System.out.println(phase==9?"VILLAGE-PASS":"VILLAGE-FAIL stopped in "+phase);
            mc.stop();return;
        }
        int step=phase;
        if (step!=previous) { previous=step;wait=0; }
        int time=++wait;
        if (mc.screen!=null) mc.setScreen(null);
        if (time==10) mc.getToasts().clear();
        if (time==17 && step>=4 && step!=7) {
            try {
                inspect(step);
                Screenshot.grab(mc.gameDirectory,"village-"+step+".png",mc.getMainRenderTarget(),msg->{});
            } catch (Throwable ex) { ex.printStackTrace();phase=99;return; }
        }
        if (time!=28) return;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            if (phase!=step) return;
            try {
                advance(server.getPlayerList().getPlayers().get(0));
                System.out.println("VILLAGE-STEP "+phase+(film==null?"":" time="+film.time+" end="+film.end));
                phase++;
            } catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }
    private static void inspect(int step) {
        var v=(Villager)Viewer.figure(farmer.getUUID());
        var a=(Mob)Viewer.figure(archer.getUUID());
        var g=(Mob)Viewer.figure(guard.getUUID());
        check(v!=null && a!=null && g!=null,"missing figure "+v+" "+a+" "+g);
        var info=v.getVillagerData();
        boolean ready=step==4 || step==8;
        var held=g.getMainHandItem();
        System.out.println("VILLAGE-VIEW "+step+" t="+Viewer.clock().getInt("Time")+" use="+a.isUsingItem()+
                " remaining="+a.getUseItemRemainingTicks()+" held="+held+" job="+info.getProfession());
        check(info.getType()==VillagerType.TAIGA && info.getLevel()==4 &&
                info.getProfession()==(step==5?VillagerProfession.LIBRARIAN:VillagerProfession.FARMER),"worker");
        check(a.isAggressive()==ready && a.isUsingItem()==ready && g.isAggressive()==ready,"raise");
        check(a.getMainHandItem().is(Items.BOW) && a.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET),"gear");
        if (ready) {
            check(a.getUseItemRemainingTicks()>71970 && a.getUseItemRemainingTicks()<72000,"draw");
            check(g.isLeftHanded() && g.getOffhandItem().is(Items.SHIELD),"handedness");
            if (item==null) check(held.is(Items.CARROT),"vanilla");
            else check(held.is(ModItems.FILM_ITEM.get()) && item.equals(PhotoPort.tag(held).getString("FilmSource")) &&
                    FilmArt.read(PhotoPort.tag(held).getByteArray("FilmMesh"))!=null,"portable item");
        } else check(!g.isLeftHanded() && held.isEmpty() && g.getOffhandItem().isEmpty(),"stale gear");
    }
    private static <T extends Mob> T place(T mob,double x) {
        mob.setNoAi(true);mob.setPersistenceRequired();
        mob.moveTo(x,-60,10.4,180,0);mob.setYHeadRot(180);mob.setYBodyRot(180);
        mob.level().addFreshEntity(mob);
        return mob;
    }
    // Exercise the missing-mod reader with actual art from a separate source instance. No assets in Git.
    private static void insertFixture() throws Exception {
        String donor=System.getenv("OOB_QA_ITEM");
        if (donor==null) return;
        var models=PhotoPort.read(Path.of(donor)).getCompound(FilmArt.KEY);
        var key=models.getAllKeys().stream().filter(k->k.startsWith("i/")).findFirst().orElseThrow();
        item=key.substring(2);
        check(FilmObjects.absent(item,BuiltInRegistries.ITEM),"fixture mod installed");
        film.film.received(key,models.getByteArray(key));
        for (var raw:film.data.getList("AnimalTracks",10)) {
            var track=(CompoundTag)raw;
            if (!track.getUUID("Key").equals(guard.getUUID())) continue;
            for (var value:track.getList(PhotoLook.KEY,10)) {
                var state=((CompoundTag)value).getCompound(PhotoMob.KEY);
                if ("minecraft:carrot".equals(state.getString("Hand"))) state.putString("Hand",item);
            }
        }
        check(new PhotoContents(film.data).models.containsKey(key),"fixture not in manifest");
        System.out.println("VILLAGE-FIXTURE "+item);
    }
    private static void advance(ServerPlayer p) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        switch (phase) {
            case -3 -> {
                sl.setDayTime(10500);
                for (int x=0;x<16;x++) {
                    sl.setBlock(new BlockPos(x,-60,14),Blocks.OAK_FENCE.defaultBlockState(),3);
                    if (x%3==0) sl.setBlock(new BlockPos(x,-60,13),Blocks.POPPY.defaultBlockState(),2);
                }
                sl.setBlock(new BlockPos(5,-60,11),Blocks.COMPOSTER.defaultBlockState(),2);
                p.connection.teleport(8.5,-60,4,0,6);
                farmer=place(EntityType.VILLAGER.create(sl),6.6);
                farmer.setVillagerData(new VillagerData(VillagerType.TAIGA,VillagerProfession.FARMER,4));
                archer=place(EntityType.SKELETON.create(sl),8.5);
                archer.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.IRON_HELMET));
                archer.setItemInHand(MAIN_HAND,new ItemStack(Items.BOW));
                guard=place(EntityType.ZOMBIE.create(sl),10.4);
                guard.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.GOLDEN_HELMET));
                p.getPersistentData().putInt("OobBefore",1);
                p.getPersistentData().putInt("OobAfter",1);
                p.setItemInHand(MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            }
            case -2 -> farmer.playWorkSound();
            case -1 -> PhotoActions.begin(p,p.getMainHandItem(),false,null);
            case 0 -> {
                film=m.album.active.values().stream().filter(f->f.subjects.contains(farmer.getUUID())).findFirst().orElseThrow();
                film.data.putString("Title","村口值夜");
                p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                archer.setAggressive(true);archer.startUsingItem(MAIN_HAND);
                guard.setAggressive(true);guard.setLeftHanded(true);
                guard.setItemInHand(MAIN_HAND,new ItemStack(Items.CARROT));
                guard.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.SHIELD));
            }
            case 1 -> guard.swing(MAIN_HAND);
            case 2 -> {
                archer.stopUsingItem();archer.setAggressive(false);
                guard.setAggressive(false);guard.setLeftHanded(false);
                guard.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                guard.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
                farmer.setVillagerData(new VillagerData(VillagerType.TAIGA,VillagerProfession.LIBRARIAN,4));
            }
            case 3 -> {
                check(film.markers.containsValue("村民工作"),"missing work "+film.markers);
                draw=film.markers.entrySet().stream().filter(e->e.getValue().equals("开始蓄力")).findFirst().orElseThrow().getKey();
                insertFixture();
                m.seek(film,draw+14);
                m.enter(p,film,new Vec3(8.5,-60,6.1),false);
                p.connection.teleport(film.dx+8.5,-60,film.dz+6.1,0,8);
                m.seek(film,draw+14);
            }
            case 4 -> m.seek(film,film.end-8);
            case 5 -> m.seek(film,-12);
            case 6 -> {
                m.seek(film,draw+30);
                var msg=new CompoundTag();msg.putUUID("Id",film.id);msg.putInt("Speed",-4);
                PhotoActions.request(p,"speed",msg);
            }
            case 7 -> {
                check(film.time<draw+25,"reverse");
                var msg=new CompoundTag();msg.putUUID("Id",film.id);msg.putInt("Time",draw+14);
                PhotoActions.request(p,"seek",msg);
                m.seek(film,draw+14);
            }
            case 8 -> {
                check(!guard.isAggressive() && guard.getMainHandItem().isEmpty(),"live mob mutated");
                m.leave(p,film);m.seek(film,0);
                var file=m.album.export(film);
                var data=PhotoPort.read(file);
                if (item!=null) check(new PhotoContents(data).missing.contains(item) &&
                        FilmArt.read(data.getCompound(FilmArt.KEY).getByteArray("i/"+item))!=null,"export");
                System.out.println("VILLAGE-FILE "+file+" bytes="+Files.size(file));
            }
        }
    }
}
