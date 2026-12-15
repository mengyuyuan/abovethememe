package com.abovethememe.photo;

import com.abovethememe.config.ServerConfig;
import com.abovethememe.registry.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import java.util.*;

/** Two readers pass the same stack. No waiting for or inventing fifteen minutes of history. */
final class DialServerGameTest {
    private static int phase,age,before;
    private static ItemStack camera;
    private static Photo first,second;
    private static final Set<UUID> seen=new HashSet<>();
    private static void check(boolean ok,String why) {
        if (!ok) throw new IllegalStateException("Dials stage "+phase+" "+why);
    }
    private static void pass(ServerPlayer from,ServerPlayer to) {
        if (from!=null) {
            check(from.getMainHandItem()==camera,"Camera replaced");
            from.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        }
        to.setItemInHand(InteractionHand.MAIN_HAND,camera);
        PhotoActions.settings(to);
    }
    private static boolean chose(ServerPlayer p,int front,int back) {
        return p.getPersistentData().contains("OobBefore") && Photos.minutes(p,true)==front && Photos.minutes(p,false)==back;
    }
    private static Photo shot(Photos m) {
        for (var f:m.album.active.values()) {
            if (!seen.add(f.id)) continue;
            check(f.time==0 && !f.playing && f.data.contains("Print"),"Missing photo or initial time");
            return f;
        }
        return null;
    }
    static boolean tick(Photos m) {
        var a=m.server.getPlayerList().getPlayerByName("ReaderA");
        var b=m.server.getPlayerList().getPlayerByName("ReaderB");
        if (a==null || b==null || Math.min(a.tickCount,b.tickCount)<80) return false;
        check(++age<730,"Timed out");
        if (phase==0) {
            seen.addAll(m.album.active.keySet());
            for (var p:List.of(a,b)) {
                p.getPersistentData().remove("OobBefore");
                p.getPersistentData().remove("OobAfter");
                p.getInventory().selected=0;
                p.connection.teleport(p==a?3.5:38.5,-60,5.5,0,70);
            }
            camera=new ItemStack(ModItems.MEMORY_CAMERA.get());
            pass(null,a);
            phase=-1;
        } else if (phase==-1 && age>=40) {
            check(!a.getPersistentData().contains("OobBefore") && !a.getPersistentData().contains("OobAfter"),
                    "Opening an untouched camera stored defaults");
            System.out.println("DIAL-DEFAULT untouched=true");
            PhotoActions.settings(a);
            phase=1;
        } else if (phase==1 && chose(a,3,8)) {
            PhotoActions.begin(a,camera,false,null);
            phase++;
        } else if (phase==2 && (first=shot(m))!=null) {
            before=first.before();
            check(before>0 && before<=3600 && before<=m.history.age && first.after()==9600,"Actual history or chosen future lost");
            System.out.println("DIAL-A chose=3/8 actualTicks="+before+"/"+first.after());
            pass(a,b);
            phase++;
        } else if (phase==3 && chose(b,0,0)) {
            PhotoActions.begin(b,camera,false,null);
            phase++;
        } else if (phase==4 && (second=shot(m))!=null) {
            check(second.before()==0 && second.after()==0 && !second.flat() && chose(a,3,8),"Borrower changed first choice");
            System.out.println("DIAL-B chose=0/0 live=true");
            pass(b,a);
            phase++;
        } else if (phase==5 && chose(a,3,7)) {
            // The fixture uses a local test server with a fresh config.
            ServerConfig.PHOTO_SELECT.set(false);
            ServerConfig.PHOTO_MAX_BEFORE.set(1);
            ServerConfig.PHOTO_MAX_AFTER.set(2);
            PhotoActions.settings(a);
            phase++;
            age=0;
        } else if (phase==6 && age==55) {
            check(Photos.minutes(a,true)==1 && Photos.minutes(a,false)==2,"Default not bounded");
            PhotoActions.begin(a,camera,false,null);
            phase++;
        } else if (phase==7) {
            var third=shot(m);
            if (third==null) return false;
            check(third.before()<=1200 && third.after()==2400 && first.before()==before && first.after()==9600 &&
                    second.before()==0 && second.after()==0,"Changed the old prints");
            ServerConfig.PHOTO_MAX_BEFORE.set(15);
            ServerConfig.PHOTO_MAX_AFTER.set(15);
            ServerConfig.PHOTO_SELECT.set(true);
            check(chose(a,3,7) && chose(b,0,0),"Override destroyed saved selections");
            System.out.println("DIAL-PASS camera=1 prints=3 personal=3/7,0/0 override=1/2 old=unchanged");
            return true;
        }
        return false;
    }
}
