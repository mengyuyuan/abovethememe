package com.abovethememe.photo;

import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid="abovethememe",value=Dist.CLIENT)
public final class SharedReaderGameTest {
    private static int phase,opens,closes,still;
    private static boolean opposite;
    private static Object read(String name) throws Exception {
        var field=Viewer.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }
    @SubscribeEvent public static void sound(net.minecraftforge.client.event.sound.PlaySoundEvent e) {
        if (!"1".equals(System.getenv("OOB_QA_VIEW")) || e.getSound()==null) return;
        var name=e.getSound().getLocation().getPath();
        if (name.equals("block.chest.open")) opens++;
        if (name.equals("block.chest.close")) closes++;
    }
    private static void press(Minecraft mc,String name) {
        for (var widget:mc.screen.children()) if (widget instanceof Button b && b.getMessage().getString().equals(name)) {
            b.onPress();
            return;
        }
        throw new IllegalStateException("Missing button "+name);
    }
    private static void seek(Minecraft mc,int time,CompoundTag n) {
        mc.screen.mouseClicked(mc.screen.width/2+118.0*time/n.getInt("Before"),mc.screen.height/2+38,0);
    }
    private static void require(boolean ok,String message) {
        if (!ok) throw new IllegalStateException(message+" at stage "+phase);
    }
    static void tick(Minecraft mc,String name) throws Exception {
        var n=(CompoundTag)read("clock");
        if (!n.hasUUID("Id")) return;
        int t=n.getInt("Time");
        boolean playing=n.getBoolean("Playing");
        if ("ReaderA".equals(name)) {
            if (phase==5 && mc.screen==null) {
                if (++still==46) {
                    var wall=((java.util.Map<?,?>)read("walls")).get(n.getUUID("Id"));
                    require(wall!=null && Viewer.wallFigures()>0,"Frame did not receive the actor");
                    var props=wall.getClass().getDeclaredMethod("transfers");
                    props.setAccessible(true);
                    require(((java.util.List<?>)props.invoke(wall)).size()==1,"Missing transfer on the frame");
                    System.out.println("SHARED-FRAME tick="+t+" transfer=true");
                    Screenshot.grab(mc.gameDirectory,"clock-frame.png",mc.getMainRenderTarget(),c->{});
                    Viewer.send("held",new CompoundTag());
                }
                return;
            }
            if (!(mc.screen instanceof PhotoScreen)) return;
            if (phase==0) { seek(mc,-100,n); phase++; }
            else if (phase==1 && t==-100 && !playing) { press(mc,"播放"); phase++; }
            else if (phase==2 && playing) phase++;
            else if (phase==3 && !playing) {
                require(t<0,"The other reader never paused");
                System.out.println("SHARED-HELD paused="+t);
                seek(mc,-64,n);
                phase++;
            } else if (phase==4 && !playing && t==-64) {
                for (int key:new int[]{262,263,262,262}) mc.screen.keyPressed(key,0,0);
                phase++;
            } else if (phase==5 && !playing && t==-60) {
                if (++still==14) {
                    require(((java.util.List<?>)read("transfers")).size()==1,"No diamond in the print");
                    Screenshot.grab(mc.gameDirectory,"clock-held.png",mc.getMainRenderTarget(),c->{});
                    System.out.println("SHARED-HELD tick="+t+" transfer=true rapidTaps=4");
                }
                if (still==19) mc.screen.onClose();
                if (mc.player.getInventory().getItem(8).is(Items.CLOCK)) { seek(mc,-100,n); phase++; }
            } else if (phase==6 && !playing && t==-100) { press(mc,"播放"); phase++; }
            else if (phase==7 && playing && t>=-25) {
                System.out.println("SHARED-OUTSIDE-PASS rewind=true opens="+opens+" closes="+closes);
                phase++;
            }
        } else if (n.getBoolean("Inside")) {
            if (phase==0 && playing && t<0) {
                Viewer.send("inside",new CompoundTag());
                phase++;
            } else if (phase==1 && playing && t>=-70 && mc.screen instanceof PhotoScreen) {
                press(mc,"暂停");
                mc.screen.onClose();
                phase++;
            } else if (phase==2 && !playing && t==-60) {
                require(mc.screen==null,"Replay stole the screen");
                if (++still==14) {
                    var row=n.getList("Poses",10).getCompound(0);
                    var pos=BlockPos.of(row.getLong("Lid"));
                    require(mc.level.getBlockEntity(pos) instanceof ChestBlockEntity c && c.getOpenNess(1)>.5,"No open lid");
                    require(((java.util.List<?>)read("transfers")).size()==1,"No diamond in the room");
                    Screenshot.grab(mc.gameDirectory,"clock-guest.png",mc.getMainRenderTarget(),c->{});
                    System.out.println("SHARED-GUEST tick="+t+" open="+opens+" transfer=true menu=false");
                }
                if (!opposite && Math.abs(mc.player.getYRot()+135)<1) {
                    opposite=true;
                    Screenshot.grab(mc.gameDirectory,"clock-orbit.png",mc.getMainRenderTarget(),c->{});
                }
            } else if (phase==2 && playing && t<=-84) {
                require(opposite && opens==1 && closes==0,"Silent seek or free movement failed "+opposite+" "+opens+"/"+closes);
                phase++;
            } else if (phase==3 && playing && t>=-25) {
                require(opens==2 && closes==1,"Wrong replay audio "+opens+"/"+closes);
                System.out.println("SHARED-INSIDE-PASS orbit=true opens="+opens+" closes="+closes);
                phase++;
            }
        }
    }
}
