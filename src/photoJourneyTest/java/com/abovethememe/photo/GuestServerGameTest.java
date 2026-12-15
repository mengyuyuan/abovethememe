package com.abovethememe.photo;

import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.registry.ModItems;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** ReaderA moves B from a group portrait into a second photograph. C stays behind. */
final class GuestServerGameTest {
    private static final BlockPos wall=new BlockPos(40,101,38), mount=new BlockPos(40,99,37);
    private static int phase,age;
    private static Photo group,bridge;
    private static ItemStack paper;
    private static ItemFrame frame;
    private static ListTag recorded;
    private static void check(boolean ok,String why) {
        if (!ok) throw new IllegalStateException("Transfer "+phase+" "+why);
    }
    private static void next(String detail) {
        System.out.println("GUEST-STEP "+phase+" "+detail);
        phase++; age=0;
    }
    private static void hands(ServerPlayer a,ItemStack main,ItemStack other) {
        a.setItemInHand(InteractionHand.MAIN_HAND,main);
        a.setItemInHand(InteractionHand.OFF_HAND,other);
        a.containerMenu.broadcastChanges();
    }
    private static ItemStack blade() { return new ItemStack(ModItems.CONCEPT_KNIFE.get()); }
    private static void equipRelation(ServerPlayer a,ServerPlayer b,ItemStack destination) {
        var inv=a.getInventory();
        int found=-1;
        for (int i=0;i<inv.getContainerSize();i++) {
            var stack=inv.getItem(i);
            if (!"photo:guest".equals(ConceptRules.key(stack))) continue;
            check(found<0 && stack.getCount()==1 && b.getUUID().equals(PhotoPort.tag(stack).getUUID("OobGuest")),
                    "Duplicate or wrong identity");
            found=i;
        }
        check(found>=0,"Missing relation paper");
        hands(a,inv.removeItemNoUpdate(found),destination);
    }
    private static void intact(ServerPlayer b,ServerPlayer c) {
        check(b.getInventory().getItem(6).is(Items.DIAMOND) && b.getInventory().countItem(Items.DIAMOND)==3 &&
                c.getInventory().getItem(7).is(Items.EMERALD) && c.getInventory().countItem(Items.EMERALD)==5,"Luggage changed");
    }
    private static ItemFrame frame(ServerLevel sl,BlockPos at,ItemStack stack) {
        sl.setBlockAndUpdate(at.south(),Blocks.STONE.defaultBlockState());
        var frame=new ItemFrame(sl,at,Direction.NORTH);
        frame.setItem(stack.copy(),false);
        check(sl.addFreshEntity(frame),"Missing frame");
        return frame;
    }
    static boolean tick(Photos m) throws Exception {
        var list=m.server.getPlayerList();
        var a=list.getPlayerByName("ReaderA");
        var b=list.getPlayerByName("ReaderB");
        var c=list.getPlayerByName("ReaderC");
        if (phase==13 && b==null && a!=null && group.suppressed<=m.now()) {
            Finger.freeze(a,group,a.position());
            check(group.suppressed>m.now(),"Second pressure did not occur");
            next("finger while B offline");
            return false;
        }
        if (a==null || b==null || c==null || Math.min(a.tickCount,Math.min(b.tickCount,c.tickCount))<40) return false;
        check(++age<560,"Timeout");
        var sl=m.server.overworld();
        if (phase>=1) intact(b,c);
        if (phase>=3 && phase<=9) {
            check(m.inside(c)==group,"Another person was moved");
            check(FrameHistory.poses(group).equals(recorded),"Historical actors were changed");
        }
        switch (phase) {
            case 0 -> {
                var input=PhotoPort.read(PhotoPort.folder().resolve("bridge.oobphoto"));
                bridge=m.album.get(input.getUUID("Id"));
                check(bridge!=null && !bridge.flat(),"No target");
                // Model an album which sat idle for over a minute before the camera came out.
                bridge.lastUse=m.now()-1300;
                list.op(a.getGameProfile());
                for (var p:List.of(a,b,c)) {
                    p.getInventory().clearContent();
                    p.getInventory().selected=0;
                    p.setGameMode(GameType.SURVIVAL);
                }
                for (int x=32;x<48;x++) for (int z=32;z<48;z++)
                    sl.setBlock(new BlockPos(x,99,z),Blocks.STONE.defaultBlockState(),2);
                a.getPersistentData().putInt("OobBefore",1);
                a.getPersistentData().putInt("OobAfter",0);
                a.connection.teleport(40.5,100,35.5,0,2);
                b.connection.teleport(38.5,100,42.5,180,0);
                c.connection.teleport(42.5,100,42.5,180,0);
                b.getInventory().setItem(6,new ItemStack(Items.DIAMOND,3));
                c.getInventory().setItem(7,new ItemStack(Items.EMERALD,5));
                hands(a,new ItemStack(ModItems.MEMORY_CAMERA.get()),ItemStack.EMPTY);
                next("ready");
            }
            case 1 -> {
                if (age<42) return false;
                PhotoActions.begin(a,a.getMainHandItem(),false,null);
                next("exposed");
            }
            case 2 -> {
                group=m.inside(b);
                if (group==null) return false;
                check(group==m.inside(c) && group.data.contains("Print"),"Missing group");
                var inv=a.getInventory();
                for (int i=0;i<inv.getContainerSize();i++) if (group.id.equals(PhotoCatalog.id(inv.getItem(i))))
                    paper=inv.removeItemNoUpdate(i);
                check(paper!=null,"No group photo");
                m.seek(group,-12);
                recorded=FrameHistory.poses(group);
                check(recorded.size()>=2,"No historical actors");
                frame(sl,new BlockPos(45,101,45),paper);
                frame=frame(sl,wall,PhotoCatalog.paper(bridge.card()));
                hands(a,paper,blade());
                PhotoActions.open(a,paper);
                next("group=2 copies=2 past="+recorded.size());
            }
            case 3 -> {
                if (m.inside(b)!=null) return false;
                check(b.distanceToSqr(a)<10,"Wrong copy won the exit");
                equipRelation(a,b,ItemStack.EMPTY);
                var held=a.getMainHandItem();
                var live=m.album.get(PhotoCatalog.id(frame.getItem()));
                check(live!=null && live.id.equals(bridge.id),"Wrong destination");
                System.out.println("GUEST-CACHE refreshed="+(live!=bridge));
                bridge=live;
                bridge.suppressed=m.now()+6;
                check(PhotoMounts.interact(a,frame,held),"Frame interaction missed");
                check(held.getCount()==1 && m.inside(b)==null,"Failed paste used the ticket");
                bridge.suppressed=0;
                next("selected=B retained=C suppressed=kept");
            }
            case 4 -> {
                var entered=m.inside(b);
                if (entered==null) return false;
                check(entered.id.equals(bridge.id),"Entered the wrong print");
                bridge=entered;
                check(a.getMainHandItem().isEmpty(),"Wall did not consume the paper");
                var stale=new CompoundTag();
                stale.putUUID("Id",group.id); stale.putUUID("Guest",b.getUUID());
                hands(a,paper,blade());
                PhotoActions.request(a,"cutGuest",stale);
                check(m.inside(b)==bridge,"Stale cut moved a person");
                hands(a,blade(),ItemStack.EMPTY);
                next("wall=true stale=ignored");
            }
            case 5 -> {
                if (age<17) return false;
                var wallView=new CompoundTag();
                wallView.putInt("Frame",frame.getId());
                wallView.putUUID("Id",bridge.id);
                PhotoActions.request(a,"inspect",wallView);
                next("inspect wall");
            }
            case 6 -> {
                if (m.inside(b)!=null) return false;
                check(b.blockPosition().distSqr(wall)<12,"Not returned by the frame");
                var hold=PhotoReel.paper("hold",group);
                check(ConceptRules.apply(ConceptRules.block(a,mount),hold),"Could not bind floor");
                b.connection.teleport(44.5,100,42.5,0,0);
                a.connection.teleport(40.5,100,35.5,0,39);
                equipRelation(a,b,ItemStack.EMPTY);
                next("wall extraction=true");
            }
            case 7 -> {
                if (m.inside(b)!=group) return false;
                check(a.getMainHandItem().isEmpty(),"Block kept paper");
                hands(a,blade(),ItemStack.EMPTY);
                PhotoActions.request(a,"mount",new CompoundTag());
                next("block=true");
            }
            case 8 -> {
                if (m.inside(b)!=null) return false;
                check(b.blockPosition().distSqr(mount.above())<6,"Not returned beside mounted block");
                equipRelation(a,b,paper);
                next("block extraction=true");
            }
            case 9 -> {
                if (m.inside(b)!=group) return false;
                check(a.getMainHandItem().isEmpty() && !a.isShiftKeyDown(),"Hand graft failed");
                hands(a,paper,new ItemStack(ModItems.AUTHOR_BRUSH.get()));
                PhotoActions.open(a,paper);
                next("offhand=true crouch=false");
            }
            case 10 -> {
                if (!PhotoManuscript.kept(b,group)) return false;
                check(!PhotoManuscript.kept(c,group) && m.inside(c)==group,"Pen targeted another person");
                next("keep=B");
            }
            case 11 -> {
                if (age<20) return false;
                Finger.attach(a,true);
                hands(a,paper,ItemStack.EMPTY);
                PhotoActions.open(a,paper);
                next("finger ready");
            }
            case 12 -> {
                if (m.inside(c)!=null) return false;
                check(m.inside(b)==group && PhotoManuscript.kept(b,group) && group.suppressed>m.now(),"Finger broke higher rule");
                b.connection.disconnect(net.minecraft.network.chat.Component.literal("QA reconnect"));
                next("finger=B kept,C released");
            }
            case 13 -> { check(age<100,"Rejoined before second pressure"); }
            case 14 -> {
                if (age<25) return false;
                check(group.suppressed<m.now() && m.inside(b)==group && PhotoManuscript.kept(b,group),"Late forced exit");
                hands(a,paper,new ItemStack(ModItems.AUTHOR_BRUSH.get()));
                PhotoActions.open(a,paper);
                next("kept after reconnect, writing");
            }
            case 15 -> {
                if (m.inside(b)!=null) return false;
                check(!PhotoManuscript.kept(b,group) && m.inside(c)==null,"Pen release failed");
                m.seek(group,-12);
                check(FrameHistory.poses(group).equals(recorded),"Altered history");
                next("brush=B released");
            }
            case 16 -> {
                if (age<24) return false;
                System.out.println("GUEST-PASS frame block offhand historical=true diamonds=3 emeralds=5");
                return true;
            }
        }
        return false;
    }
}
