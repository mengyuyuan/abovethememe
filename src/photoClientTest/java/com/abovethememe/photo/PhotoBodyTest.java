package com.abovethememe.photo;

import com.abovethememe.client.slice.PhotoDouble;
import com.abovethememe.core.conceptknife.LivingGate;
import com.abovethememe.core.conceptknife.PhotoFormsGameTest;
import com.abovethememe.registry.ModItems;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class PhotoBodyTest {
    private static volatile int phase;
    private static int prev,age;
    private static Photo film;
    private static UUID id;
    private static final int[] forms={0,-1,-2,3,4,1};
    private static final int[] replay={-1,1,0,-2,3,4,1};
    private static final Map<Integer,Integer> times=new HashMap<>();

    private static void check(boolean ok,String why) {
        if (!ok) throw new AssertionError("BODY-FAIL "+phase+" "+why);
    }
    private static void next(String name) {
        System.out.println("BODY-STEP "+phase+" "+name);
        phase++;
    }
    private static int form(CompoundTag tag) { return tag.getInt("GateView")-tag.getInt("FluidView"); }

    static void tick(Minecraft mc,int ticks) {
        if (ticks>680 || phase>=17) {
            if (phase!=17) System.out.println("BODY-FAIL "+phase);
            mc.stop();
            return;
        }
        if (prev!=phase) { prev=phase;age=0; }
        int t=++age,step=phase;
        if (t==18 && step>=8 && step<=15) {
            try {
                var field=Viewer.class.getDeclaredField("ghosts");
                field.setAccessible(true);
                var ghost=(PhotoDouble)((Map<?,?>)field.get(null)).get(id);
                int expected=step==15?-1:replay[step-8];
                check(ghost!=null && ghost.shaped()==(expected!=0),"missing form "+expected);
                check(mc.level.getEntity(ghost.getId())==null && ghost!=mc.level.getPlayerByUUID(id),"registered ghost");
                check((mc.level.dimension()==Photos.STUDIO)==(step!=15),"dimension");
                Screenshot.grab(mc.gameDirectory,"body-"+step+".png",mc.getMainRenderTarget(),s->{});
                System.out.println("BODY-CLIENT "+step+" kind="+expected+" size="+ghost.pictureWidth()+"x"+ghost.pictureHeight());
            } catch (Throwable ex) { ex.printStackTrace();phase=99;return; }
        }
        if (t!=26) return;
        if (step==15 && mc.screen!=null) mc.setScreen(null);
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            try { run(server.getPlayerList().getPlayers().get(0)); }
            catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }

    private static void run(ServerPlayer p) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        if (phase==0) {
            id=p.getUUID();
            p.getInventory().clearContent();
            p.getInventory().setItem(5,new ItemStack(Items.DIAMOND,3));
            p.getPersistentData().putInt("OobBefore",1);
            p.getPersistentData().putInt("OobAfter",0);
            sl.setDayTime(1000);
            for (int x=0;x<16;x++) for (int z=0;z<16;z++)
                sl.setBlock(new BlockPos(x,-61,z),Blocks.SMOOTH_STONE.defaultBlockState(),2);
            p.connection.teleport(8.5,-60,11.5,180,0);
        }
        if (phase<forms.length) {
            PhotoFormsGameTest.change(p,forms[phase]);
            next("form "+forms[phase]);
        } else if (phase==6) {
            check(LivingGate.visibleKind(p)==1,"no gate");
            var lens=new PhotoLens(new Vec3(8.5,-58.38,6.5),0,8,.7,16./9);
            for (int x=7;x<=9;x++) for (int y=-60;y<=-59;y++)
                sl.setBlock(new BlockPos(x,y,10),Blocks.STONE.defaultBlockState(),2);
            check(lens.sees(sl,p),"exposed top of tall portal missed");
            for (int x=7;x<=9;x++) sl.setBlock(new BlockPos(x,-58,10),Blocks.STONE.defaultBlockState(),2);
            check(!lens.sees(sl,p),"saw a portal through a solid wall");
            for (int x=7;x<=9;x++) for (int y=-60;y<=-58;y++)
                sl.setBlock(new BlockPos(x,y,10),Blocks.AIR.defaultBlockState(),2);
            m.shoot(p,new ItemStack(ModItems.MEMORY_CAMERA.get()),true,null,null,lens);
            check(m.inside(p)==null && p.level()==sl,"shutter changed dimensions");
            film=m.album.active.values().stream().filter(f->f.subjects.contains(id) &&
                    f.data.getLong("Taken")==m.now()).findFirst().orElseThrow();
            check(film!=null && film.subjects.contains(id) && LivingGate.visibleKind(p)==1,"capture");
            PhotoPortrait.print(film,m.studio());
            check(form(film.list("Portrait").getCompound(0))==1,"portrait");
            for (var entry:film.frames.entrySet()) for (var row:entry.getValue()) {
                if (!row.getUUID("Key").equals(id) || entry.getKey()>=-2) continue;
                if (form(row)==-1) check(row.getInt("FluidTint")==0x20b5a0,"tint");
                times.put(form(row),entry.getKey());
            }
            for (int kind:forms) check(times.containsKey(kind),"frames "+times);
            m.enter(p,film,null,false);
            p.connection.teleport(film.dx+8.5,-60,film.dz+6.5,0,8);
            next("captured "+times);
        } else if (phase<=13) {
            int kind=replay[phase-7];
            check(m.inside(p)==film && LivingGate.visibleKind(p)==1,"changed real gate");
            m.seek(film,times.get(kind));
            check(form(FrameHistory.poses(film).getCompound(0))==kind,"seek");
            m.sync(p,film);
            next("seek "+kind);
        } else if (phase==14) {
            m.leave(p,film);
            check(m.inside(p)==null && LivingGate.visibleKind(p)==1 && id.equals(p.getUUID()) &&
                    p.getInventory().getItem(5).getCount()==3,"home");
            PhotoFormsGameTest.change(p,0);
            var paper=PhotoCatalog.paper(film.card());
            p.getInventory().setItem(0,paper);
            m.seek(film,times.get(-1));
            PhotoActions.open(p,paper);
            next("preview");
        } else if (phase==15) {
            var copy=new Photo(PhotoPort.read(m.album.export(film)),55);
            for (int kind:forms) {
                copy.time=times.get(kind);
                check(form(FrameHistory.poses(copy).getCompound(0))==kind,"export");
            }
            check(form(copy.list("Portrait").getCompound(0))==1,"exported portrait");
            next("export");
        } else next("BODY-PASS player, dyed water, lava, three portals, identity, rewind and export");
    }
}
