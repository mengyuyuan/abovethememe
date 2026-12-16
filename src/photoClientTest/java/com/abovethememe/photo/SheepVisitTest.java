package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;

/** The only player enters the print, leaves, and enters again. No observer holds the pasture open. */
final class SheepVisitTest {
    static final boolean enabled="1".equals(System.getenv("OOB_QA_SHEEP_VISIT"));
    private static final double X=1549.5,Z=-215.5;
    private static volatile boolean start,done;
    private static int age,initialTicks;
    private static Photo film;
    private static Sheep sheep;
    private static long first;

    static void tick(Minecraft mc,int ticks) {
        if (done || ticks>800) {
            if (!done) System.out.println("SHEEP-FAIL timeout");
            mc.stop();return;
        }
        if (ticks>15) start=true;
    }
    static void check(boolean ok,String message) {
        if (!ok) throw new AssertionError("SHEEP-FAIL "+age+" "+message);
    }
    static void server() {
        if (!start || done) return;
        try {
            var m=Photos.current;
            run(m,m.server.getPlayerList().getPlayers().get(0));
        } catch (Throwable ex) { ex.printStackTrace();done=true; }
    }
    static void run(Photos m,ServerPlayer p) throws Exception {
        var sl=m.server.overworld();
        age++;
        if (age==1) {
            p.connection.teleport(X,-60,Z-5,0,10);
            p.getPersistentData().putInt("OobBefore",1);
            p.getPersistentData().putInt("OobAfter",1);
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
        }
        if (age==38) {
            sheep=EntityType.SHEEP.create(sl);
            sheep.setPersistenceRequired();sheep.setNoAi(true);
            sheep.moveTo(X,-60,Z,-90,0);
            check(sl.addFreshEntity(sheep),"spawn");
            first=sheep.chunkPosition().toLong();
        }
        if (age==50) PhotoActions.begin(p,p.getMainHandItem(),false,null);
        if (age==75) {
            film=m.album.active.values().stream().filter(f->f.subjects.contains(sheep.getUUID())).findFirst().orElseThrow();
            check(film.terrain.size()==1,"initial footprint");
            m.enter(p,film,null,false);
            initialTicks=sheep.tickCount;
            sheep.setNoAi(false);
        }
        if (age<76) return;
        if (age<470) {
            check(sl.players().isEmpty() && m.inside(p)==film,"no sole visitor");
            check(sl.getEntity(sheep.getUUID())==sheep,"sheep unloaded");
            if (age%10==0 || sheep.getNavigation().isDone())
                sheep.getNavigation().moveTo(sheep.getX()+8,-60,Z,1.2);
            if (age%80==0) System.out.println("SHEEP-MOVE "+age+" x="+sheep.getX()+" ticks="+sheep.tickCount+" chunks="+film.terrain.size());
        }
        if (age==470) {
            check(sheep.tickCount-initialTicks>360 && sheep.getX()>X+19,"stalled");
            check(film.terrain.size()>=3 && film.terrain.containsKey(first),"no extension");
            m.leave(p,film);
        }
        if (age==490) {
            m.enter(p,film,null,false);
            check(m.inside(p)==film,"re-entry");
        }
        if (age==522) {
            check(sl.getEntity(sheep.getUUID())==sheep,"lost on second visit");
            var file=m.album.export(film);
            var copy=new Photo(PhotoPort.read(file),53);
            var points=copy.data.getList("AnimalTracks",10).getCompound(0).getIntArray("Points");
            int last=-1;
            for (int i=0;i<points.length;i+=5) if (points[i]>=0) {
                check(points[i+4]>=0 && points[i]-last<=4,"gap at "+points[i]);
                var pos=BlockPos.containing(points[i+1]/64.,points[i+2]/64.,points[i+3]/64.);
                check(copy.terrain.containsKey(ChunkPos.asLong(pos)),"missing "+pos);
                last=points[i];
            }
            check(last>=copy.end-4,"truncated");
            System.out.println("SHEEP-REPLAY chunks="+copy.terrain.size()+" last="+last+" end="+copy.end);
            m.leave(p,film);
            p.connection.teleport(8.5,-60,8.5,0,0);
        }
        if (age==594) {
            check(sl.getEntity(sheep.getUUID())==null,"left ticket behind");
            System.out.println("SHEEP-PASS");done=true;
        }
    }
}
