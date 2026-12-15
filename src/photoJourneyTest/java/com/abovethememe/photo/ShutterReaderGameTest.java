package com.abovethememe.photo;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.entity.animal.Pig;

final class ShutterReaderGameTest {
    private static int aim;
    private static final Set<String> shots=new HashSet<>();

    private static void shot(Minecraft mc,String key) {
        if (!shots.add(key)) return;
        Screenshot.grab(mc.gameDirectory,"lens-"+key+".png",mc.getMainRenderTarget(),s->{});
        System.out.println("LENS-FRAME "+key);
    }

    static void tick(Minecraft mc,String name) throws Exception {
        if (name.equals("ReaderB")) {
            var lean=Shutter.shadow(mc.player,0);
            if (lean!=null && lean.length()>.18) shot(mc,"warn");
            return;
        }
        var camera=mc.player.getMainHandItem();
        if (PhotoCuts.camera(camera) && !PhotoPort.tag(camera).contains("QuietUntil")) {
            if (++aim<43) mc.options.keyUse.setDown(true);
            else if (aim==43) mc.options.keyUse.setDown(false);
            if (aim==32) {
                var pigs=mc.level.getEntitiesOfClass(Pig.class,mc.player.getBoundingBox().inflate(8));
                if (pigs.isEmpty() || Shutter.shadow(pigs.get(0),0)==null) throw new AssertionError("No shadow");
                shot(mc,"focus");
            }
        }
        var field=Shutter.class.getDeclaredField("shots");
        field.setAccessible(true);
        for (var s:(List<?>)field.get(null)) {
            var clock=s.getClass().getDeclaredMethod("tick");
            clock.setAccessible(true);
            var figures=s.getClass().getDeclaredMethod("images");
            figures.setAccessible(true);
            int t=mc.player.tickCount-(int)clock.invoke(s);
            int count=((List<?>)figures.invoke(s)).size();
            if (count==0 && aim==0 && t>=24) shot(mc,"ordinary");
            if (count==2 && aim>0) {
                if (t>=6 && t<=9) shot(mc,"fold");
                if (t>=15 && t<=20) shot(mc,"forming");
                if (t>=26 && t<=31) shot(mc,"dry");
            }
        }
        if (aim>84 && !shots.contains("done")) {
            if (!shots.containsAll(List.of("ordinary","focus","fold","forming","dry")) || !((List<?>)field.get(null)).isEmpty())
                throw new AssertionError("LENS-FAIL "+shots);
            shot(mc,"done");
            System.out.println("LENS-CLIENT-PASS");
        }
    }
}
