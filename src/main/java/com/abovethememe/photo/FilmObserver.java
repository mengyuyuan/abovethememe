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
    private record Frame(UUID id,long tick,Style style,byte[] xyz,byte[] tint) {}
    private static final Map<Style,Style> styles=new HashMap<>();
    private static final Deque<CompoundTag> chunks=new ArrayDeque<>();
    // Keep a single example for each set of UVs and materials. No pixel reads until a shutter asks for it.
    private static final class Style {
        final FilmCapture.Sample sample;
        final int hash;
        int references;
        Style(FilmCapture.Sample sample) {
            this.sample=sample;
            hash=31*FilmPose.layout(sample.mesh())+sample.textures().hashCode();
        }
        int cost() { return 256+sample.mesh().size()*104+sample.textures().size()*160; }
        @Override public int hashCode() { return hash; }
        @Override public boolean equals(Object other) {
            if (other==this) return true;
            if (!(other instanceof Style b) || hash!=b.hash || sample.mesh().size()!=b.sample.mesh().size()
                    || !sample.textures().equals(b.sample.textures())) return false;
            for (int i=0;i<sample.mesh().size();i++) {
                var a=sample.mesh().get(i);
                var face=b.sample.mesh().get(i);
                if (a.material()!=face.material()) return false;
                for (int j=3;j<20;j+=5)
                    if (a.points()[j]!=face.points()[j] || a.points()[j+1]!=face.points()[j+1]) return false;
            }
            return true;
        }
    }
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
        seen.clear();history.clear();order.clear();feeds.clear();styles.clear();chunks.clear();
        used=0;world=null;tick=Long.MIN_VALUE;workNanos=uploaded=uploadedForms=0;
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
                            var style=styles.computeIfAbsent(new Style(sample),s->s);
                            if (style.references++==0) used+=style.cost();
                            var frame=new Frame(id,now,style,points,FilmTint.runs(sample.mesh()));
                            history.computeIfAbsent(id,k->new TreeMap<>()).put(now,frame);
                            order.addLast(frame);
                            used+=points.length+frame.tint.length+184;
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
                if (--frame.style.references==0) {
                    styles.remove(frame.style);
                    used-=frame.style.cost();
                }
                used-=frame.xyz.length+frame.tint.length+184;
            }
        }
        if (!chunks.isEmpty()) {
            var part=chunks.removeFirst();
            Viewer.send("filmForm",part);
            uploadedForms+=part.getByteArray("Data").length;
        } else if (!feeds.isEmpty()) flush(now);
        workNanos+=System.nanoTime()-started;
    }

    static long uploadedForms;
    static final class Book {
        private final Map<Style,FilmPose.Base> known=new HashMap<>();
        private int bytes;
        FilmPose.Base prepare(Feed feed,Frame frame) {
            var style=frame.style;
            if (known.containsKey(style)) return known.get(style);
            if (known.size()>=FilmArt.COUNT || bytes>=FilmArt.TOTAL) return null;
            var raw=FilmCapture.variant(style.sample);
            if (raw==null || bytes+raw.length>FilmArt.TOTAL) {
                known.put(style,null);
                return null;
            }
            String form=FilmForm.key(raw);
            bytes+=raw.length;
            var template=new FilmPose.Base(style.sample.mesh(),form);
            known.put(style,template);
            FilmLink.split(feed.token,feed.key,FilmForm.pack(raw),part->{
                part.putString("Form",form);
                part.putInt("T",(int)(frame.tick-feed.taken));
                chunks.addLast(part);
            });
            return template;
        }
    }
    private static final class Feed {
        final UUID token,actor;
        final String key;
        final long taken,last;
        final FilmPose.Base base;
        final Style shutter;
        final Book forms;
        long cursor;
        Feed(CompoundTag ask,String key,UUID actor,FilmPose.Base base,Style shutter,Book forms) {
            token=ask.getUUID("Id");this.key=key;this.actor=actor;
            taken=ask.getLong("Taken");
            cursor=taken-ask.getInt("Before");
            last=taken+ask.getInt("After");
            this.base=base;this.shutter=shutter;this.forms=forms;
        }
    }
    static void watch(CompoundTag ask,String key,UUID actor,byte[] bytes,FilmCapture.Sample sample,boolean reuse,Book forms) {
        if (!ask.contains("Taken") || feeds.size()>=FilmArt.COUNT ||
                Math.abs(ask.getLong("Taken")-tick)>240 || ask.getInt("After")>ServerConfig.PHOTO_MAX_AFTER.get()*1200 ||
                ask.getInt("Before")>ServerConfig.PHOTO_MAX_BEFORE.get()*1200) return;
        var art=FilmArt.read(bytes);
        if (art!=null && sample!=null)
            feeds.addLast(new Feed(ask,key,actor,new FilmPose.Base(art),reuse?null:new Style(sample),forms));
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
            feeds.addLast(feed);
            var surface=frame.style.equals(feed.shutter)?feed.base:feed.forms.prepare(feed,frame);
            // The new base must arrive in full before any pose depending on it.
            if (!chunks.isEmpty()) break;
            feed.cursor=frame.tick+1;
            if (surface==null) continue;
            var point=FilmPose.unpack(frame.xyz,surface.rest().length,null);
            if (point==null) continue;
            byte[] data=FilmTint.attach(FilmPose.pack(point,surface.rest()),frame.tint,surface.tint());
            if (data==null) continue;
            var packet=new CompoundTag();
            packet.putUUID("Id",feed.token);packet.putString("Key",feed.key);
            packet.putInt("T",(int)(frame.tick-feed.taken));
            packet.putInt("Layout",surface.layout());packet.putByteArray("XYZ",data);
            if (!surface.form().isEmpty()) packet.putString("Form",surface.form());
            Viewer.send("filmPose",packet);
            uploaded+=data.length;
            budget-=data.length+160;
        }
    }
}
