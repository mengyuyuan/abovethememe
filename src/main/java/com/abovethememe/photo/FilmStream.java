package com.abovethememe.photo;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/** Geometry uploads remain tied to the authenticated shutter, not to the item held later. */
final class FilmStream {
    private record Exposure(UUID photo,int take,Set<String> keys,long expires,Set<Long> cells,FilmTiles.Receiver tiles) {}
    private static final class Uploads {
        final FilmLink.Parts parts=new FilmLink.Parts(),skins=new FilmLink.Parts();
        final Map<UUID,Exposure> requests=new LinkedHashMap<>();
        long tick;
        int bytes,count,dustBytes;
        void begin(long now) {
            if (tick!=now) { tick=now;count=bytes=dustBytes=0; }
        }
    }
    private static final Map<ServerPlayer,Uploads> open=new WeakHashMap<>();
    static void rebind(ServerPlayer old,ServerPlayer next) {
        var uploads=open.remove(old);
        if (uploads!=null) open.put(next,uploads);
    }
    static void clear() { open.clear(); }
    static void forget(ServerPlayer p) { open.remove(p); }
    static void tick(ServerPlayer p) {
        var uploads=open.get(p);
        if (uploads==null) return;
        long now=Photos.current.now();
        uploads.requests.values().removeIf(e->e.expires<now || !Photos.current.album.active.containsKey(e.photo));
        for (var entry:uploads.requests.entrySet()) {
            var request=entry.getValue();
            var f=Photos.current.album.active.get(request.photo);
            if (request.take>=f.takes.size()) continue;
            var shot=f.takes.get(request.take);
            if (shot.area.size()==request.cells.size()) continue;
            var extra=shot.area.stream().filter(request.cells::add).filter(shot::owns).mapToLong(Long::longValue).toArray();
            if (extra.length==0) continue;
            var packet=new CompoundTag();
            packet.putUUID("Id",entry.getKey());
            cells(shot,packet,extra);
            PhotoActions.send(p,"filmCells",packet);
        }
        if (uploads.requests.isEmpty()) forget(p);
    }
    static void open(ServerPlayer p,PhotoTake shot,UUID token,Set<String> keys,CompoundTag packet) {
        var uploads=open.computeIfAbsent(p,k->new Uploads());
        int after=shot.outside?shot.after:0;
        packet.putLong("Taken",shot.taken);
        packet.putInt("Before",shot.before);
        packet.putInt("After",after);
        packet.putInt("SparkAfter",shot.after);
        cells(shot,packet,shot.area.stream().filter(shot::owns).mapToLong(Long::longValue).toArray());
        if (uploads.requests.size()>=FilmArt.COUNT) uploads.requests.remove(uploads.requests.keySet().iterator().next());
        uploads.requests.put(token,new Exposure(shot.film.id,shot.index,keys,shot.taken+shot.after+1200,new HashSet<>(shot.area),new FilmTiles.Receiver()));
    }
    private static void cells(PhotoTake shot,CompoundTag packet,long[] columns) {
        var atlas=shot.film.atlas;
        packet.putString("World",shot.world);
        var other=new CompoundTag();
        for (String dim:shot.worlds) {
            var cells=Arrays.stream(columns).filter(k->dim.equals(atlas.dimension(k))).map(atlas::source).toArray();
            if (dim.equals(shot.world)) packet.putLongArray("Cells",cells);
            else if (cells.length>0) other.putLongArray(dim,cells);
        }
        if (!other.isEmpty()) packet.put("OtherCells",other);
    }
    static void dust(ServerPlayer p,CompoundTag packet) {
        var uploads=open.get(p);
        if (uploads==null || !packet.hasUUID("Id")) return;
        var request=uploads.requests.get(packet.getUUID("Id"));
        long now=Photos.current.now();
        if (request==null || now>request.expires) return;
        var f=Photos.current.album.active.get(request.photo);
        if (f==null || request.take>=f.takes.size()) return;
        var shot=f.takes.get(request.take);
        int tick=packet.getInt("T");
        if (!Photos.current.origin.equals(shot.origin) || tick< -shot.before || tick>shot.end ||
                f.dust.has(tick,request.take)) return;
        var points=packet.getByteArray("Points");
        var tiles=packet.getList("Tiles",7);
        if (!FilmDust.validFrame(points) || tiles.size()>FilmDust.COUNT) return;
        uploads.begin(now);
        if ((uploads.dustBytes+=points.length+96)>65536) return;
        Map<Long,byte[]> offered=new HashMap<>();
        for (var raw:tiles) {
            var pixels=((net.minecraft.nbt.ByteArrayTag)raw).getAsByteArray();
            if (!FilmDust.valid(pixels) || (uploads.dustBytes+=pixels.length)>65536) return;
            offered.put(FilmDust.digest(pixels),pixels);
        }
        String dim=packet.contains("World")?packet.getString("World"):shot.world;
        if (!shot.worlds.contains(dim)) return;
        points=projectDust(points,shot,dim);
        if (f.dust.add(tick,request.take,points,shot,offered)) f.dirty=true;
    }
    static byte[] projectDust(byte[] points,PhotoTake shot,String dim) {
        if (!FilmDust.validFrame(points)) return new byte[0];
        var buffer=java.nio.ByteBuffer.wrap(points);
        var out=java.nio.ByteBuffer.allocate(points.length);
        while (buffer.hasRemaining()) {
            int start=buffer.position();
            var dot=FilmDust.Dot.read(buffer);
            long key=dot.cell(),dest=shot.film.atlas.key(dim,key);
            if (!shot.owns(dest)) continue;
            int index=out.position();
            out.put(points,start,FilmDust.STRIDE);
            if (dest!=key) {
                var pos=net.minecraft.core.BlockPos.containing(dot.x(),dot.y(),dot.z());
                out.putLong(index+12,pos.offset(PhotoAtlas.dx(key,dest),0,PhotoAtlas.dz(key,dest)).asLong());
            }
        }
        return Arrays.copyOf(out.array(),out.position());
    }
    static void skin(ServerPlayer p,CompoundTag packet) {
        var uploads=open.get(p);
        if (uploads==null || !packet.hasUUID("Id") || !packet.hasUUID("Who")) return;
        var request=uploads.requests.get(packet.getUUID("Id"));
        long now=Photos.current.now();
        UUID who=packet.getUUID("Who");
        if (request==null || now>request.expires || !request.keys.contains("s/"+who)) return;
        var f=Photos.current.album.active.get(request.photo);
        if (f==null || request.take>=f.takes.size()) return;
        var shot=f.takes.get(request.take);
        int tick=packet.getInt("T"),layer=packet.getInt("Layer");
        String key=packet.getString("Style");
        if (!Photos.current.origin.equals(shot.origin) || tick< -shot.before || tick>(shot.outside?shot.end:0)
                || layer<0 || layer>=SkinTrack.LAYERS.length || key.length()>66) return;
        uploads.begin(now);
        if (++uploads.count>48 || (uploads.bytes+=packet.getByteArray("Data").length)>65536) return;
        byte[] data=null;
        if (packet.contains("Data")) {
            data=uploads.skins.add(packet.getUUID("Id")+"/"+who+"/"+tick+"/"+layer+"/"+key,packet);
            if (data==null) return;
        }
        f.film.skins.receive(f,request.take,tick,who,layer,key,data);
    }
    static void form(ServerPlayer p,CompoundTag packet) { receive(p,packet,true); }
    static void reply(ServerPlayer p,CompoundTag packet) { receive(p,packet,false); }
    private static void receive(ServerPlayer p,CompoundTag packet,boolean model) {
        var uploads=open.get(p);
        if (uploads==null || !packet.hasUUID("Id")) return;
        var request=uploads.requests.get(packet.getUUID("Id"));
        long now=Photos.current.now();
        if (request==null || now>request.expires) return;
        String key=packet.getString("Key");
        if (!request.keys.contains(key)) return;
        var f=Photos.current.album.active.get(request.photo);
        if (f==null || request.take>=f.takes.size()) return;
        var shot=f.takes.get(request.take);
        int t=packet.getInt("T"),layout=packet.getInt("Layout");
        if (!Photos.current.origin.equals(shot.origin) || t< -shot.before || t>(shot.outside?shot.end:0)) return;
        String form=packet.getString("Form");
        if (!form.isEmpty() && (form.length()!=66 || !form.startsWith("v/"))) return;
        var delta=packet.getByteArray(model?"Data":"XYZ");
        var pixels=model?FilmPixels.NONE:packet.getByteArray("Pixels");
        var uv=model?FilmUv.NONE:packet.getByteArray("UV");
        var wire=model?FilmPixels.NONE:packet.getByteArray("Tiles");
        uploads.begin(now);
        int payload=delta.length+pixels.length+uv.length+wire.length;
        if (delta.length==0 || payload>(model?FilmArt.PART:FilmPose.MAX) || ++uploads.count>48 ||
                (uploads.bytes+=payload)>65536) return;
        if (model) {
            var art=f.film.art();
            if (form.isEmpty() || !art.contains(key) || art.contains(form)) return;
            var bytes=uploads.parts.add(packet.getUUID("Id")+"/"+key+"/"+form,packet);
            if (bytes==null) return;
            int remaining=FilmArt.TOTAL-FilmArt.used(art);
            var raw=FilmForm.unpack(bytes,remaining);
            if (art.size()>=FilmArt.COUNT || raw==null) {
                f.motion.limited=true;f.dirty=true;return;
            }
            if (FilmForm.read(form,raw)==null) return;
            f.film.received(form,raw);
            f.dirty=true;
            return;
        }
        if (packet.getBoolean("Absolute")) {
            // A later exposure of the same actor may have a different shutter posture.
            var base=f.motion.base(f,form.isEmpty()?key:form);
            if (base==null || base.layout()!=layout) return;
            var points=FilmPose.unpack(delta,base.rest().length,null);
            if (points==null || (delta=FilmPose.pack(points,base.rest()))==null) return;
        }
        boolean first=!f.motion.animated(key);
        var tiles=request.tiles.read(wire,FilmPose.MAX-delta.length-pixels.length-uv.length);
        if (tiles==null) { tiles=FilmTiles.NONE;f.motion.damaged=true; }
        if (!f.motion.append(f,new FilmMotion.Ref(key,request.take),layout,t,t,delta,form,pixels,uv,tiles)) return;
        if (packet.getBoolean("PixelLimit") || packet.getBoolean("UvLimit")) f.motion.limited=true;
        if (first) f.film.revision++;
        f.dirty=true;
    }

    // One bounded FIFO per delivered sheet. Identical eviction order on the receiver.
    static final class Sent {
        final FilmDust.Sender dust=new FilmDust.Sender();
        private final Set<String> forms=new HashSet<>();
        private final Set<Integer> pixels=new LinkedHashSet<>();
        private final FilmTiles.Sender tiles=new FilmTiles.Sender();
        private final Map<FilmWindow.Stamp,Integer> ends=new LinkedHashMap<>();
        private int budget;
        private long tick=Long.MIN_VALUE;
        void send(ServerPlayer p,Photo f,FilmMotion.Ref ref,FilmPose.Span span) {
            var stamp=new FilmWindow.Stamp(ref,span.start);
            if (ends.getOrDefault(stamp,Integer.MIN_VALUE)==span.end) return;
            if (tick!=Photos.current.now()) { tick=Photos.current.now();budget=64*1024; }
            if (budget<=0) return;
            var packet=new CompoundTag();
            packet.putUUID("Id",f.id);
            packet.putString("Key",ref.key());
            packet.putInt("Take",ref.take());
            packet.putInt("Layout",span.surface.layout());
            var form=span.surface.form();
            if (!form.isEmpty()) {
                if (forms.add(form)) {
                    var bytes=f.motion.wire(f,form);
                    if (bytes==null) { forms.remove(form);return; }
                    FilmLink.split(f.id,form,bytes,part->PhotoActions.send(p,"filmPart",part));
                    budget-=bytes.length;
                }
                packet.putString("Form",form);
            }
            packet.putInt("T",span.start);packet.putInt("Last",span.end);
            packet.putByteArray("XYZ",span.delta);
            if (span.uv.length>0) {
                packet.putByteArray("UV",span.uv);
                budget-=span.uv.length;
            }
            if (span.pixels.length>0) {
                int id=f.motion.slot(span.pixels);
                packet.putInt("Pixel",id);
                if (pixels.add(id)) {
                    packet.putByteArray("Pixels",span.pixels);
                    budget-=span.pixels.length;
                    if (pixels.size()>FilmWindow.COUNT) pixels.remove(pixels.iterator().next());
                }
            }
            if (span.tiles.mask!=0) {
                var wire=tiles.write(span.tiles);
                packet.putByteArray("Tiles",wire);
                budget-=wire.length;
            }
            PhotoActions.send(p,"filmPose",packet);
            budget-=span.delta.length+160;
            ends.put(stamp,span.end);
            if (ends.size()>FilmWindow.COUNT) ends.remove(ends.keySet().iterator().next());
        }
    }
    static void window(ServerPlayer p,Photo f,CompoundTag message,Sent sent) {
        f.dust.describe(message);
        if (f.motion.tracks.isEmpty() && f.motion.offset==0 && !f.motion.damaged) return;
        f.motion.describe(message);
        int t=f.time;
        int low=Integer.MIN_VALUE,high=Integer.MAX_VALUE;
        for (var raw:f.data.getList("Cuts",10)) {
            var cut=(CompoundTag)raw;
            if (cut.getInt("Out")<t) low=Math.max(low,cut.getInt("Out")+1);
            else if (cut.getInt("In")>t) high=Math.min(high,cut.getInt("In")-1);
            else return;
        }
        var refs=new LinkedHashSet<FilmMotion.Ref>();
        for (var raw:message.getList("Poses",10)) {
            var row=(CompoundTag)raw;
            if (!row.hasUUID("Key") || (!row.contains("Mob") && !row.hasUUID("Skin"))) continue;
            var ref=FilmMotion.ref(row);
            if (f.motion.offset!=0) row.putInt("ArtOffset",f.motion.offset);
            if (!f.motion.tracks.containsKey(ref)) continue;
            row.putBoolean("RecordedModel",true);
            if (low!=Integer.MIN_VALUE) row.putInt("MotionMin",low);
            if (high!=Integer.MAX_VALUE) row.putInt("MotionMax",high);
            refs.add(ref);
        }
        // Fill the two current endpoints before prefetching in either direction.
        for (int radius:new int[]{FilmPose.STEP,9}) for (var ref:refs) {
            var track=f.motion.tracks.get(ref);
            int min=Math.max(t-radius,low),max=Math.min(t+radius,high);
            var first=track.entries.floorEntry(min);
            if (first!=null && first.getValue().end>=min) min=first.getKey();
            for (var span:track.entries.subMap(min,true,max,true).values()) sent.send(p,f,ref,span);
        }
    }
}
