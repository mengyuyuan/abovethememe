package com.abovethememe.photo;

import com.abovethememe.core.conceptknife.ConceptRules;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.*;

final class GuestReaderGameTest {
    private static int phase,age;
    private static Screen last;
    static boolean inside;

    private static void step(String label) {
        System.out.println("GUEST-CLIENT "+phase+" "+label);
        phase++; age=0;
    }
    private static void click(Screen screen,String label,int at) {
        for (var w:screen.children()) if (w instanceof Button b && b.getMessage().getString().equals(label) && at--==0) {
            b.onPress(); step(label); return;
        }
        throw new IllegalStateException("Missing "+label);
    }
    private static int find(Screen screen,String target) throws Exception {
        var field=PhotoRosterScreen.class.getDeclaredField("data");
        field.setAccessible(true);
        var rows=((CompoundTag)field.get(screen)).getList("People",10);
        for (int i=0;i<rows.size();i++) if (rows.getCompound(i).getString("Name").equals(target)) return i;
        throw new IllegalStateException("Missing "+target);
    }
    static void tick(Minecraft mc,String name) throws Exception {
        if (!name.equals("ReaderA")) {
            boolean now=mc.level.dimension()==Photos.STUDIO;
            if (now!=inside) {
                inside=now;
                System.out.println("GUEST-MOVED "+name+" inside="+inside);
            }
            return;
        }
        var s=mc.screen;
        if (last!=s) { age=0; last=s; }
        if (++age<10) return;
        if (age%180==0) System.out.println("GUEST-WAIT "+phase+" "+s+" "+mc.player.getMainHandItem());
        if (phase==2 || phase==5 || phase==8) {
            if (!ConceptRules.key(mc.player.getMainHandItem()).equals("photo:guest")) return;
            if (s!=null) { mc.setScreen(null); return; }
            if (phase==2) {
                for (var e:mc.level.entitiesForRendering()) if (e instanceof ItemFrame frame && e.distanceToSqr(mc.player)<25) {
                    mc.gameMode.interact(mc.player,frame,InteractionHand.MAIN_HAND);
                    step("wall"); return;
                }
            } else if (phase==5) {
                var pos=new BlockPos(40,99,37);
                mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atBottomCenterOf(pos.above()),Direction.UP,pos,false));
                step("block");
            } else {
                mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND);
                step("offhand");
            }
            return;
        }
        if (s instanceof PhotoScreen) {
            if (age==10) Screenshot.grab(mc.gameDirectory,"guests-screen-"+phase+".png",mc.getMainRenderTarget(),c->{});
            if (age<15) return;
            if (phase==0 || phase==3 || phase==6) click(s,"概念刀 · 切下关系",0);
            else if (phase==9 || phase==12) click(s,"手稿 · 相片中的人",0);
            else if (phase==11) click(s,"指尖压住相纸",0);
        } else if (s instanceof PhotoRosterScreen) {
            if (age==10) Screenshot.grab(mc.gameDirectory,"guests-names-"+phase+".png",mc.getMainRenderTarget(),c->{});
            if (age<14) return;
            if (phase==1 || phase==4 || phase==7) click(s,"切下关系",find(s,"ReaderB"));
            else if (phase==10) click(s,"按指时保留",find(s,"ReaderB"));
            else if (phase==13) click(s,"放回",find(s,"ReaderB"));
        }
    }
}
