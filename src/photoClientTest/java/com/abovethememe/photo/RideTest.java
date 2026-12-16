package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.vehicle.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Interactive fixture in an isolated save. OOB_QA_RIDE=1 with -PphotoClientTest -PvanillaOnly. */
final class RideTest {
    private static volatile int phase=-2;
    private static int previous,wait,turn,leave;
    private static Boat boat;
    private static Minecart cart;
    private static Horse horse;
    private static Mob pig,bird,sheep;
    private static Photo film;
    private static UUID who;
    private static void check(boolean valid,String why) {
        if (!valid) throw new AssertionError("RIDE-FAIL "+phase+" "+why);
    }
    static void tick(Minecraft mc,int tick) {
        if (tick>520 || phase>=9) {
            System.out.println(phase==9?"RIDE-PASS":"RIDE-FAIL stopped in "+phase);
            mc.stop();
            return;
        }
        int step=phase;
        if (step!=previous) { previous=step;wait=0; }
        int time=++wait;
        if (time==14) mc.getToasts().clear();
        if (time==22 && (step==4 || step==5 || step==7 || step==8)) {
            try {
                inspect(step);
                Screenshot.grab(mc.gameDirectory,"ride-"+step+".png",mc.getMainRenderTarget(),msg->{});
            } catch (Throwable ex) { ex.printStackTrace();phase=99;return; }
        }
        var server=mc.getSingleplayerServer();
        if (step==2 && time<=32) server.execute(()->{
            double u=time/32.;
            boat.moveTo(14.5+u*3,-60.4,10.5+.55*Math.sin(Math.PI*u),-55-70*(float)u,0);
            boat.setDeltaMovement(Vec3.ZERO);
            cart.setDeltaMovement(0,0,.035);
        });
        if (time!=36) return;
        server.execute(()->{
            if (phase!=step) return;
            try {
                advance(server.getPlayerList().getPlayers().get(0));
                System.out.println("RIDE-STEP "+phase+(film==null?"":" time="+film.time+" markers="+film.markers));
                phase++;
            } catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }
    private static void inspect(int step) {
        var packet=Viewer.clock();
        int t=packet.getInt("Time");
        boolean mounted=step!=5;
        var rides=packet.getList("Props",10);
        int seats=0,models=0;
        Set<UUID> actors=new HashSet<>();
        for (var raw:rides) {
            var row=(CompoundTag)raw;
            if (row.getInt("Kind")<PhotoRide.BOAT) continue;
            var pose=PhotoProps.pose(rides,row,t);
            if (pose==null) continue;
            models++;
            for (var seat:PhotoRide.read(row).seats()) {
                check(actors.add(seat.actor()),"double passenger");
                var actor=Viewer.figure(seat.actor());
                check(actor!=null,"missing passenger "+seat.actor());
                var pos=AvatarPlayer.position(actor,t,false);
                check(actor.getVehicle()!=null && actor.getVehicle().getPassengers().isEmpty(),"real mount or no sit");
                check(pos.distanceToSqr(PhotoRide.Seat.world(pose,seat.local()))<1e-6,"seat drift");
                seats++;
            }
        }
        if (mounted) {
            check(actors.contains(who) && actors.contains(pig.getUUID()) && actors.contains(bird.getUUID()) &&
                    actors.contains(sheep.getUUID()) && seats==4 && models==3,"missing riders or vehicle "+seats+"/"+models);
            check(Viewer.figure(horse.getUUID()) instanceof Horse,"no horse actor");
            var a=Viewer.figure(pig.getUUID());
            var at=AvatarPlayer.position(a,t,false);
            AvatarPlayer.position(a,t+1.5,false);
            check(AvatarPlayer.position(a,t,false).distanceToSqr(at)<1e-9,"reverse position");
        } else {
            check(seats==0,"old seats after dismount");
            for (var id:List.of(who,pig.getUUID(),bird.getUUID(),sheep.getUUID())) {
                var a=Viewer.figure(id);
                check(a!=null,"lost passenger");
                AvatarPlayer.position(a,t,false);
                check(!a.isPassenger(),"stuck in seat");
            }
        }
        System.out.println("RIDE-CLIENT step="+step+" t="+t+" seats="+seats+" vehicles="+models+" inside="+packet.getBoolean("Inside"));
    }
    private static int event(String kind) {
        for (var entry:film.cues.entrySet()) for (var row:entry.getValue())
            if (kind.equals(row.getString("Cue"))) return entry.getKey();
        throw new AssertionError("Missing "+kind);
    }
    private static <T extends Mob> T spawn(ServerLevel sl,EntityType<T> kind,double x,double z) {
        var mob=kind.create(sl);
        mob.moveTo(x,-60,z,175,0);
        mob.yBodyRot=175; mob.setYHeadRot(175); mob.setNoAi(true);
        sl.addFreshEntity(mob);
        return mob;
    }
    private static void advance(ServerPlayer p) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        var packet=new CompoundTag();
        if (film!=null) packet.putUUID("Id",film.id);
        switch (phase) {
            case -2 -> {
                who=p.getUUID();
                sl.setDayTime(1000);
                for (int x=6;x<25;x++) for (int z=3;z<16;z++) {
                    boolean pond=x>=13 && x<=18 && z>=9 && z<=12;
                    sl.setBlock(new BlockPos(x,-61,z),(pond?Blocks.WATER:Blocks.GRASS_BLOCK).defaultBlockState(),2);
                    if (x==20 && z>=7) sl.setBlock(new BlockPos(x,-60,z),Blocks.RAIL.defaultBlockState(),2);
                    if (z==14) sl.setBlock(new BlockPos(x,-60,z),(x%3==0?Blocks.OAK_LOG:Blocks.OAK_FENCE).defaultBlockState(),3);
                    if (z==13 && x%3==0) sl.setBlock(new BlockPos(x,-60,z),Blocks.POPPY.defaultBlockState(),2);
                }
                p.connection.teleport(15.9,-60,4.6,0,7);
                boat=new Boat(sl,14.5,-60.4,10.5);
                boat.setVariant(Boat.Type.CHERRY); boat.setYRot(-55);
                sl.addFreshEntity(boat);
                cart=new Minecart(sl,20.5,-59.94,9.6);
                sl.addFreshEntity(cart);
                horse=spawn(sl,EntityType.HORSE,11.6,10.7);
                horse.setTamed(true);
                horse.setVariant(net.minecraft.world.entity.animal.horse.Variant.CHESTNUT);
                pig=spawn(sl,EntityType.PIG,14,8);
                bird=spawn(sl,EntityType.CHICKEN,15,8);
                sheep=spawn(sl,EntityType.SHEEP,19.2,9.3);
                p.getPersistentData().putInt("OobBefore",1);
                p.getPersistentData().putInt("OobAfter",1);
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            }
            case -1 -> {
                check(pig.startRiding(boat,true) && bird.startRiding(boat,true) && sheep.startRiding(cart,true),"mount");
            }
            case 0 -> PhotoActions.begin(p,p.getMainHandItem(),false,null);
            case 1 -> {
                film=m.album.active.values().stream().filter(f->f.subjects.contains(pig.getUUID())).findFirst().orElseThrow();
                film.data.putString("Title","同船过界");
                check(film.subjects.containsAll(List.of(horse.getUUID(),bird.getUUID(),sheep.getUUID())),"shutter subjects");
                check(pig.getVehicle()==boat && bird.getVehicle()==boat && sheep.getVehicle()==cart,"shutter altered ride");
                check(event("MountBoat")<0 && event("MountCart")<0,"pre-roll");
                p.getInventory().selected=4;
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(4));
                p.connection.teleport(11.6,-60,10.7,200,0);
                check(p.startRiding(horse,true),"mount horse");
            }
            case 2 -> {
                turn=event("MountHorse")+16;
                check(p.getVehicle()==horse && boat.getPassengers().size()==2,"ride ended early");
                boat.ejectPassengers(); cart.ejectPassengers(); p.stopRiding();
                p.connection.teleport(15.9,-60,4.6,0,7);
                pig.moveTo(14,-60,8.4,175,0);
                bird.moveTo(15,-60,8.4,175,0);
                sheep.moveTo(19.2,-60,9,175,0);
            }
            case 3 -> {
                leave=Math.max(Math.max(event("LeaveCart"),event("LeaveBoat")),event("LeaveHorse"));
                check(leave>turn,"order of cues");
                m.seek(film,turn);
                m.enter(p,film,new Vec3(15.9,-60,4.6),false);
            }
            case 4 -> {
                check(m.inside(p)==film && p.getVehicle()==null,"visitor was mounted");
                check(film.residents.values().stream().filter(e->e instanceof Boat || e instanceof Minecart).count()==2,
                        "duplicate or lost live vehicles");
                m.seek(film,leave+4);
            }
            case 5 -> {
                packet.putInt("Speed",-4);
                PhotoActions.request(p,"speed",packet);
            }
            case 6 -> {
                check(film.time<leave,"reverse did not run");
                packet.putInt("Time",turn);
                PhotoActions.request(p,"seek",packet);
            }
            case 7 -> {
                m.leave(p,film);
                var paper=PhotoCatalog.paper(film.card());
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,paper);
                PhotoActions.open(p,paper);
            }
            case 8 -> {
                m.seek(film,0);
                var file=m.album.export(film);
                var read=new Photo(PhotoPort.read(file),27);
                read.time=turn;
                var window=new CompoundTag();
                read.props.window(read,PhotoLens.from(read).eye(),window);
                var wire=new java.io.ByteArrayOutputStream();
                NbtIo.write(window,new java.io.DataOutputStream(wire));
                check(read.markers.equals(film.markers),"portable markers");
                var rows=window.getList("Props",10);
                int n=0;
                for (var raw:rows) {
                    var row=(CompoundTag)raw;
                    if (row.getInt("Kind")>=PhotoRide.BOAT && PhotoProps.pose(rows,row,turn)!=null)
                        n+=PhotoRide.read(row).seats().size();
                }
                check(n==4,"export lost seats");
                System.out.println("RIDE-FILE "+file+" turn="+turn+" exit="+leave+" window-nbt="+wire.size()
                        +" bytes="+java.nio.file.Files.size(file)+" pages="+read.list("Props").size());
            }
        }
    }
}
