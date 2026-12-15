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
public final class PhotoReaderGameTest {
    private static boolean joined,inside,returned;
    private static int wait,age,worldTicks;
    @SubscribeEvent public static void run(TickEvent.ClientTickEvent e) {
        var mc=Minecraft.getInstance();
        if (e.phase!=TickEvent.Phase.END || mc.getOverlay()!=null) return;
        try {
            if (++age>2300) throw new IllegalStateException("Timeout inside="+inside);
            if (!joined) {
                if (mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
                if (!(mc.screen instanceof TitleScreen)) return;
                mc.options.pauseOnLostFocus=false;
                var ip="127.0.0.1:"+System.getenv().getOrDefault("OOB_READER_PORT","45933");
                ConnectScreen.startConnecting(mc.screen,mc,ServerAddress.parseString(ip),new ServerData("PhotoQA",ip,true),false);
                joined=true;
                return;
            }
            if (mc.screen instanceof DisconnectedScreen) {
                System.out.println("READER-END returned="+returned);
                mc.stop();
                return;
            }
            if (mc.level==null || mc.player==null || mc.screen instanceof ReceivingLevelScreen) return;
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
            if (inside || PhotoCatalog.cards.isEmpty()) return;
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
