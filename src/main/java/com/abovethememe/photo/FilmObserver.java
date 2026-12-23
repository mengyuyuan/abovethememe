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
    private record Frame(UUID id,long tick,Style style,byte[] xyz,byte[] tint,byte[] pixels,byte[] uv,FilmTiles tiles) {
        int cost() {
            return xyz.length+tint.length+(pixels==null?0:pixels.length)+uv.length+240+(tiles.mask==0?0:112);
        }
    }
    private static final FilmTiles.Pool pool=new FilmTiles.Pool();
    private static FilmTiles sprites(FilmCapture.Sample sample,List<FilmArt.Ink> live) {
        byte[][] data=null;
        for (int i=0;i<live.size();i++) {
            if (live.get(i)==null || sample.textures().get(i).sprite()==null) continue;
            var tile=FilmTiles.pack(live.get(i));
            if (tile==null) continue; // Keep the existing delta path for a large or noisy image.
            if (data==null) data=new byte[FilmPixels.LAYERS][];
            data[i]=tile;
        }
        if (data==null) return FilmTiles.NONE;
        var set=FilmTiles.of(data);
        return set.fits(live.size())?set:FilmTiles.NONE;
    }
    private static final Map<Style,Style> styles=new HashMap<>();
    private static final Deque<CompoundTag> chunks=new ArrayDeque<>();
    // Share one anchor for mutable layers. Static resources are still read only on request.
    private static final class Style {
        final FilmCapture.Sample sample;
        final int hash;
        int references;
        short[] origins;
        List<FilmArt.Ink> anchor=List.of();
        Style(FilmCapture.Sample sample) {
            this.sample=sample;
            hash=31*FilmUv.shape(sample.mesh())+sample.textures().hashCode()+(sample.body()?1:0);
        }
        int cost() {
            int cost=280+sample.mesh().size()*108+sample.textures().size()*160;
            for (var layer:sample.textures()) if (layer.paint()!=null) cost+=layer.paint().rgba().length*4+64;
            for (var layer:anchor) if (layer!=null) cost+=layer.rgba().length*4+64;
            return cost;
        }
        @Override public int hashCode() { return hash; }
        @Override public boolean equals(Object other) {
            if (other==this) return true;
            if (!(other instanceof Style b) || hash!=b.hash || sample.body()!=b.sample.body() || sample.mesh().size()!=b.sample.mesh().size()
                    || !sample.textures().equals(b.sample.textures())) return false;
            return FilmUv.same(sample.mesh(),b.sample.mesh());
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
    static long workNanos,uploaded,uploadedUv;
    static int residentBytes() { return used+pool.bytes; }

    static void clear() {
        SkinExposure.clear();
        seen.clear();history.clear();order.clear();feeds.clear();styles.clear();chunks.clear();pool.clear();
        used=0;world=null;tick=Long.MIN_VALUE;workNanos=uploaded=uploadedForms=uploadedPixels=uploadedUv=0;
    }
    public static void visible(Entity e) {
        if (mc.player==null || mc.level!=world || world==null || world.dimension()==Photos.STUDIO ||
                e.level()!=world || e.isInvisible() || mc.player.distanceToSqr(e)>48*48 || world.getEntity(e.getId())!=e) return;
        if (!(e instanceof LivingEntity) && !FilmObjects.extra(e)) return;
        if (!(e instanceof net.minecraft.client.player.AbstractClientPlayer) &&
                !FilmObjects.foreign(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType())) &&
                !FilmObjects.foreignEquipment(e)) return;
        var entry=seen.computeIfAbsent(e.getUUID(),k->new Visible());
        FilmDraws.visible(e);
        entry.last=world.getGameTime();
        entry.id=e.getId();
    }
    static void tick() {
        if (mc.level!=world) {
            // A portal replaces ClientLevel. Only renderer references are level-local.
            // Network logout still calls clear() and releases the entire exposure.
            seen.clear();
            world=mc.level;
        }
        if (mc.player==null || world==null || world.dimension()==Photos.STUDIO || mc.isPaused()) return;
        long now=world.getGameTime();
        if (now<=tick) return;
        tick=now;
        // First-person visitors never pass through the world renderer themselves.
        visible(mc.player);
        if (seen.isEmpty() && order.isEmpty() && feeds.isEmpty() && chunks.isEmpty()) return;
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
                if (mob instanceof net.minecraft.client.player.AbstractClientPlayer player) SkinExposure.observe(player,now);
                boolean saved=false;
                try {
                    var sample=FilmCapture.sample(mob);
                    if (sample!=null) {
                        var points=FilmPose.pack(FilmPose.xyz(sample.mesh()),null);
                        if (points!=null) {
                            var live=FilmCapture.live(sample);
                            var style=styles.computeIfAbsent(new Style(sample),s->s);
                            if (style.references++==0) {
                                style.anchor=live;
                                style.origins=FilmUv.origins(sample.mesh());
                                used+=style.cost();
                            }
                            var tiles=sprites(sample,live);
                            var pixels=style.anchor==live?FilmPixels.NONE:FilmPixels.encode(style.anchor,tiles.select(live,false),FilmPixels.MAX+512);
                            var uv=style.sample==sample?FilmUv.NONE:FilmUv.capture(style.origins,sample.mesh());
                            var frame=new Frame(id,now,style,points,FilmTint.runs(sample.mesh()),pixels,uv,pool.retain(tiles));
                            history.computeIfAbsent(id,k->new TreeMap<>()).put(now,frame);
                            order.addLast(frame);
                            used+=frame.cost();
                            saved=true;
                        }
                    }
                } catch (RuntimeException | LinkageError unsupported) { /* retry private renderers infrequently */ }
                target.next=now+(saved?FilmPose.STEP:mob instanceof net.minecraft.world.entity.player.Player?FilmPose.STEP*2:20);
                rotate.add(id);
                if (--budget==0 || System.nanoTime()>=until) break;
            }
            for (var id:rotate) seen.put(id,seen.remove(id));
        }
        if (!order.isEmpty()) {
            long first=now-Math.max(60,ServerConfig.PHOTO_MAX_BEFORE.get()*1200L);
            while (!order.isEmpty() && (residentBytes()>LIMIT || order.peekFirst().tick<first)) {
                var frame=order.removeFirst();
                var track=history.get(frame.id);
                track.remove(frame.tick);
                if (track.isEmpty()) history.remove(frame.id);
                if (--frame.style.references==0) {
                    styles.remove(frame.style);
                    used-=frame.style.cost();
                    frame.style.anchor=List.of();
                }
                used-=frame.cost();
                pool.release(frame.tiles);
            }
        }
        if (!chunks.isEmpty()) {
            var part=chunks.removeFirst();
            Viewer.send("filmForm",part);
            uploadedForms+=part.getByteArray("Data").length;
        } else if (!feeds.isEmpty()) flush(now);
        workNanos+=System.nanoTime()-started;
    }

    static long uploadedForms,uploadedPixels;
    static final class Book {
        final FilmTiles.Sender tiles=new FilmTiles.Sender();
        private final Map<Style,FilmPose.Base> known=new HashMap<>();
        private int bytes;
        FilmPose.Base prepare(Feed feed,Frame frame) {
            var style=frame.style;
            if (known.containsKey(style)) return known.get(style);
            if (known.size()>=FilmArt.COUNT || bytes>=FilmArt.TOTAL) return null;
            var raw=FilmCapture.variant(style.sample,style.anchor);
            if (raw==null || bytes+raw.length>FilmArt.TOTAL) {
                known.put(style,null);
                return null;
            }
            String form=FilmForm.key(raw);
            bytes+=raw.length;
            var art=FilmArt.read(raw);
            if (art==null) { known.put(style,null);return null; }
            var template=new FilmPose.Base(art,form);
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
        if (art!=null && (sample!=null || key.startsWith("e/minecraft:player#")))
            feeds.addLast(new Feed(ask,key,actor,new FilmPose.Base(art),reuse || sample==null?null:new Style(sample),forms));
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
            var uv=surface.uv().rebase(frame.style.origins,frame.uv);
            int remaining=FilmPose.MAX-data.length;
            if (uv.length>remaining) packet.putBoolean("UvLimit",true);
            else if (uv.length>0) {
                packet.putByteArray("UV",uv);
                remaining-=uv.length;uploadedUv+=uv.length;budget-=uv.length;
            }
            if (!frame.style.anchor.isEmpty() || frame.pixels==null) {
                // The local anchor predates the shutter. A variant may also have been scaled to fit.
                var live=frame.pixels==null?null:FilmPixels.decode(frame.style.anchor,frame.pixels);
                var tiles=frame.tiles;
                var pixels=live==null?null:FilmPixels.encode(surface.layers(),tiles.select(live,false),remaining);
                if (tiles.mask!=0 && (pixels==null || pixels.length+tiles.weight>remaining)) {
                    // Try a combined lossless rectangle before falling back to a smaller preview.
                    live=tiles.select(live,true);
                    tiles=FilmTiles.NONE;
                    pixels=live==null?null:FilmPixels.encode(surface.layers(),live,remaining);
                }
                if (tiles.mask!=0) {
                    var wire=feed.forms.tiles.write(tiles);
                    packet.putByteArray("Tiles",wire);
                    budget-=wire.length;uploadedPixels+=wire.length;
                }
                if (pixels==null) {
                    packet.putBoolean("PixelLimit",true);
                    if (live!=null) pixels=FilmPixels.preview(surface.layers(),live,remaining);
                }
                if (pixels!=null && pixels.length>0) {
                    packet.putByteArray("Pixels",pixels);
                    uploadedPixels+=pixels.length;
                    budget-=pixels.length;
                }
            }
            if (!surface.form().isEmpty()) packet.putString("Form",surface.form());
            Viewer.send("filmPose",packet);
            uploaded+=data.length;
            budget-=data.length+160;
        }
    }
}
