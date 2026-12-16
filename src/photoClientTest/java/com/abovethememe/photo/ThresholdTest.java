package com.abovethememe.photo;

import net.minecraft.client.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/** Short, opt-in crossing of a one-column print, including a return before loss. */
final class ThresholdTest {
    static final boolean enabled="1".equals(System.getenv("OOB_QA_THRESHOLD"));
    static volatile int step;
    static volatile boolean pending;
    static int last,wait;
    static Photo film;

    static void check(boolean ok,String what) {
        if (!ok) throw new AssertionError("WINDOW-FAIL "+step+" "+what);
    }
    static void tick(Minecraft mc,int tick) {
        int n=step;
        if (n>=14 || tick>540) {
            System.out.println(n==14?"WINDOW-PASS":"WINDOW-FAIL exit "+n);
            mc.stop();return;
        }
        if (pending) return;
        if (n!=last) { last=n;wait=0; }
        try {
            ++wait;
            if (n==11 && wait==3) Viewer.send("inside",new net.minecraft.nbt.CompoundTag());
            if (n==5 && wait==4) mc.options.keyUp.setDown(true);
            if (n==5 && wait==18) mc.options.keyUp.setDown(false);
            if (n==3 && wait==5) {
                check(mc.screen instanceof PhotoScreen,"paper");
                mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_W,0,0);
                check(PhotoPass.busy(),"approach");
            }
            if (n==3 && wait==11 || n>=4 && n<=12 && wait==15)
                Screenshot.grab(mc.gameDirectory,"threshold-"+n+".png",mc.getMainRenderTarget(),msg->{});
            if ((n==3 || n==13) && PhotoPass.busy() && wait<145) return;
            if (wait<20 || n==3 && wait<34) return;
            if (n==4) {
                check(mc.screen instanceof PhotoScreen,"dock");
                float yaw=mc.player.getYRot();
                mc.screen.mouseClicked(50,50,0);
                mc.screen.mouseDragged(100,50,0,50,0);
                mc.screen.mouseReleased(100,50,0);
                check(mc.player.getYRot()!=yaw,"turn with dock open");
                mc.screen.onClose();
            }
            if (n==13) check(!PhotoPass.busy() && mc.level.dimension()!=Photos.STUDIO,"return");
            if (n==11) {
                JournalTest.click(mc,"快门");
                mc.screen.onClose();
            }
            check(Viewer.lost()==(n==11),"lost="+Viewer.lost());
            if (n==5 || n==6 || n==8 || n==9 || n==10)
                check(mc.player.getY()>=-60.1,"fell through grey ground");
            System.out.println("WINDOW-VIEW "+n+" height="+mc.player.getY()+" lost="+Viewer.lost());
            var server=mc.getSingleplayerServer();
            pending=true;
            server.execute(()->{
                try { run(server.getPlayerList().getPlayers().get(0),n); step++; }
                catch (Throwable e) { e.printStackTrace(); step=99; }
                finally { pending=false; }
            });
        } catch (Throwable e) { e.printStackTrace();step=99; }
    }
    private static void move(ServerPlayer p,double x,float yaw) {
        p.connection.teleport(film.dx+x,-60,film.dz+4.5,yaw,9);
    }
    static void run(ServerPlayer p,int n) throws Exception {
        var m=Photos.current;
        switch (n) {
            case 0,1 -> JournalTest.run(p,n);
            case 2 -> {
                film=m.album.active.values().stream().filter(f->f.subjects.contains(JournalTest.cow.getUUID())).findFirst().orElseThrow();
                p.setItemInHand(InteractionHand.MAIN_HAND,PhotoCatalog.paper(film.card()));
                PhotoActions.open(p,p.getMainHandItem());
            }
            case 3 -> {
                check(m.inside(p)==film && !PhotoPass.busy(),"entrance");
                check(PhotoMargin.depth(film,film.dx+48.,film.dz+4)==32,"inclusive boundary");
                check(PhotoMargin.depth(film,film.dx-3.,film.dz-4.)==5,"corner");
                move(p,8.5,180);
                PhotoActions.open(p,p.getMainHandItem());
            }
            case 4 -> {
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                move(p,15.5,-90);
            }
            case 5 -> {
                check(p.getX()>film.dx+16,"did not walk across the edge");
                move(p,36,-90);
            }
            case 6 -> move(p,15.5,90);
            case 7 -> move(p,28,90);
            case 8 -> move(p,41,-90);
            case 9 -> move(p,47.8,90);
            case 10 -> move(p,48.3,90);
            case 12 -> {
                check(m.inside(p)==film && film.contains(p.blockPosition()),"rescue");
                check(film.terrain.size()==1 && film.list("Chunks").size()==1,"expanded real world");
                m.leave(p,film);
            }
        }
    }
}
