package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;

/** One short take with a real chest menu, the paper, shared clock and studio. */
final class JournalTest {
    static final boolean enabled="1".equals(System.getenv("OOB_QA_JOURNAL"));
    static final BlockPos BOX=new BlockPos(10,-60,10);
    static final Vec3 EYE=new Vec3(8.5,-60,4.5);
    static volatile int step;
    static int last,wait,taken,serial;
    static Photo film;
    static Mob cow;
    static void check(boolean ok,String text) {
        if (!ok) throw new AssertionError("JOURNAL-FAIL step="+step+" "+text);
    }
    static void click(Minecraft mc,String label) {
        for (var widget:mc.screen.children()) if (widget instanceof Button b && label.equals(b.getMessage().getString())) {
            check(b.active,label);b.onPress();return;
        }
        throw new AssertionError("JOURNAL-FAIL missing "+label+" on "+mc.screen);
    }
    static void tick(Minecraft mc,int tick) {
        int n=step;
        if (n>=15 || tick>550) {
            System.out.println(n==15?"JOURNAL-PASS":"JOURNAL-FAIL exit "+n);
            mc.stop();return;
        }
        if (n!=last) { last=n;wait=0; }
        try {
            if (++wait==3 && (n==7 || n==9 || n==10 || n==14)) click(mc,"事件");
            if (n==7 && wait==14) click(mc,"物品");
            if (n==9 && wait==14) {
                click(mc,"标记此刻");
                check(new PhotoBookmarks(mc.player.getUUID(),film.id).has(taken),"local bookmark");
                click(mc,"书签");
            }
            if (wait==21 && (n==7 || n==8 || n==9 || n==11 || n==14))
                Screenshot.grab(mc.gameDirectory,"journal-"+n+".png",mc.getMainRenderTarget(),msg->{});
            if (wait!=25) return;
            if (n==7 || n==8) {
                var s=(PhotoJournalScreen)mc.screen;
                check(s.mouseClicked(s.width/2+(n==7?90:-66),s.height/2-19,0),"filter/jump");
            }
            if (n==9) click(mc,"设 A 点");
            if (n==10) click(mc,"B 循环");
            if (n==14) check(mc.screen instanceof PhotoJournalScreen,"studio");
        } catch (Throwable ex) { ex.printStackTrace();step=99;return; }
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            try { run(server.getPlayerList().getPlayers().get(0),n); step++; }
            catch (Throwable ex) { ex.printStackTrace();step=99; }
        });
    }
    static void run(ServerPlayer p,int n) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        var req=new CompoundTag();
        if (film!=null) req.putUUID("Id",film.id);
        switch (n) {
            case 0 -> {
                sl.setDayTime(1000);
                for (int x=0;x<16;x++) for (int z=0;z<16;z++) sl.setBlock(new BlockPos(x,-61,z),Blocks.GRASS_BLOCK.defaultBlockState(),2);
                p.connection.teleport(EYE.x,EYE.y,EYE.z,0,8);
                cow=EntityType.COW.create(sl);
                cow.moveTo(8.5,-60,11,175,0);
                cow.setNoAi(true);sl.addFreshEntity(cow);
                sl.setBlockAndUpdate(BOX,Blocks.CHEST.defaultBlockState());
                ((ChestBlockEntity)sl.getBlockEntity(BOX)).setItem(0,new ItemStack(Items.DIAMOND,3));
                p.getPersistentData().putInt("OobBefore",1);p.getPersistentData().putInt("OobAfter",1);
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            }
            case 1 -> PhotoActions.begin(p,p.getMainHandItem(),false,null);
            case 2 -> {
                film=m.album.active.values().stream().filter(f->f.subjects.contains(cow.getUUID())).findFirst().orElseThrow();
                film.data.putString("Title","谁动了箱子");
                p.openMenu((ChestBlockEntity)sl.getBlockEntity(BOX));
            }
            case 3 -> p.containerMenu.quickMoveStack(p,0);
            case 4 -> {
                var menu=p.containerMenu;
                for (int i=27;i<menu.slots.size();i++) if (menu.getSlot(i).getItem().is(Items.DIAMOND)) {
                    menu.quickMoveStack(p,i);break;
                }
            }
            case 5 -> {
                p.closeContainer();
                PhotoCues.action(cow,"Hurt");PhotoCues.action(cow,"Swing");
            }
            case 6 -> {
                req.putInt("Group",PhotoJournal.ITEMS);
                var items=PhotoJournal.page(film,req,false).getList("Rows",10);
                System.out.println("JOURNAL-CHEST "+items);
                check(items.size()==3 && items.getCompound(0).getString("Label").equals("开箱")
                        && items.getCompound(1).getInt("N")==3 && items.getCompound(2).getInt("N")==3,"transfer");
                taken=items.getCompound(1).getInt("T");
                req.putInt("Group",0);req.putUUID("Subject",cow.getUUID());
                var hits=PhotoJournal.page(film,req,false).getList("Rows",10);
                System.out.println("JOURNAL-COW "+hits);
                check(hits.size()==2 && hits.getCompound(0).getInt("T")==hits.getCompound(1).getInt("T"),"simultaneous");
                m.seek(film,0);
                var paper=PhotoCatalog.paper(film.card());
                p.setItemInHand(InteractionHand.MAIN_HAND,paper);
                PhotoActions.open(p,paper);
            }
            case 9 -> {
                check(film.time==taken,"jump");
                req.putInt("Time",taken+6);PhotoActions.request(p,"seek",req);
                serial=film.seekSerial;
            }
            case 11 -> {
                check(film.looping() && film.time>=taken && film.time<=taken+6 && film.seekSerial>serial+1,"forward wrap");
                req.putInt("Speed",-8);PhotoActions.request(p,"speed",req);
                serial=film.seekSerial;
            }
            case 12 -> {
                check(film.looping() && film.time>=taken && film.time<=taken+6 && film.seekSerial>serial,"reverse wrap");
                req.putInt("Time",0);PhotoActions.request(p,"seek",req);
                check(!film.looping(),"loop release");
                m.enter(p,film,EYE,false);
            }
            case 13 -> PhotoActions.open(p,p.getMainHandItem());
            case 14 -> {
                var file=m.album.export(film);
                var copy=new Photo(PhotoPort.read(file),51);
                req.putInt("Group",PhotoJournal.ITEMS);
                check(PhotoJournal.page(copy,req,false).getInt("Count")==3,"export");
                System.out.println("JOURNAL-EXPORT bytes="+java.nio.file.Files.size(file));
            }
        }
    }
}
