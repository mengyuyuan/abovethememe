package com.abovethememe.photo;

import com.abovethememe.registry.ModCreativeTabs;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid="abovethememe",value=Dist.CLIENT)
public final class JourneyReaderGameTest {
    private static boolean joined,inside,returned;
    private static int wait,age,worldTicks,retry;
    private static boolean nether,grey,rejoined,front,hidden,moved;
    private static int frontTicks,hiddenTicks,still,frozen;
    private static double pigX=Double.NaN;
    private static void observe(Minecraft mc) throws Exception {
        if (!(mc.screen instanceof PhotoScreen)) return;
        var field=Viewer.class.getDeclaredField("clock");
        field.setAccessible(true);
        var clock=(CompoundTag)field.get(null);
        boolean player=false;
        double x=Double.NaN;
        for (var pose:clock.getList("Poses",10)) {
            var actor=(CompoundTag)pose;
            if ("minecraft:pig".equals(actor.getString("Mob"))) x=actor.getDouble("X");
            else if (!actor.contains("Mob")) player=true;
        }
        if (Double.isNaN(x)) return;
        if (player && !front && ++frontTicks>=8) {
            front=true;
            pigX=x;
            System.out.println("READER-FRONT pig="+x);
            Screenshot.grab(mc.gameDirectory,"front.png",mc.getMainRenderTarget(),c->{});
        }
        if (!player && front && !hidden && ++hiddenTicks>=8) {
            hidden=true;
            moved=Math.abs(x-pigX)>.5;
            System.out.println("READER-TREE hidden=true pigMoved="+moved+" x="+x);
            Screenshot.grab(mc.gameDirectory,"tree.png",mc.getMainRenderTarget(),c->{});
        }
        if (hidden && moved && mc.player.tickCount%20==0) mc.setScreen(null);
    }
    @SubscribeEvent public static void run(TickEvent.ClientTickEvent event) {
        var mc=Minecraft.getInstance();
        if (event.phase!=TickEvent.Phase.END || mc.getOverlay()!=null) return;
        try {
            if (++age>5000) throw new IllegalStateException("Timeout inside="+inside);
            if (!joined) {
                if (mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
                if (!(mc.screen instanceof TitleScreen)) return;
                mc.options.pauseOnLostFocus=false;
                var ip="127.0.0.1:"+System.getenv().getOrDefault("OOB_JOURNEY_PORT","45934");
                ConnectScreen.startConnecting(mc.screen,mc,ServerAddress.parseString(ip),new ServerData("PhotoQA",ip,true),false);
                joined=true;
                return;
            }
            var name=mc.getUser().getName();
            if (mc.screen instanceof DisconnectedScreen) {
                boolean guestTest=name.equals("ReaderB") && (
                        "1".equals(System.getenv("OOB_QA_GUESTS")) && GuestReaderGameTest.inside ||
                        "1".equals(System.getenv("OOB_QA_ECHO")) && com.abovethememe.client.egg.EchoReaderGameTest.resuming);
                if (!rejoined && (guestTest || (name.equals("ReaderA") && nether) || (name.equals("ReaderB") && grey))) {
                    if (++retry<(guestTest?235:name.equals("ReaderA")?180:44)) return;
                    rejoined=true;
                    joined=false;
                    mc.setScreen(new TitleScreen());
                    System.out.println("READER-REJOIN "+name);
                    return;
                }
                System.out.println("READER-END "+name+" returned="+returned+" rejoined="+rejoined+" hidden="+hidden+" moved="+moved);
                mc.stop();
                return;
            }
            if (mc.level==null || mc.player==null || mc.screen instanceof ReceivingLevelScreen) return;
            if ("1".equals(System.getenv("OOB_QA_SHUTTER"))) { ShutterReaderGameTest.tick(mc,name); return; }
            if ("1".equals(System.getenv("OOB_QA_PRESSURE"))) { com.abovethememe.client.aimu.PressureReaderGameTest.tick(mc,name); return; }
            if ("1".equals(System.getenv("OOB_QA_ECHO"))) { com.abovethememe.client.egg.EchoReaderGameTest.tick(mc,name,rejoined); return; }
            if ("1".equals(System.getenv("OOB_QA_GUESTS"))) { GuestReaderGameTest.tick(mc,name); return; }
            if ("1".equals(System.getenv("OOB_QA_DIAL"))) { DialReaderGameTest.tick(mc,name); return; }
            if ("1".equals(System.getenv("OOB_QA_VIEW"))) { SharedReaderGameTest.tick(mc,name); return; }
            if (name.equals("ReaderC")) { observe(mc); return; }
            if (name.equals("ReaderA") && mc.screen instanceof PhotoScreen) {
                var field=Viewer.class.getDeclaredField("clock");
                field.setAccessible(true);
                var clock=(CompoundTag)field.get(null);
                if (clock.getBoolean("Imprint")) {
                    if (++frozen==12) Screenshot.grab(mc.gameDirectory,"imprint.png",mc.getMainRenderTarget(),c->{});
                } else if (++still==12) Screenshot.grab(mc.gameDirectory,"still.png",mc.getMainRenderTarget(),c->{});
                if (still==23 && frozen==0) { still++; mc.setScreen(null); }
            }
            if (mc.level.dimension()==Level.NETHER) nether=true;
            if (Viewer.lost() && nether) {
                if (!grey) System.out.println("READER-LOST true");
                grey=true;
            }
            if (mc.level.dimension()==Photos.STUDIO) {
                if (!inside) System.out.println("READER-IN "+mc.getUser().getName());
                inside=true;
                if (++worldTicks==20) Screenshot.grab(mc.gameDirectory,"shared.png",mc.getMainRenderTarget(),c->{});
                return;
            }
            if (inside && mc.level.dimension()==Level.OVERWORLD && !returned) {
                returned=true;
                System.out.println("READER-HOME "+mc.getUser().getName());
            }
            if (inside || rejoined || PhotoCatalog.cards.isEmpty()) return;
            if (PhotoCatalog.cards.size()!=1) throw new IllegalStateException("Server album mixed with local one");
            var item=PhotoCatalog.cards.keySet().iterator().next();
            if (++wait==25) {
                var screen=new CreativeModeInventoryScreen(mc.player,mc.level.enabledFeatures(),true);
                mc.setScreen(screen);
                var select=CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab",CreativeModeTab.class);
                select.setAccessible(true);
                select.invoke(screen,ModCreativeTabs.PHOTOS.get());
            } else if (wait==36) {
                var screen=(CreativeModeInventoryScreen)mc.screen;
                var paper=screen.getMenu().slots.subList(0,45).stream().map(slot->slot.getItem())
                        .filter(stack->item.equals(PhotoCatalog.id(stack))).findFirst().orElseThrow().copy();
                mc.setScreen(null);
                mc.player.getInventory().selected=0;
                mc.player.getInventory().setItem(0,paper);
                mc.gameMode.handleCreativeModeItemAdd(paper,36);
                System.out.println("READER-TAB "+mc.getUser().getName()+" id="+item);
            } else if (wait==48) {
                var packet=new CompoundTag();
                packet.putUUID("Id",item);
                Viewer.send("enter",packet);
            }
        } catch (Throwable ex) {
            System.out.println("READER-FAIL "+ex);
            mc.stop();
        }
    }
}
