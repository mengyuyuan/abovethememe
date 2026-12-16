package com.abovethememe.photo;

import java.nio.file.Files;
import java.util.*;
import com.abovethememe.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;

/** OOB_QA_TRAIL=1. A fresh flat overworld, a real navigation path and ordinary player tickets.
 * Only the visitor moves by command. No fake actor samples, chunk tickets or photo edits. */
final class TrailTest {
    static final boolean enabled="1".equals(System.getenv("OOB_QA_TRAIL"));
    private static final boolean valley=ValleyTest.enabled;
    private static final int floor=valley?ValleyTest.Y:-60;
    private static final String save="PhotoTrail-"+System.currentTimeMillis();
    private static final double X=2056.5,Z=1032.5;
    private static final NavigableMap<Long,Vec3> actual=new TreeMap<>();
    private static final Set<Long> cells=new HashSet<>(),marked=new HashSet<>();
    private static final List<Long> cost=new ArrayList<>(),frames=new ArrayList<>();
    private static long previous;
    private static final Set<Long> shown=new HashSet<>(),ground=new HashSet<>();
    private static volatile int stage;
    private static int age,delay,wait,first,last,from,to,missing,back,pauses,far=-2000,peak;
    private static long taken;
    private static Vec3 parked;
    private static UUID key,id;
    private static Photo film;
    private static String error;
    private static void check(boolean ok,String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static void fail(Throwable ex) {
        ex.printStackTrace();
        System.out.println("TRAIL-FAIL stage="+stage+" age="+age+" "+ex);
        stage=9;
    }
    static void frame() {
        if (stage!=7) return;
        long now=System.nanoTime();
        if (previous!=0) frames.add(now-previous);
        previous=now;
    }
    static void client(Minecraft mc) {
        try {
            if (++wait>6500) throw new AssertionError("timeout "+mc.screen);
            if (stage==9) { mc.stop();return; }
            if (stage==0) {
                if (mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
                if (!(mc.screen instanceof TitleScreen)) return;
                stage=1;
                mc.options.pauseOnLostFocus=false;
                if ("1".equals(System.getenv("OOB_QA_BACKGROUND"))) org.lwjgl.glfw.GLFW.glfwHideWindow(mc.getWindow().getWindow());
                var settings=new LevelSettings(save,GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel(save,settings,new WorldOptions(4,false,false),
                        r -> r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(valley?WorldPresets.NORMAL:WorldPresets.FLAT).createWorldDimensions());
                return;
            }
            if (stage==3) {
                stage=4;
                mc.level.disconnect();
                mc.clearLevel(new TitleScreen());
                return;
            }
            if (stage==4) {
                if (mc.screen instanceof TitleScreen && mc.getSingleplayerServer()==null && ++delay>=20) {
                    stage=5;
                    mc.createWorldOpenFlows().loadLevel(mc.screen,save);
                }
                return;
            }
            if (stage==5 && (mc.screen instanceof ConfirmScreen || mc.screen instanceof BackupConfirmScreen)) {
                for (var child:mc.screen.children()) if (child instanceof net.minecraft.client.gui.components.Button button && button.active) {
                    button.onPress();break;
                }
                return;
            }
            if (mc.player==null || mc.level==null || mc.screen!=null) return;
            if ((stage==1 || stage==5) && mc.player.tickCount>45) { age=0;stage++; }
            if (stage==7) inspect(mc);
            if (stage==8) {
                System.out.println("TRAIL-VIEW shown="+shown.size()+" ground="+ground.size()+" missing="+missing+
                        " visibleInGap="+pauses+" restored="+back+" peakLoaded="+peak);
                System.out.println("TRAIL-FRAMES "+stats(frames)+" over50ms="+frames.stream().filter(t->t>50_000_000).count());
                check(shown.containsAll(cells) && ground.containsAll(cells),"incomplete view of "+cells.size()+" chunks");
                check(missing==0 && pauses==0 && back>0 && !Viewer.lost(),"unexpected break in playback");
                if (valley) ValleyTest.finish();
                check(error==null,error);
                System.out.println("TRAIL-PASS "+save);
                stage=9;
            }
        } catch (Throwable ex) { fail(ex); }
    }
    static void server() {
        if (stage!=2 && stage!=6 && stage!=7) return;
        try {
            var m=Photos.current;
            var p=m.server.getPlayerList().getPlayers().get(0);
            if (stage==2) walk(m,p,m.server.overworld());
            else replay(m,p);
        } catch (Throwable ex) { fail(ex); }
    }
    static BlockPos marker(long cell) {
        var c=new ChunkPos(cell);
        return new BlockPos(c.getMinBlockX()+8,floor,c.getMinBlockZ()+11);
    }
    private static void walk(Photos m,ServerPlayer p,ServerLevel sl) throws Exception {
        age++;
        if (age==1) {
            sl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,m.server);
            sl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,m.server);
            sl.setDayTime(2500);
            if (valley) {
                ValleyTest.deck(sl,8);
                p.connection.teleport(X-3,floor,Z,-90,0);
            } else p.connection.teleport(X,floor,Z-4,0,14);
            p.getPersistentData().putInt("OobBefore",1);
            p.getPersistentData().putInt("OobAfter",valley?2:1);
        }
        if (valley && age>8) ValleyTest.deck(sl,age);
        int begin=valley?560:50;
        if (age<begin) return;
        if (age==begin) {
            var pig=EntityType.PIG.create(sl);
            pig.moveTo(X,floor,Z,-90,0);
            pig.setPersistenceRequired();
            check(sl.addFreshEntity(pig),"spawn");
            key=pig.getUUID();
            m.history.timing=n->cost.add(n);
        }
        var pig=(Pig)sl.getEntity(key);
        if (film!=null) {
            ShutterTiming.checkWrite(film);
            check(film.loaded.isEmpty(),"sleeping photo loaded terrain");
            check(film.end==sl.getGameTime()-taken,"time drift "+film.end);
        }
        if (age%200==0) System.out.println("TRAIL-WALK age="+age+" cells="+cells.size()+" x="+
                (pig==null?"absent":pig.getX())+" photo="+(film==null?"-":film.terrain.size()));
        if (pig==null) {
            check(parked!=null,"vanished with player nearby");
            if (from==0) from=film.end;
            var c=new ChunkPos(BlockPos.containing(parked));
            if (valley && to==0) ValleyTest.west(p,film.end);
            if (film.end-from>=32 && (!valley || film.end>=180) && sl.getChunkSource().getChunkNow(c.x,c.z)==null && to==0) {
                System.out.println("TRAIL-UNLOADED tick="+film.end+" cell="+c);
                p.connection.teleport(parked.x,floor,parked.z-(valley?0:4),0,14);
                to=-1;
            }
            check(film.end-from<220,"did not unload and return");
            return;
        }
        actual.put(sl.getGameTime(),pig.position());
        if (cells.add(pig.chunkPosition().toLong()) && valley) ValleyTest.measure(sl,pig);
        if (valley && film!=null && to==0) parked=pig.position();
        if (parked!=null && to<=0) {
            if (to==0 && !valley) return;
            if (to<0) {
                to=film.end;
                pig.setNoAi(false);
                System.out.println("TRAIL-RETURN id="+key+" gap=["+from+","+to+")");
            }
        }
        if (!valley) for (int dx=0;dx<=1;dx++) {
            long k=ChunkPos.asLong(pig.chunkPosition().x+dx,pig.chunkPosition().z);
            if (marked.add(k)) {
                sl.setBlockAndUpdate(marker(k),Blocks.GOLD_BLOCK.defaultBlockState());
                sl.setBlockAndUpdate(marker(k).above(),Blocks.LAPIS_BLOCK.defaultBlockState());
            }
        }
        double distance=pig.getX()-X;
        // Deliberately edit the start after crossing the boundary. A stale hit here would
        // erase the diamond block. Only the targeted shutter check adds this extra marker.
        if ("1".equals(System.getenv("OOB_QA_TRAIL_SHUTTER_ONLY")) && distance>=32 && distance<33)
            sl.setBlockAndUpdate(marker(ChunkPos.asLong(128,64)).above(2),Blocks.DIAMOND_BLOCK.defaultBlockState());
        if (valley) ValleyTest.follow(p,pig,age,film,to>0);
        else if (age%4==0) p.connection.teleport(pig.getX(),floor,pig.getZ()-4,0,14);
        if (distance>=256 && film==null) {
            long cold=cells.stream().map(ChunkPos::new).filter(c->sl.getChunkSource().getChunkNow(c.x,c.z)==null).count();
            taken=sl.getGameTime();
            int before=m.history.footprints.hits;
            var lens=valley?ValleyTest.timer(p,pig):new PhotoLens(new Vec3(pig.getX(),p.getEyeY(),pig.getZ()-4),0,14,.13,1);
            var timer=new ShutterTiming(m.history);
            long start=System.nanoTime();
            m.shoot(p,new ItemStack(ModItems.MEMORY_CAMERA.get()),valley,null,null,lens);
            long elapsed=System.nanoTime()-start;
            timer.finish(m.history);
            int hits=m.history.footprints.hits-before;
            film=m.album.active.values().stream().filter(f->f.subjects.contains(key)).findFirst().orElseThrow();
            id=film.id;
            System.out.println("TRAIL-SHOT cells="+cells.size()+" unloaded="+cold+" captured="+film.terrain.size()+
                    " elapsedMs="+elapsed/1e6+" before="+film.before()+" hits="+hits+" id="+key);
            // Grass under a new marker may turn to dirt after the pig leaves, invalidating that
            // copy. A full read on a miss is correct. Verify every block on both paths below.
            if (!valley && hits==0) error="no cold columns reused";
            check(cold>0 && film.subjects.size()==(valley?2:1) && (!valley || film.subjects.contains(p.getUUID())),"cold column test setup");
            if ("1".equals(System.getenv("OOB_QA_TRAIL_PROFILE"))) {
                check(film.terrain.keySet().equals(cells),"incomplete route");
                System.out.println("TRAIL-PROFILE-PASS history="+stats(cost));
                stage=9;
                return;
            }
            if ("1".equals(System.getenv("OOB_QA_TRAIL_SHUTTER_ONLY"))) {
                // Force a separate full read only AFTER measuring the shutter, as a reference.
                check(hits<cold,"edited start was never invalidated");
                for (long cell:cells) {
                    var c=new ChunkPos(cell);
                    var col=film.terrain.get(cell);
                    var expected=new CompoundTag();
                    Scene.terrain(expected,sl.getChunk(c.x,c.z),film.center.getY());
                    for (String k:expected.getAllKeys())
                        check(expected.get(k).equals(col.get(k)),"stale "+k+" at "+c);
                }
                check(error==null,error);
                System.out.println("TRAIL-SHUTTER-PASS verified="+cells.size()+" history="+stats(cost));
                stage=9;
                return;
            }
        }
        if (!valley && distance>=352 && parked==null) {
            pig.getNavigation().stop();
            pig.setNoAi(true);
            parked=pig.position();
            p.connection.teleport(8.5,-60,8.5,0,0);
            return;
        }
        if (distance>=512) {
            check(to>from && cells.size()>=33,"route did not span 33 chunks");
            pig.setNoAi(true);
            m.history.timing=null;
            ShutterTiming.report();
            last=film.end;
            first=(int)(actual.firstKey()-taken);
            var file=m.album.export(film);
            System.out.println("TRAIL-FILE "+file+" bytes="+Files.size(file)+" span="+first+".."+last+
                    " route="+distance+" history="+stats(cost));
            verify(new Photo(PhotoPort.read(file),31),"export");
            film=null;
            stage=3;
            return;
        }
        if (age%12==2 || pig.getNavigation().isDone())
            pig.getNavigation().moveTo(pig.getX()+10,floor,Z,1.45);
        check(age<begin+2600 && (film==null || film.end<film.after()),"navigation stalled or ran out of time");
    }
    private static String stats(List<Long> list) {
        var a=list.stream().mapToLong(Long::longValue).sorted().toArray();
        if (a.length==0) return "none";
        return "n="+a.length+" p95/p99/max(ms)="+a[a.length*95/100]/1e6+"/"+a[a.length*99/100]/1e6+"/"+a[a.length-1]/1e6;
    }
    private static void verify(Photo f,String label) {
        f.commit();
        if (valley) ValleyTest.verify(f,label,last);
        var row=f.list("AnimalTracks").stream().map(t->(CompoundTag)t)
                .filter(r->key.equals(r.getUUID("Key"))).findFirst().orElseThrow();
        int[] a=row.getIntArray("Points");
        int n=0,errors=0,gaps=0,maxStep=0,prev=first,miss=0;
        double worst=0;
        for (int i=0;i<a.length;i+=5) {
            int tick=a[i];
            if (tick>last) break;
            var point=actual.get(taken+tick);
            if (a[i+4]<0) { gaps++;if (point!=null) errors++;prev=to;continue; }
            if (point==null) { errors++;continue; }
            worst=Math.max(worst,point.distanceTo(new Vec3(a[i+1]/64.,a[i+2]/64.,a[i+3]/64.)));
            maxStep=Math.max(maxStep,tick-prev);prev=tick;n++;
        }
        maxStep=Math.max(maxStep,last-prev);
        var copy=new Photo(f.data.copy(),33);
        for (int t=first+4;t<=last;t++) {
            copy.time=t;
            var poses=FrameHistory.poses(copy);
            var actor=poses.stream().map(v->(CompoundTag)v).filter(v->key.equals(v.getUUID("Key"))).toList();
            boolean hidden=t>=from && t<to;
            if (actor.size()!=(hidden?0:1)) miss++;
            if (!actor.isEmpty() && t<from) {
                var ahead=actor.get(0).getList("Ahead",10);
                if (!ahead.isEmpty() && ahead.getCompound(ahead.size()-1).getInt("T")>=to) errors++;
            }
        }
        System.out.println("TRAIL-VERIFY "+label+" chunks="+f.terrain.size()+" samples="+n+" maxError="+worst+
                " wrong="+errors+" gaps="+gaps+" maxStep="+maxStep+" absentMismatch="+miss+" end="+f.end);
        if (errors!=0 || gaps!=1 || worst>.014 || maxStep>4 || miss!=0 || !f.terrain.keySet().equals(cells))
            error="mismatch in "+label;
    }
    private static void replay(Photos m,ServerPlayer p) {
        if (++age==1) {
            film=m.album.get(id);
            check(film!=null && film.end>=last,"missing save");
            verify(film,"reload");
            m.seek(film,first+5);
            m.enter(p,film,null,false);
            check(m.inside(p)==film,"could not enter");
        }
        if (age==32) {
            var packet=new CompoundTag();
            packet.putUUID("Subject",key);
            film.focus.request(m,film,p,"focus",packet);
        }
        if (age==78) {
            film.speed=4;
            film.playing=true;
            stage=7;
        }
        if (stage!=7) return;
        peak=Math.max(peak,film.loaded.size());
        if (film.time>=last) stage=8;
        check(age<last-first+190,"playback stopped at "+film.time);
    }
    private static void inspect(Minecraft mc) {
        int t=Viewer.clock().getInt("Time");
        var pig=Viewer.figure(key);
        if (t>=from+3 && t<to-3) {
            if (pig!=null) pauses++;
            return;
        }
        if (t>=from-3 && t<to+3) return;
        if (pig==null || !PhotoView.detached() || !key.equals(PhotoView.subject)) { missing++;return; }
        if (t>to) back++;
        long k=new ChunkPos(film.toSource(pig.blockPosition())).toLong();
        if (valley) ValleyTest.inspect(k,film,Viewer.clock());
        var pos=film.toWorld(marker(k));
        if (mc.level.getBlockState(pos).is(Blocks.GOLD_BLOCK) && mc.level.getBlockState(pos.above()).is(Blocks.LAPIS_BLOCK))
            ground.add(k);
        if (shown.add(k)) System.out.println("TRAIL-CELL "+new ChunkPos(k)+" at="+t+" ground="+ground.contains(k));
        if (t>=far && shown.size()>=1 && ground.contains(k)) {
            int index=shown.size();
            if (index==1 || index==17 || index==33) {
                Screenshot.grab(mc.gameDirectory,"trail-"+index+".png",mc.getMainRenderTarget(),msg->{});
                far=t+32;
            }
        }
    }
}
