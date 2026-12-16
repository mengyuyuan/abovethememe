package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import com.abovethememe.network.PhotoPacket;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Two falls on opposite sides of the shutter and one explosion seen from both directions. */
final class GravityTest {
    private static final Vec3 EYE=new Vec3(8.5,-60,3.5);
    private static final BlockPos SAND=new BlockPos(10,-60,11),ANVIL=new BlockPos(12,-60,10),
            GLASS=new BlockPos(5,-60,11);
    private static volatile int phase=-2;
    private static int previous,wait,first,second,blast,sounds,fuse;
    private static Cow subject;
    private static UUID glowing;
    private static Photo film;
    private static List<String> atSix;
    private static void check(boolean yes,String why) {
        if (!yes) throw new AssertionError("GRAVITY-FAIL step="+phase+" "+why);
    }
    static void sound(String id) {
        if (phase>=6 && id.equals("minecraft:entity.generic.explode") && PhotoSky.active()) sounds++;
    }

    static void tick(Minecraft mc,int tick) {
        if (tick>680 || phase>=16) {
            System.out.println(phase==16?"GRAVITY-PASS":"GRAVITY-FAIL stopped in "+phase);
            mc.stop();
            return;
        }
        int step=phase;
        if (step!=previous) { previous=step; wait=0; }
        if (step==5 && wait==10) mc.getToasts().clear();
        if (++wait==19 && step>=6) {
            try {
                inspect(mc,step);
                Screenshot.grab(mc.gameDirectory,"gravity-"+step+".png",mc.getMainRenderTarget(),msg->{});
            } catch (Throwable ex) { ex.printStackTrace();phase=99;return; }
        }
        if (wait<28) return;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            if (phase!=step) return;
            try {
                advance(server.getPlayerList().getPlayers().get(0));
                System.out.println("GRAVITY-STEP "+phase+(film==null?"":" cursor="+film.time+" end="+film.end));
                phase++;
            } catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }
    private static List<String> sprites(CompoundTag clock,int frame) {
        var parts=new ArrayList<String>();
        PhotoPlayback.sample(clock,frame,EYE.add(film.dx,0,film.dz),
                (id,d,r,c)->parts.add(id+" "+d+" "+r+" "+c));
        return parts;
    }
    private static void inspect(Minecraft mc,int step) throws ReflectiveOperationException {
        var clock=Viewer.clock();
        if (step>=14) {
            if (step==14) {
                var walls=Viewer.class.getDeclaredField("walls");
                walls.setAccessible(true);
                var wall=((Map<?,?>)walls.get(null)).get(film.id);
                check(wall!=null,"no wall packet");
                var optics=wall.getClass().getDeclaredMethod("optics");
                optics.setAccessible(true);
                clock=(CompoundTag)optics.invoke(wall);
                check(clock.getList(PhotoCues.KEY,10).stream().noneMatch(t->"Sound".equals(((CompoundTag)t).getString("Cue"))),
                        "wall received sound");
            } else check(mc.screen instanceof PhotoScreen,"missing print preview");
            check(clock.getInt("Time")==blast+6 && !clock.getBoolean("Inside") &&
                    atSix.equals(sprites(clock,blast+6)) && sounds==1,"visual mismatch or repeated sound");
            System.out.println("GRAVITY-VIEW "+step+" sprites="+atSix.size()+" sounds="+sounds);
            return;
        }
        int time=clock.getInt("Time");
        check(clock.getBoolean("Inside") && time==film.time,"missing studio clock");
        var rows=clock.getList(PhotoProps.KEY,10);
        int falling=0,lit=0;
        for (var raw:rows) {
            var row=(CompoundTag)raw;
            var here=PhotoProps.pose(rows,row,time);
            if (here==null) continue;
            if (row.getInt("Kind")==PhotoProps.FALL) {
                falling++;
                var next=PhotoProps.pose(rows,row,time+.5);
                check(next!=null && next.at().y<here.at().y && next.at().y>-60,"fall not interpolating");
                String name=row.getCompound("Falling").getString("Name");
                check(step==6?name.equals("minecraft:red_sand"):name.contains("anvil"),"wrong falling block");
            }
            if (row.getInt("Kind")==PhotoProps.FUSE) {
                lit++;
                check(row.getUUID("Object").equals(glowing),"different object");
                if (step==8) fuse=here.state();
                if (step==13) check(here.state()==fuse,"rewind restarted fuse");
                if (step==8 || step==13) check(here.state()==4,"wrong fuse "+here.state());
            }
        }
        check(falling==(step==6 || step==7?1:0) && lit==(time<blast?1:0),"wrong object count "+falling+"/"+lit);
        var parts=sprites(clock,time);
        if (step==10) atSix=parts;
        if (step==9 || step==10) check(parts.stream().anyMatch(s->s.contains("explosion_")),"no flash");
        if (step==11) check(parts.stream().anyMatch(s->s.contains("generic_")) &&
                parts.stream().noneMatch(s->s.contains("explosion_")) && parts.equals(sprites(clock,time)),"tail or pause drifted");
        if (step==12) check(parts.isEmpty(),"effect outlived its interval");
        if (step>=9) check(sounds==1,"audible blast count "+sounds);
        check(mc.level.getBlockState(film.toWorld(GLASS)).is(time<blast?Blocks.GLASS:Blocks.AIR),"client terrain");
        System.out.println("GRAVITY-FRAME "+step+" at="+time+" falling="+falling+" lit="+lit+
                " particles="+parts.size()+" sounds="+sounds);
    }
    // Measure the actual clock codec before the viewer inserts its cached skyline.
    private static void measure(PhotoPacket packet) {
        var buf=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        var deflater=new java.util.zip.Deflater();
        try {
            PhotoPacket.write(packet,buf);
            int bytes=buf.readableBytes();
            var data=new byte[bytes];
            buf.getBytes(0,data);
            deflater.setInput(data);
            deflater.finish();
            int compressed=deflater.deflate(new byte[bytes+128]);
            check(deflater.finished() && PhotoPacket.read(buf).data().equals(packet.data()),"clock codec");
            System.out.println("GRAVITY-PACKET step="+phase+" bytes="+bytes+" zlib="+compressed+
                    " rim="+packet.data().contains("Rim"));
        } finally { deflater.end(); buf.release(); }
    }
    private static void seek(ServerPlayer p,int time) {
        var request=new CompoundTag();
        request.putUUID("Id",film.id);
        request.putInt("Time",time);
        PhotoActions.request(p,"seek",request);
        check(film.time==time,"seek failed "+time);
    }
    private static void advance(ServerPlayer p) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        var room=m.studio();
        if (phase>=6 && phase<=13) {
            check(m.inside(p)==film && p.getHealth()==20,"visitor");
            for (var e:room.getAllEntities()) check(!(e instanceof PrimedTnt) && !(e instanceof FallingBlockEntity)
                    && !(e instanceof ItemEntity),"live prop in playback "+e.getType());
            check(room.getBlockState(film.toWorld(GLASS)).is(film.time<blast?Blocks.GLASS:Blocks.AIR),"server terrain");
            measure(m.sync(p,film));
        }
        switch (phase) {
            case -2 -> {
                sl.setDayTime(1000);
                for (int x=0;x<16;x++) for (int z=0;z<16;z++)
                    sl.setBlock(new BlockPos(x,-61,z),Blocks.GRASS_BLOCK.defaultBlockState(),2);
                p.connection.teleport(EYE.x,EYE.y,EYE.z,0,4);
                sl.setBlockAndUpdate(GLASS,Blocks.GLASS.defaultBlockState());
                subject=EntityType.COW.create(sl);
                subject.moveTo(8.5,-60,13,170,0);
                subject.setNoAi(true);
                subject.setInvulnerable(true);
                sl.addFreshEntity(subject);
                p.getPersistentData().putInt("OobBefore",1);
                p.getPersistentData().putInt("OobAfter",1);
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            }
            case -1 -> {
                sl.setBlockAndUpdate(SAND.above(5),Blocks.RED_SAND.defaultBlockState());
                var event=new PrimedTnt(sl,5.5,-60,10.5,null);
                event.setDeltaMovement(Vec3.ZERO);
                event.setFuse(96);
                glowing=event.getUUID();
                sl.addFreshEntity(event);
            }
            case 0 -> PhotoActions.begin(p,p.getMainHandItem(),false,null);
            case 1 -> {
                film=m.album.active.values().stream().filter(f->f.subjects.contains(subject.getUUID())).findFirst().orElseThrow();
                film.data.putString("Title","落沙与余烟");
                sl.setBlockAndUpdate(ANVIL.above(5),Blocks.ANVIL.defaultBlockState());
            }
            case 5 -> {
                List<Integer> starts=new ArrayList<>(),ends=new ArrayList<>();
                film.cues.forEach((t,rows)->rows.forEach(r->{
                    switch (r.getString("Cue")) {
                        case "Fall" -> starts.add(t);
                        case "Settle" -> ends.add(t);
                        case "Burst" -> {
                            blast=t;
                            check(r.getFloat("Radius")==4 && r.hasUUID("Object") && glowing.equals(r.getUUID("Object")),"blast source");
                        }
                    }
                }));
                System.out.println("GRAVITY-EVENTS starts="+starts+" ends="+ends+" burst="+blast);
                check(starts.size()==2 && ends.size()==2 && ends.get(0)<0 && starts.get(1)>0 && ends.get(1)<blast,"timeline");
                check(sl.getBlockState(GLASS).isAir(),"original terrain");
                first=(starts.get(0)+ends.get(0))/2;
                second=(starts.get(1)+ends.get(1))/2;
                m.seek(film,first);
                m.enter(p,film,EYE,false);
            }
            case 6 -> seek(p,second);
            case 7 -> seek(p,blast-4);
            case 8 -> seek(p,blast);
            case 9 -> seek(p,blast+6);
            case 10 -> seek(p,blast+40);
            case 11 -> seek(p,blast+63);
            case 12 -> seek(p,blast-4);
            case 13 -> {
                m.leave(p,film);
                m.seek(film,blast+6);
                p.connection.teleport(EYE.x,EYE.y,EYE.z,0,4);
                var support=new BlockPos(8,-59,5);
                sl.setBlockAndUpdate(support,Blocks.SPRUCE_PLANKS.defaultBlockState());
                var frame=new net.minecraft.world.entity.decoration.ItemFrame(sl,support.north(),net.minecraft.core.Direction.NORTH);
                frame.setItem(PhotoCatalog.paper(film.card()),false);
                check(sl.addFreshEntity(frame),"hanging photo");
            }
            case 14 -> {
                var paper=PhotoCatalog.paper(film.card());
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,paper);
                PhotoActions.open(p,paper);
            }
            case 15 -> {
                var file=m.album.export(film);
                var copy=new Photo(PhotoPort.read(file),42);
                var clock=new CompoundTag();
                copy.time=first;
                copy.props.window(copy,EYE.add(copy.dx,0,copy.dz),clock);
                check(clock.getBoolean("FuseTrail") && copy.bursts.containsKey(blast) && !copy.markers.isEmpty(),"portable timeline");
                System.out.println("GRAVITY-EXPORT "+file+" bytes="+java.nio.file.Files.size(file));
            }
        }
    }
}
