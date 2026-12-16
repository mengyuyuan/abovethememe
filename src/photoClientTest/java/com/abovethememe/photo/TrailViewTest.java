package com.abovethememe.photo;

import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/** Use an isolated, single-take flat pasture fixture (trail.nbt) in the matching game version.
 * Stay at the entrance and check the actual client blocks, not just the server's saved keys. */
final class TrailViewTest {
    static final boolean enabled="1".equals(System.getenv("OOB_QA_TRAIL_VIEW"));
    private static volatile int stage;
    private static Photo film;
    private static BlockPos entrance;
    private static int first,columns,age;
    private static UUID key;
    private static long noon;
    private static void check(boolean good,String reason) {
        if (!good) throw new AssertionError("REACH-FAIL "+reason);
    }
    private static void sky(Minecraft mc) {
        var level=mc.level;
        check(PhotoSky.active() && level.dayTime()==PhotoSky.day(),"sky read live time");
        check(level.getTimeOfDay(0)==level.dimensionType().timeOfDay(PhotoSky.day()),"sun angle");
        if (PhotoSky.day()>1000 && PhotoSky.day()<12000)
            check(level.getSkyDarken(0)>.8f && level.getStarBrightness(0)<.01f,"dark at midday");
    }
    static void tick(Minecraft mc,int t) {
        if (stage==99 || t>450) {
            System.out.println("REACH-FAIL timeout or failure "+stage);
            mc.stop(); return;
        }
        if (t<16 || stage<0) return;
        var server=mc.getSingleplayerServer();
        try {
            if (stage==0) {
                stage=-1;
                server.execute(()->{
                    try {
                        var m=Photos.current;
                        var p=server.getPlayerList().getPlayers().get(0);
                        var data=PhotoPort.read(Path.of("trail.nbt"));
                        check(data.getString("Version").equals(PhotoPort.VERSION),"fixture version");
                        PhotoSegments.expand(Path.of("trail-segments"),data);
                        film=new Photo(data,8);
                        PhotoTake.resume(film);
                        m.album.active.put(film.id,film);
                        columns=film.terrain.size();
                        check(columns>=4,"short trail");
                        noon=film.data.getLong("PrintDay");
                        server.overworld().setDayTime(15500);
                        m.seek(film,0);
                        m.enter(p,film,null,false);
                        entrance=p.blockPosition();
                        check(m.inside(p)==film,"enter");
                        var marker=new net.minecraft.nbt.CompoundTag();
                        film.focus.markFirst(film,p,marker);
                        key=marker.getUUID("FirstSubject");
                        first=marker.getInt("FirstTime");
                        System.out.println("REACH-SERVER cells="+columns+" view="+server.getPlayerList().getViewDistance()+" first="+first);
                        stage=1;
                    } catch (Throwable failure) { failure.printStackTrace();stage=99; }
                });
                return;
            }
            age++;
            if (stage==1) {
                int count=0;
                for (var k:film.terrain.keySet()) {
                    int x=(ChunkPos.getX(k)<<4)+film.dx+8,z=(ChunkPos.getZ(k)<<4)+film.dz+8;
                    var pos=new BlockPos(x,-61,z);
                    if (mc.level.hasChunkAt(pos) && !mc.level.isEmptyBlock(pos)) count++;
                }
                int area=Viewer.clock().getLongArray("Area").length;
                if (age%20==0) System.out.println("REACH-WAIT age="+age+" blocks="+count+" area="+area);
                if (count<columns || area!=columns || Viewer.figure(key)==null) return;
                check(entrance.equals(mc.player.blockPosition()),"visitor moved");
                check(mc.level.getDayTime()==noon && server.overworld().getDayTime()>15000,"world time leaked");
                sky(mc);
                System.out.println("REACH-READY ticks="+age+" blocks="+count+" area="+area+" photo="+noon+" world="+server.overworld().getDayTime());
                var n=new net.minecraft.nbt.CompoundTag();
                n.putUUID("Id",film.id);n.putInt("Time",-film.before());
                Viewer.send("seek",n);
                Viewer.send("inside",new net.minecraft.nbt.CompoundTag());
                age=0;stage=2;
            } else if (stage==2 && age>=12 && mc.screen instanceof PhotoScreen) {
                check(Viewer.figure(key)==null,"subject before first appearance");
                check(PhotoSky.active() && mc.level.getDayTime()<15000,"missing edge returned current sky");
                sky(mc);
                Screenshot.grab(mc.gameDirectory,"trail-dock.png",mc.getMainRenderTarget(),msg->{});
                JournalTest.click(mc,"初见");
                age=0;stage=3;
            } else if (stage==3 && age>=12 && PhotoView.active()) {
                check(Viewer.figure(key)!=null && Viewer.clock().getInt("Time")==first,"missed first pose");
                check(Viewer.clock().getBoolean("InFrame") && PhotoSky.active(),"camera or sky");
                sky(mc);
                Screenshot.grab(mc.gameDirectory,"trail-first.png",mc.getMainRenderTarget(),msg->{});
                System.out.println("REACH-FIRST at="+first+" sky="+mc.level.getDayTime());
                PhotoView.end();
                var n=new net.minecraft.nbt.CompoundTag();
                n.putUUID("Id",film.id);n.putInt("Time",0);
                Viewer.send("seek",n);
                stage=4;age=0;
            } else if (stage==4 && age>=12) {
                check(!PhotoView.active() && mc.level.getDayTime()==noon,"return to shutter");
                sky(mc);
                Screenshot.grab(mc.gameDirectory,"trail-noon.png",mc.getMainRenderTarget(),msg->{});
                check(Viewer.figure(key)!=null && film.terrain.size()==columns,"lost subject or grew the print");
                System.out.println("REACH-PASS");
                mc.stop();stage=-1;
            }
        } catch (Throwable failure) { failure.printStackTrace();stage=99; }
    }
}
