package com.abovethememe.photo;

import net.minecraft.core.BlockPos;
import com.abovethememe.registry.ModItems;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.api.distmarker.Dist;
import java.util.*;

@Mod.EventBusSubscriber(modid="abovethememe",value=Dist.DEDICATED_SERVER)
public final class PhotoServerGameTest {
    private static int age,phase,due;
    private static Photo film,group;
    private static boolean has(Photo f,ServerPlayer p) {
        return f.list("Portrait").stream().anyMatch(n->p.getUUID().equals(((net.minecraft.nbt.CompoundTag)n).getUUID("Key")));
    }
    private static boolean reset;
    private static void check(boolean ok,String problem) {
        if (!ok) throw new IllegalStateException(problem);
    }
    @SubscribeEvent public static void run(TickEvent.ServerTickEvent e) {
        if (e.phase!=TickEvent.Phase.END || phase<0) return;
        var m=Photos.current;
        if (m==null || !m.server.isDedicatedServer() || !m.server.getWorldData().getLevelName().startsWith("PhotoServerQA")) return;
        try {
            if (++age==1) {
                if (m.album.active.isEmpty()) try (var dir=java.nio.file.Files.newDirectoryStream(PhotoPort.folder(),"*.oobphoto")) {
                    for (var file:dir) m.album.get(PhotoPort.read(file).getUUID("Id"));
                }
                check(m.album.active.size()==1,"Seed exactly one new photo package in the isolated server");
                film=m.album.active.values().iterator().next();
                film.lastUse=m.now();
                check(film.loaded.isEmpty(),"Album woke up a room with no visitors");
                System.out.println("SERVER-READY id="+film.id);
            }
            if (age>2600) throw new IllegalStateException("Timed out at "+phase);
            if (age<due) return;
            ServerPlayer a=m.server.getPlayerList().getPlayerByName("ReaderA");
            ServerPlayer b=m.server.getPlayerList().getPlayerByName("ReaderB");
            if (a==null || b==null) return;
            if (phase==0) {
                var visiting=m.inside(a);
                if (visiting==null || !visiting.id.equals(film.id) || m.inside(b)!=visiting) return;
                film=visiting; // the idle in-memory entry may have been evicted before the readers joined
                check(film.id.equals(PhotoCatalog.id(a.getMainHandItem())) &&
                        film.id.equals(PhotoCatalog.id(b.getMainHandItem())),"Readers did not use the shared album item");
                check(film.residents.values().stream().anyMatch(r -> r instanceof MinecartChest cart && cart.getItem(0).is(Items.DIAMOND)),
                        "The server did not receive a playable cart");
                System.out.println("SERVER-SHARED two=true cart=true chunks="+film.terrain.size());
                phase=1;
                due=age+40;
            } else if (phase==1) {
                m.studio().setBlockAndUpdate(film.toWorld(new BlockPos(11,-61,9)),Blocks.DIRT.defaultBlockState());
                var pos=film.toWorld(film.center.east(16));
                while (film.contains(pos)) pos=pos.east(16);
                b.connection.teleport(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
                phase=2;
                due=age+35;
            } else if (phase==2) {
                check(b.getPersistentData().getBoolean(Photos.LOST) && !a.getPersistentData().getBoolean(Photos.LOST),"Individual lost state was mixed up");
                reset=PhotoActions.command(a,"reset")==1;
                check(reset && !b.getPersistentData().getBoolean(Photos.LOST) && m.inside(a)==film && m.inside(b)==film &&
                        m.studio().getBlockState(film.toWorld(new BlockPos(11,-61,9))).is(Blocks.COPPER_BLOCK),"Shared reset did not restore the ground and both players");
                System.out.println("SERVER-RESET lost=true found=true restored=true");
                phase=3;
                due=age+25;
            } else if (phase==3) {
                PhotoActions.command(a,"exit");
                PhotoActions.command(b,"exit");
                phase=4;
                due=age+18;
            } else if (phase==4) {
                check(a.level()==m.server.overworld() && b.level()==m.server.overworld(),"Visitors failed to return");
                check(PhotoActions.command(a,"reset")==0,"Reset was accepted outside the print");
                check(film.loaded.isEmpty() && m.album.active.size()==1,"Private print uploaded or studio still awake");
                System.out.println("SERVER-PASS outside=true outsideReset=false dormant=true albumSize=1");
                phase=5;
                due=age+12;
            } else if (phase==5) {
                var sl=m.server.overworld();
                for (int x=32;x<48;x++) for (int z=32;z<48;z++)
                    sl.setBlock(new BlockPos(x,99,z),Blocks.GRASS_BLOCK.defaultBlockState(),2);
                a.connection.teleport(40.5,100,35.5,0,0);
                b.connection.teleport(42.5,100,42.5,180,0);
                var pig=EntityType.PIG.create(sl);
                var villager=EntityType.VILLAGER.create(sl);
                pig.moveTo(37.5,100,42.5,180,0);
                villager.moveTo(44.5,100,42.5,180,0);
                pig.setNoAi(true);
                villager.setNoAi(true);
                sl.addFreshEntity(pig);
                sl.addFreshEntity(villager);
                a.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                a.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
                phase=6;
                due=age+24;
            } else if (phase==6) {
                Finger.attach(a,true);
                Finger.touch(a,-1);
                var camera=a.getOffhandItem();
                check(PhotoPort.tag(camera).getLong("QuietUntil")>m.now(),"Camera did not go quiet");
                m.shoot(a,camera,false,null);
                check(m.album.active.values().stream().anyMatch(Photo::flat) && m.inside(b)==null,"Quiet camera took a person");
                a.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
                a.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
                phase=7;
                due=age+20;
            } else if (phase==7) {
                PhotoActions.begin(a,a.getMainHandItem(),true,null);
                phase=8;
                due=age+37;
            } else if (phase==8) {
                a.connection.teleport(39.5,100,42.5,180,0);
                phase=9;
                due=age+78;
            } else if (phase==9) {
                group=m.inside(a);
                check(group!=null && group==m.inside(b) && group.subjects.size()==4,"Timer missed a subject");
                check(group.residents.values().stream().anyMatch(e1->e1.getType()==EntityType.PIG) &&
                        group.residents.values().stream().anyMatch(e1->e1.getType()==EntityType.VILLAGER),"Missing villager or pig");
                check(group.residents.values().stream().noneMatch(e1->e1 instanceof ItemEntity item &&
                        item.getItem().is(ModItems.MEMORY_CAMERA.get())),"Camera duplicated inside");
                var sl=m.server.overworld();
                var still=sl.getEntitiesOfClass(ItemEntity.class,new net.minecraft.world.phys.AABB(32,97,32,48,104,48));
                check(still.stream().anyMatch(i->i.getItem().is(ModItems.MEMORY_CAMERA.get())) &&
                        still.stream().anyMatch(i->group.id.equals(PhotoCatalog.id(i.getItem()))),"No paper or camera outside");
                System.out.println("SERVER-TIMER camera=true print=true players=2 mobs=2");
                a.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                a.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
                Finger.touch(a,-1);
                check(group.suppressed<=m.now() && m.inside(b)==group,"Quieting a second camera affected an existing photo");
                for (int y=100;y<104;y++) m.studio().setBlockAndUpdate(group.toWorld(new BlockPos(41,y,39)),Blocks.OAK_LOG.defaultBlockState());
                phase=10;
                due=age+19;
            } else if (phase==10) {
                a.setItemInHand(InteractionHand.OFF_HAND,PhotoCatalog.paper(group.card()));
                Finger.touch(a,-1);
                check(group.suppressed>m.now() && m.inside(a)==null && m.inside(b)==null,"Paper suppression did not free both visitors");
                check(has(group,a) && !has(group,b),"Opaque trunk did not mask only the hidden player");
                phase=11;
                due=age+20;
            } else if (phase==11) {
                if (group.saves.get()>0) return;
                var file=PhotoPort.folder().resolve("library").resolve(group.id+".nbt");
                var stored=new Photo(PhotoPort.read(file),31);
                check(has(stored,a) && !has(stored,b),"Stored portrait changed");
                check(group.loaded.isEmpty() && group.list("Live").stream().noneMatch(n->((net.minecraft.nbt.CompoundTag)n).getBoolean("Captured")),
                        "Captured actors remained in the room");
                System.out.println("SERVER-PORTRAIT quiet=true before=true after=true front=true hidden=false persisted=true");
                phase=12;
            } else {
                phase=-1;
                m.server.halt(false);
            }
        } catch (Throwable problem) {
            System.out.println("SERVER-FAIL "+problem);
            phase=-1;
            m.server.halt(false);
        }
    }
}
