package com.abovethememe.photo;

import java.util.*;
import com.abovethememe.config.ServerConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** Main-thread only. Local ring of anonymous geometry, shared by all exposures.
 * Nothing is uploaded until the photographer exposes that particular subject. */
public final class FilmObserver {
    private static final Minecraft mc=Minecraft.getInstance();
    private static final int LIMIT=12<<20;
    private record Frame(UUID id,long tick,int layout,int materials,byte[] xyz) {}
    private static final Deque<Frame> order=new ArrayDeque<>();
    private static final Map<UUID,NavigableMap<Long,Frame>> history=new HashMap<>();
    private static final class Visible {
        int id;
        long last,next;
    }
    private static final Map<UUID,Visible> seen=new LinkedHashMap<>();
    private static final Deque<Feed> feeds=new ArrayDeque<>();
    private static Level world;
    private static long tick=Long.MIN_VALUE;
    private static int used;
    static long workNanos,uploaded;
    static int residentBytes() { return used; }

    static void clear() {
        seen.clear();history.clear();order.clear();feeds.clear();
        used=0;world=null;tick=Long.MIN_VALUE;workNanos=uploaded=0;
    }
    public static void visible(Entity e) {
        if (mc.player==null || mc.level!=world || world==null || world.dimension()!=Level.OVERWORLD ||
                e.level()!=world || !FilmObjects.foreign(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType())) ||
                e.isInvisible() || mc.player.distanceToSqr(e)>48*48 || world.getEntity(e.getId())!=e) return;
        if (!(e instanceof LivingEntity) && !FilmObjects.extra(e)) return;
        var entry=seen.computeIfAbsent(e.getUUID(),k->new Visible());
        entry.last=world.getGameTime();
        entry.id=e.getId();
    }
    static void tick() {
        if (mc.level!=world || world!=null && world.getGameTime()<tick) {
            clear();world=mc.level;
        }
        if (mc.player==null || world==null || world.dimension()!=Level.OVERWORLD || mc.isPaused()) return;
        long now=world.getGameTime();
        if (now==tick) return;
        tick=now;
        if (seen.isEmpty() && order.isEmpty() && feeds.isEmpty()) return;
        long started=System.nanoTime();
        if (!seen.isEmpty()) {
            long until=started+1_500_000;
            int budget=4;
            var rotate=new ArrayList<UUID>();
            var it=seen.entrySet().iterator();
            while (it.hasNext()) {
                var entry=it.next();
                var id=entry.getKey();
                var target=entry.getValue();
                if (now-target.last>FilmPose.STEP) { it.remove();continue; }
                if (target.next>now) continue;
                var mob=world.getEntity(target.id);
                if (mob==null || !id.equals(mob.getUUID()) || mob.isInvisible()) continue;
                boolean saved=false;
                try {
                    var sample=FilmCapture.sample(mob);
                    if (sample!=null) {
                        var points=FilmPose.pack(FilmPose.xyz(sample.mesh()),null);
                        if (points!=null) {
                            var frame=new Frame(id,now,FilmPose.layout(sample.mesh()),sample.textures().hashCode(),points);
                            history.computeIfAbsent(id,k->new TreeMap<>()).put(now,frame);
                            order.addLast(frame);
                            used+=points.length+160;
                            saved=true;
                        }
                    }
                } catch (RuntimeException | LinkageError unsupported) { /* retry private renderers infrequently */ }
                target.next=now+(saved?FilmPose.STEP:100);
                rotate.add(id);
                if (--budget==0 || System.nanoTime()>=until) break;
            }
            for (var id:rotate) seen.put(id,seen.remove(id));
        }
        if (!order.isEmpty()) {
            long first=now-Math.max(60,ServerConfig.PHOTO_MAX_BEFORE.get()*1200L);
            while (!order.isEmpty() && (used>LIMIT || order.peekFirst().tick<first)) {
                var frame=order.removeFirst();
                var track=history.get(frame.id);
                track.remove(frame.tick);
                if (track.isEmpty()) history.remove(frame.id);
                used-=frame.xyz.length+160;
            }
        }
        if (!feeds.isEmpty()) flush(now);
        workNanos+=System.nanoTime()-started;
    }

    private static final class Feed {
        final UUID token,actor;
        final String key;
        final long taken,last;
        final FilmPose.Base base;
        final int materials;
        final boolean reuse;
        long cursor;
        Feed(CompoundTag ask,String key,UUID actor,FilmPose.Base base,int materials,boolean reuse) {
            token=ask.getUUID("Id");this.key=key;this.actor=actor;
            taken=ask.getLong("Taken");
            cursor=taken-ask.getInt("Before");
            last=taken+ask.getInt("After");
            this.base=base;this.materials=materials;this.reuse=reuse;
        }
    }
    static void watch(CompoundTag ask,String key,UUID actor,byte[] bytes,int materials,boolean reuse) {
        if (!ask.contains("Taken") || feeds.size()>=FilmArt.COUNT ||
                Math.abs(ask.getLong("Taken")-tick)>240 || ask.getInt("After")>ServerConfig.PHOTO_MAX_AFTER.get()*1200 ||
                ask.getInt("Before")>ServerConfig.PHOTO_MAX_BEFORE.get()*1200) return;
        var art=FilmArt.read(bytes);
        if (art!=null) feeds.addLast(new Feed(ask,key,actor,new FilmPose.Base(art),materials,reuse));
    }
    // Round robin across simultaneous exposures. A slow connection does not create another frame queue.
    private static void flush(long now) {
        int budget=FilmArt.PART,work=0,idle=0;
        long until=System.nanoTime()+1_000_000;
        while (budget>0 && !feeds.isEmpty() && idle<feeds.size() && ++work<=24 && System.nanoTime()<until) {
            var feed=feeds.removeFirst();
            if (feed.cursor>feed.last || now>feed.last+1200) continue;
            var track=history.get(feed.actor);
            var entry=track==null?null:track.ceilingEntry(feed.cursor);
            if (entry==null || entry.getKey()>=now-1) {
                if (now<=feed.last+3) { feeds.addLast(feed);idle++; }
                continue;
            }
            var frame=entry.getValue();
            if (frame.tick>feed.last) continue;
            idle=0;
            feed.cursor=frame.tick+1;
            feeds.addLast(feed);
            if (frame.layout!=feed.base.layout() || frame.materials!=feed.materials) continue;
            byte[] data=frame.xyz;
            if (!feed.reuse) {
                var point=FilmPose.unpack(data,feed.base.rest().length,null);
                if (point==null) continue;
                data=FilmPose.pack(point,feed.base.rest());
                if (data==null) continue;
            }
            var packet=new CompoundTag();
            packet.putUUID("Id",feed.token);packet.putString("Key",feed.key);
            packet.putInt("T",(int)(frame.tick-feed.taken));
            packet.putInt("Layout",frame.layout);packet.putByteArray("XYZ",data);
            if (feed.reuse) packet.putBoolean("Absolute",true);
            Viewer.send("filmPose",packet);
            uploaded+=data.length;
            budget-=data.length+160;
        }
    }
}
