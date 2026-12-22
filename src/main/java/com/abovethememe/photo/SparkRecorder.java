package com.abovethememe.photo;

import com.abovethememe.config.ServerConfig;
import com.abovethememe.mixin.client.*;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/** Observe already-running sprite particles. Only a shutter request reads any sprite pixels. */
public final class SparkRecorder {
    // Read the loaded animation strip without creating particles or running client factories.
    public interface Atlas {
        SpriteSet above$strip(net.minecraft.resources.ResourceLocation id);
    }
    private static final Minecraft mc=Minecraft.getInstance();
    // Engines may evict particles without marking them dead (e.g. layer capacity or a resource reload).
    private static final Map<TextureSheetParticle,Integer> live=new WeakHashMap<>();
    // Hold new sprites for just one sample. A one-tick flash may be gone by the next client tick.
    private static final Map<TextureSheetParticle,Integer> fresh=new LinkedHashMap<>();
    private static final NavigableMap<Long,byte[]> history=new TreeMap<>();
    private static final Map<TextureAtlasSprite,Tile> tiles=new WeakHashMap<>();
    private static final Map<Long,String> dimensions=new HashMap<>();
    private static final Map<Long,Tile> lookup=new HashMap<>();
    private static final Deque<Feed> feeds=new ArrayDeque<>();
    private static final ByteBuffer scratch=ByteBuffer.allocate(FilmDust.STRIDE*FilmDust.COUNT);
    private static final int RING=8<<20;
    private static Level world;
    private static int sequence,used;
    private static long nextSlot;
    private static long tick=Long.MIN_VALUE;
    static long nanos,uploaded;
    static int residentBytes() { return used; }
    private static final class Tile {
        final WeakReference<TextureAtlasSprite> sprite;
        final long slot;
        long last;
        byte[] bytes;
        long id;
        Tile(TextureAtlasSprite sprite) {
            this.sprite=new WeakReference<>(sprite);
            slot=++nextSlot;
        }
        boolean read() {
            if (bytes!=null) return bytes.length!=0;
            bytes=new byte[0];
            var source=sprite.get();
            if (source==null) return false;
            try {
                var data=source.contents();
                var ink=FilmCapture.ink(data.getOriginalImage(),data.width(),data.height(),FilmDust.TILE);
                var pixels=ByteBuffer.allocate(3+ink.rgba().length*4);
                pixels.put((byte)1).put((byte)ink.width()).put((byte)ink.height());
                for (int value:ink.rgba()) pixels.putInt(value);
                bytes=pixels.array();
                id=FilmDust.digest(bytes);
                return true;
            } catch (RuntimeException | LinkageError missing) { return false; }
        }
    }
    static void clear() {
        history.clear();dimensions.clear();live.clear();fresh.clear();tiles.clear();lookup.clear();feeds.clear();
        tick=Long.MIN_VALUE;sequence=used=0;nanos=uploaded=nextSlot=0;world=null;
    }
    public static void seen(Particle particle,ParticleOptions options) {
        if (!(particle instanceof TextureSheetParticle sprite) || !mc.isSameThread() || world==null ||
                world!=mc.level || world.dimension()==Photos.STUDIO || mc.player==null ||
                live.containsKey(sprite) || fresh.containsKey(sprite) || fresh.size()>=FilmDust.COUNT) return;
        try {
            var access=(PhotoSparkAccess)particle;
            if (access.above$sparkWorld()!=world) return;
            if (options==null || !FilmObjects.foreign(BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType()))) {
                var tile=((PhotoSpriteAccess)sprite).above$photoSprite();
                // A custom class can reuse a vanilla sprite and skip the registered factory altogether.
                if (sprite.getClass().getPackageName().equals(Particle.class.getPackageName()) &&
                        (tile==null || tile.contents()==null || !FilmObjects.foreign(tile.contents().name()))) return;
            }
            if (mc.player.distanceToSqr(access.above$sparkX(),access.above$sparkY(),access.above$sparkZ())<=64*64)
                fresh.put(sprite,++sequence);
        } catch (RuntimeException | LinkageError incompatible) { /* an optional observer must not break a factory */ }
    }
    private static int channel(float value) { return Mth.clamp(Math.round(value*255),0,255); }
    private static void observe(TextureSheetParticle particle,int id) {
        var a=(PhotoSparkAccess)particle;
        var sprite=((PhotoSpriteAccess)particle).above$photoSprite();
        if (sprite==null || sprite.contents().name().getPath().equals("missingno") ||
                particle.getRenderType()==ParticleRenderType.NO_RENDER) return;
        double x=a.above$sparkX(),y=a.above$sparkY(),z=a.above$sparkZ();
        float size=particle.getQuadSize(1),roll=a.above$sparkRoll();
        if (!(mc.player.distanceToSqr(x,y,z)<=64*64) || y< -2048 || y>=2048 ||
                !(size>0 && size<16) || !Float.isFinite(roll)) return;
        var tile=tiles.get(sprite);
        if (tile==null) {
            if (lookup.size()>=FilmDust.ICON_LIMIT*4) return;
            tile=new Tile(sprite);
            tiles.put(sprite,tile);lookup.put(tile.slot,tile);
        }
        tile.last=tick;
        int color=channel(a.above$sparkAlpha())<<24|channel(a.above$sparkR())<<16|
                channel(a.above$sparkG())<<8|channel(a.above$sparkB());
        new FilmDust.Dot(id,tile.slot,x,y,z,size,roll,color,a.above$sparkLight(1)).put(scratch);
    }
    static void tick() {
        if (world!=mc.level) {
            live.clear();fresh.clear();
            world=mc.level;
        }
        if (world==null || world.dimension()==Photos.STUDIO || mc.player==null || mc.isPaused()) return;
        long now=world.getGameTime();
        if (now<=tick) return;
        tick=now;
        if (fresh.isEmpty() && live.isEmpty() && feeds.isEmpty() && history.isEmpty()) return;
        long start=System.nanoTime();
        if (!fresh.isEmpty() || !live.isEmpty()) {
            scratch.clear();
            for (var entry:fresh.entrySet()) {
                try { observe(entry.getKey(),entry.getValue()); }
                catch (RuntimeException | LinkageError incompatible) { /* optional sprite */ }
            }
            var it=live.entrySet().iterator();
            while (it.hasNext()) {
                var entry=it.next();
                var particle=entry.getKey();
                if (!particle.isAlive()) { it.remove();continue; }
                if (!scratch.hasRemaining()) continue;
                try { observe(particle,entry.getValue()); }
                catch (RuntimeException | LinkageError incompatible) { it.remove(); }
            }
            for (var entry:fresh.entrySet()) {
                if (live.size()>=FilmDust.COUNT*3) break;
                if (entry.getKey().isAlive()) live.put(entry.getKey(),entry.getValue());
            }
            fresh.clear();
            if (scratch.position()>0) {
                history.put(tick,Arrays.copyOf(scratch.array(),scratch.position()));
                dimensions.put(tick,PhotoAtlas.name(world));
                used+=scratch.position()+96;
            }
        }
        if (!history.isEmpty()) {
            long first=now-Math.max(60,ServerConfig.PHOTO_MAX_BEFORE.get()*1200L);
            while (!history.isEmpty() && (used>RING || history.firstKey()<first)) {
                dimensions.remove(history.firstKey());
                used-=history.pollFirstEntry().getValue().length+96;
            }
        }
        if (!feeds.isEmpty()) {
            if (history.isEmpty()) feeds.removeIf(feed->now>feed.last+4);
            else flush(now);
        }
        if (!lookup.isEmpty() && now%100==0) {
            long oldest=history.isEmpty()?now:history.firstKey();
            lookup.values().removeIf(tile->tile.last<oldest);
            tiles.values().removeIf(tile->tile.last<oldest);
        }
        nanos+=System.nanoTime()-start;
    }

    private static final class Feed {
        final UUID token;
        final long taken,last;
        final Map<String,Set<Long>> cells=new HashMap<>();
        final Set<Long> sent=new HashSet<>();
        long cursor;
        Feed(CompoundTag ask) {
            token=ask.getUUID("Id");taken=ask.getLong("Taken");
            cursor=taken-ask.getInt("Before");last=taken+ask.getInt("SparkAfter");
            add(ask);
        }
        void add(CompoundTag packet) {
            var local=cells.computeIfAbsent(PhotoAtlas.world(packet),k->new HashSet<>());
            for (long cell:packet.getLongArray("Cells")) local.add(cell);
            var other=packet.getCompound("OtherCells");
            for (String world:other.getAllKeys()) {
                var set=cells.computeIfAbsent(world,k->new HashSet<>());
                for (long cell:other.getLongArray(world)) set.add(cell);
            }
        }
    }
    static void expose(CompoundTag ask) {
        if (!ask.contains("Cells") || !ask.hasUUID("Id") || world==null || world!=mc.level ||
                Math.abs(tick-ask.getLong("Taken"))>240 || ask.getInt("Before")>ServerConfig.PHOTO_MAX_BEFORE.get()*1200 ||
                ask.getInt("SparkAfter")>ServerConfig.PHOTO_MAX_AFTER.get()*1200 || feeds.size()>=FilmArt.COUNT) return;
        feeds.addLast(new Feed(ask));
    }
    static void extend(CompoundTag n) {
        if (!n.hasUUID("Id")) return;
        for (var feed:feeds) if (feed.token.equals(n.getUUID("Id"))) { feed.add(n);break; }
    }
    private static void flush(long now) {
        long until=System.nanoTime()+950_000;
        int idle=0,budget=16000;
        for (int i=0;i<32 && idle<feeds.size() && budget>0 && System.nanoTime()<until;i++) {
            var feed=feeds.removeFirst();
            if (feed.cursor>feed.last || now>feed.last+1200) continue;
            var frame=history.ceilingEntry(feed.cursor);
            if (frame==null || frame.getKey()>now-3) {
                if (now<=feed.last+4) { feeds.addLast(feed);idle++; }
                continue;
            }
            if (frame.getKey()>feed.last) continue;
            feeds.addLast(feed);
            idle=0;
            feed.cursor=frame.getKey()+1;
            String dim=dimensions.getOrDefault(frame.getKey(),PhotoAtlas.HOME);
            var cells=feed.cells.get(dim);
            if (cells==null) continue;
            var buffer=ByteBuffer.wrap(frame.getValue());
            var icons=new ListTag();
            scratch.clear();
            int extra=0;
            while (buffer.hasRemaining()) {
                int offset=buffer.position();
                var dot=FilmDust.Dot.read(buffer);
                if (!cells.contains(dot.cell())) continue;
                var tile=lookup.get(dot.icon());
                if (tile==null || !tile.read()) continue;
                if (!feed.sent.contains(tile.id)) {
                    if (feed.sent.size()>=FilmDust.ICON_LIMIT || extra+tile.bytes.length>40000) continue;
                    feed.sent.add(tile.id);
                    icons.add(new ByteArrayTag(tile.bytes));
                    extra+=tile.bytes.length+5;
                }
                int dst=scratch.position();
                scratch.put(frame.getValue(),offset,FilmDust.STRIDE);
                scratch.putLong(dst+4,tile.id);
            }
            if (scratch.position()==0) continue;
            var packet=new CompoundTag();
            packet.putUUID("Id",feed.token);packet.putInt("T",(int)(frame.getKey()-feed.taken));
            packet.putString("World",dim);
            packet.putByteArray("Points",Arrays.copyOf(scratch.array(),scratch.position()));
            if (!icons.isEmpty()) packet.put("Tiles",icons);
            Viewer.send("filmDust",packet);
            budget-=scratch.position()+extra+96;
            uploaded+=scratch.position()+extra;
        }
    }
}
