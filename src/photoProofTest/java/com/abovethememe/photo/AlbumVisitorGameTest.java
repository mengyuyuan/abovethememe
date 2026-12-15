package com.abovethememe.photo;

import com.abovethememe.registry.ModCreativeTabs;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;

/** Run seed and play in separate JVMs with -PphotoProofTest=album, in the isolated photoQA/album directory. */
final class AlbumVisitorGameTest {
    private static final boolean seed="seed".equals(System.getenv("OOB_QA_ALBUM"));
    private static final String saveA="AlbumHome";
    private static int step,ticks,age,world,visit;
    private static volatile String failure;
    private static volatile boolean checked;
    private static UUID id;
    private static boolean starting,confirmed,transition;
    private static int target() { return visit==1?-60:visit==2?-96:0; }
    private static void check(boolean ok,String reason) { if (!ok) throw new IllegalStateException(reason); }
    private static void next(int s) { step=s; age=0; }
    private static void server(Minecraft mc,Runnable task) {
        checked=false;
        mc.getSingleplayerServer().execute(()->{
            try { task.run(); checked=true; }
            catch (Throwable t) { t.printStackTrace(); failure=t.toString(); }
        });
    }
    private static void shot(Minecraft mc,String title) {
        Screenshot.grab(mc.gameDirectory,"album-"+title+".png",mc.getMainRenderTarget(),c->{});
    }
    private static CompoundTag clock() throws Exception {
        var field=Viewer.class.getDeclaredField("clock");
        field.setAccessible(true);
        return (CompoundTag)field.get(null);
    }
    private static void send(String op) {
        var n=new CompoundTag();
        n.putUUID("Id",id);
        n.putInt("Time",target());
        Viewer.send(op,n);
    }
    private static void portrait(CompoundTag c) {
        var poses=c.getList("Poses",10);
        check(c.getBoolean("Imprint") && poses.size()==2 &&
                poses.stream().anyMatch(t->((CompoundTag)t).getString("Name").equals("ReaderC")) &&
                poses.stream().anyMatch(t->((CompoundTag)t).getString("Mob").equals("minecraft:sheep")),
                "Visible person and sheep should survive. Occluded person should not appear: "+poses);
    }
    // Hover the chosen slot without moving the desktop cursor.
    private static class Shelf extends CreativeModeInventoryScreen {
        int hover;
        Shelf(Minecraft mc) { super(mc.player,mc.level.enabledFeatures(),true); }
        @Override public void render(GuiGraphics g,int x,int y,float tick) {
            var s=getMenu().slots.get(hover);
            super.render(g,getGuiLeft()+s.x+8,getGuiTop()+s.y+8,tick);
        }
    }
    private static void search(Minecraft mc,String term,int expected) throws Exception {
        var screen=new Shelf(mc);
        mc.setScreen(screen);
        var select=CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab",CreativeModeTab.class);
        select.setAccessible(true);
        select.invoke(screen,ModCreativeTabs.PHOTOS.get());
        for (char c:term.toCharArray()) screen.charTyped(c,0);
        var slots=screen.getMenu().slots.subList(0,45);
        var results=slots.stream().map(s->PhotoCatalog.id(s.getItem())).filter(Objects::nonNull).toList();
        check(results.size()==expected && new HashSet<>(results).size()==expected,"query '"+term+"' found "+results);
        if (expected==0) return;
        for (int i=0;i<expected;i++) {
            var card=PhotoCatalog.cards.get(results.get(i));
            if (visit!=0 && (visit==1)!=card.contains("Cuts")) continue;
            screen.hover=i;
            id=results.get(i);
            return;
        }
        throw new IllegalStateException("Missing edition "+visit);
    }
    private static void prepare(Path fixtures) {
        try {
            var m=Photos.current;
            var dir=PhotoPort.folder();
            var portrait=PhotoPort.read(m.album.export(m.album.get(id)));
            portrait.putString("Title","定格合影");
            var a=PhotoPort.read(fixtures.resolve("front.oobphoto"));
            var b=PhotoPort.read(fixtures.resolve("side.oobphoto"));
            a.putString("Title","旧桥归来");
            b.putString("Title","旧桥归来");
            b.putUUID("Id",a.getUUID("Id"));
            var cuts=new ListTag();
            var row=new CompoundTag();
            row.putInt("In",-20); row.putInt("Out",-10);
            cuts.add(row);
            a.put("Cuts",cuts);
            Album.write(dir.resolve("imprint.oobphoto"),portrait);
            Album.write(dir.resolve("front.oobphoto"),a);
            Album.write(dir.resolve("side.oobphoto"),b);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    private static void verifyRoom() {
        var m=Photos.current;
        var p=m.server.getPlayerList().getPlayers().get(0);
        var f=m.inside(p);
        check(f!=null && f.id.equals(id) && f.time==target(),"Wrong room or clock");
        if (visit==0) {
            check(!f.data.contains("Portrait"),"Frozen overlay should lift in the live room");
            PhotoActions.command(p,"reset");
            check(f.data.getList("Portrait",10).size()==2,"Imported portrait missing after reset");
        } else {
            var marker=f.toWorld(new BlockPos(14,-60,14));
            var color=visit==1?Blocks.RED_WOOL:Blocks.BLUE_WOOL;
            if (world==0) {
                check(m.studio().isEmptyBlock(marker),"Crossed edits");
                m.studio().setBlockAndUpdate(marker,color.defaultBlockState());
                m.edit(marker);
            } else {
                check(m.studio().getBlockState(marker).is(color),"Wrong or missing edit");
                PhotoActions.command(p,"reset");
                check(m.studio().isEmptyBlock(marker),"Reset kept an edit");
                check(PhotoReel.gap(f,-15)==(visit==1),"Reset changed the sender's cut");
            }
        }
        if (world==1 || visit==0) {
            try {
                var pack=PhotoPort.read(m.album.export(f));
                check(!pack.contains("InitialCuts") && !pack.contains("InitialPortrait"),"Private baseline in re-export");
            } catch (Exception e) { throw new RuntimeException(e); }
        }
        System.out.println("ALBUM-ROOM world="+world+" visit="+visit+" id="+id+" verified");
    }
    static void tick(Minecraft mc) {
        try {
            if (failure!=null || ++ticks>2400) throw new IllegalStateException(failure==null?"Timeout":failure);
            if (ticks%250==0) System.out.println("ALBUM-STATE "+world+"/"+visit+"/"+step+" age="+age+" "+mc.screen);
            if (transition) {
                if (mc.getSingleplayerServer()!=null || !(mc.screen instanceof TitleScreen) || ++age<15) return;
                age=0;
                starting=transition=false;
            }
            if (!starting) {
                if (mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
                if (!(mc.screen instanceof TitleScreen)) return;
                starting=true;
                mc.options.pauseOnLostFocus=false;
                if (seed || world==1) PhotoProofGameTest.fresh(mc,world==0?saveA:saveA+"-"+System.currentTimeMillis());
                else mc.createWorldOpenFlows().loadLevel(mc.screen,saveA);
                return;
            }
            if (!seed && world==0 && mc.screen instanceof ConfirmScreen prompt) {
                for (var child:prompt.children()) if (child instanceof Button b && b.active) { b.onPress(); break; }
                return;
            }
            if (!seed && world==0 && !confirmed && mc.screen instanceof BackupConfirmScreen prompt) {
                for (var child:prompt.children()) if (child instanceof Button b &&
                        b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents label &&
                        label.getKey().equals("selectWorld.backupJoinConfirmButton")) {
                    confirmed=true; b.onPress(); break;
                }
                return;
            }
            if (mc.level==null || mc.player==null || mc.getSingleplayerServer()==null || mc.screen instanceof ReceivingLevelScreen) return;
            int t=++age;
            switch (step) {
                case 0 -> {
                    if (t<35 || PhotoCatalog.cards.size()<(seed?1:4)) return;
                    check(mc.player.getGameProfile().getName().equals("AlbumGuest"),"Not the visiting account");
                    server(mc,()->{
                        var m=Photos.current;
                        check(m.server.getPlayerCount()==1 && m.album.active.values().stream().allMatch(f->f.loaded.isEmpty()),"Rooms loaded on login");
                    });
                    next(1);
                }
                case 1 -> {
                    if (!checked) return;
                    search(mc,"ReaderB",0);
                    if (!seed) search(mc,"dEv",2);
                    search(mc,seed?"ReaderA":visit==0?"定格合影":"旧桥归来",visit==0?1:2);
                    next(2);
                }
                case 2 -> {
                    if (t==11) shot(mc,(seed?"seed":"grid-"+world+"-"+visit));
                    if (t<15) return;
                    var screen=(Shelf)mc.screen;
                    var paper=screen.getMenu().slots.get(screen.hover).getItem().copy();
                    check(id.equals(PhotoCatalog.id(paper)),"Async refresh lost query");
                    mc.setScreen(null);
                    mc.player.getInventory().selected=0;
                    mc.player.getInventory().setItem(0,paper);
                    mc.gameMode.handleCreativeModeItemAdd(paper,36);
                    next(3);
                }
                case 3 -> {
                    if (t==7) Viewer.send("held",new CompoundTag());
                    if (!(mc.screen instanceof PhotoScreen) || !clock().hasUUID("Id") || !clock().getUUID("Id").equals(id)) return;
                    if (visit==0) next(4);
                    else {
                        send("seek");
                        send("play");
                        next(10);
                    }
                }
                case 10 -> {
                    var c=clock();
                    if (!c.getBoolean("Playing") || c.getInt("Time")<target()+4) return;
                    System.out.println("ALBUM-PLAY world="+world+" visit="+visit+" time="+c.getInt("Time"));
                    send("seek");
                    next(4);
                }
                case 4 -> {
                    var c=clock();
                    if (t<12 || c.getInt("Time")!=target()) return;
                    if (visit==0) portrait(c);
                    else check(c.getFloat("Yaw")== (visit==1?0f:-90f),"Wrong viewpoint "+c.getFloat("Yaw"));
                    shot(mc,seed?"portrait":"view-"+world+"-"+visit);
                    if (seed) {
                        server(mc,()->prepare(mc.gameDirectory.toPath().resolve("fixtures")));
                        next(9);
                    } else {
                        mc.setScreen(null);
                        send("enter");
                        next(5);
                    }
                }
                case 5 -> {
                    var c=clock();
                    if (t<14 || mc.level.dimension()!=Photos.STUDIO || !c.getBoolean("Inside")) return;
                    if (visit!=0) {
                        var rows=c.getList("Poses",10);
                        check(rows.stream().anyMatch(v->((CompoundTag)v).getString("Name").equals("Dev") &&
                                ((CompoundTag)v).getFloat("Yaw")== (visit==1?45f:-90f)),"Wrong actor "+rows);
                    }
                    server(mc,AlbumVisitorGameTest::verifyRoom);
                    next(6);
                }
                case 6 -> { if (checked && t>=8) { send("leave"); next(7); } }
                case 7 -> {
                    if (t<14 || mc.level.dimension()==Photos.STUDIO) return;
                    if (visit==0) {
                        Viewer.send("held",new CompoundTag());
                        next(8);
                    } else if (visit==1) {
                        visit++;
                        next(1);
                    } else if (world==0) {
                        visit=0; world++;
                        next(0);
                        transition=true;
                        mc.level.disconnect();
                        mc.clearLevel(new TitleScreen());
                    } else next(9);
                }
                case 8 -> {
                    if (t<12 || !(mc.screen instanceof PhotoScreen) || !clock().hasUUID("Id")) return;
                    portrait(clock());
                    mc.setScreen(null);
                    visit++;
                    next(1);
                }
                case 9 -> {
                    if (!checked) return;
                    System.out.println("ALBUM-PASS "+(seed?"seed":"old and new saves"));
                    mc.stop();
                }
            }
        } catch (Throwable t) {
            System.out.println("ALBUM-FAILED "+world+"/"+visit+"/"+step+" age="+age+" "+t);
            t.printStackTrace();
            mc.stop();
        }
    }
}
