package com.abovethememe.photo;

import java.util.*;
import net.minecraft.nbt.*;

/** Portable, independently seekable motion. Stamps identify a surface, never an actor. */
final class FilmMotion {
    static final String KEY="FilmMotion";
    static final int TOTAL=16<<20;
    record Ref(String key,int take) {}
    private final Map<String,FilmPose.Base> bases=new HashMap<>();
    final Map<Ref,FilmPose.Track> tracks=new LinkedHashMap<>();
    private final Set<String> active=new HashSet<>();
    private final Set<String> forms=new HashSet<>();
    // Immutable compressed rectangles. One copy across movement, repeated animation cycles and actors.
    private final Map<java.nio.ByteBuffer,Integer> slots=new HashMap<>();
    private final List<byte[]> palette=new ArrayList<>();
    int pixelBytes,uvBytes,tileBytes,tileRefs;
    int slot(byte[] pixels) { return slots.getOrDefault(java.nio.ByteBuffer.wrap(pixels),-1); }
    private final Map<String,byte[]> packed=new HashMap<>();
    byte[] wire(Photo f,String form) {
        return packed.computeIfAbsent(form,k->FilmForm.pack(f.film.art().getByteArray(k)));
    }
    int bytes,entries,offset;
    boolean damaged,limited;
    private boolean changed;

    boolean animated(String key) { return active.contains(key); }
    static Ref ref(CompoundTag row) {
        return new Ref(FilmObjects.mobKey(row.contains("Mob")?row.getString("Mob"):"minecraft:player",FilmObjects.actorId(row)),
                row.getInt(row.contains("CueTake")?"CueTake":"Take"));
    }
    FilmPose.Base base(Photo f,String key) {
        var base=bases.get(key);
        if (base!=null) return base;
        boolean variant=key.startsWith("v/");
        if (!variant && !key.startsWith("e/") || key.length()>320) return null;
        var bytes=f.film.art().getByteArray(key);
        var art=variant?FilmForm.read(key,bytes):FilmArt.read(bytes);
        if (art==null) return null;
        base=new FilmPose.Base(art,variant?key:"");
        bases.put(key,base);
        return base;
    }
    boolean append(Photo f,Ref ref,int layout,int start,int end,byte[] delta) {
        return append(f,ref,layout,start,end,delta,"");
    }
    boolean append(Photo f,Ref ref,int layout,int start,int end,byte[] delta,String form) {
        return append(f,ref,layout,start,end,delta,form,FilmPixels.NONE);
    }
    boolean append(Photo f,Ref ref,int layout,int start,int end,byte[] delta,String form,byte[] pixels) {
        return append(f,ref,layout,start,end,delta,form,pixels,FilmUv.NONE);
    }
    boolean append(Photo f,Ref ref,int layout,int start,int end,byte[] delta,String form,byte[] pixels,byte[] uv) {
        return append(f,ref,layout,start,end,delta,form,pixels,uv,FilmTiles.NONE);
    }
    boolean append(Photo f,Ref ref,int layout,int start,int end,byte[] delta,String form,byte[] pixels,byte[] uv,FilmTiles tiles) {
        if (start< -f.before() || end<start || end>f.end || ref.take<0 || !ref.key.startsWith("e/")) return false;
        var template=base(f,ref.key);
        var surface=form.isEmpty()?template:form.startsWith("v/")?base(f,form):null;
        if (template==null || surface==null || surface.layout()!=layout || surface.decode(delta)==null) return false;
        if (pixels.length>FilmPose.MAX || !FilmPixels.valid(surface.layers(),pixels)) {
            damaged=true;
            pixels=FilmPixels.NONE;
        }
        return add(ref,template,start,end,delta,surface,pixels,uv,tiles);
    }
    private void store(byte[] data) {
        slots.put(java.nio.ByteBuffer.wrap(data),palette.size());
        palette.add(data);
        bytes+=data.length+96;
        pixelBytes+=data.length;
    }
    private boolean add(Ref ref,FilmPose.Base template,int start,int end,byte[] delta,FilmPose.Base surface,byte[] pixels,byte[] uv,FilmTiles tiles) {
        if (bytes+delta.length+96>TOTAL || tracks.size()>=FilmArt.COUNT && !tracks.containsKey(ref)) {
            limited=true; return false;
        }
        if (!surface.uv().valid(uv)) {
            damaged=true;
            uv=FilmUv.NONE;
        } else if (uv.length>0 && (bytes+delta.length+96+uv.length>TOTAL || delta.length+pixels.length+uv.length>FilmPose.MAX)) {
            limited=true;
            uv=FilmUv.NONE;
        }
        var track=tracks.computeIfAbsent(ref,k->new FilmPose.Track(template));
        int n=track.entries.size();
        int id=pixels.length==0?-1:slot(pixels);
        if (id>=0) pixels=palette.get(id);
        else if (pixels.length>0 && bytes+delta.length+uv.length+pixels.length+192>TOTAL) {
            limited=true;
            pixels=FilmPixels.NONE;
        }
        int refs=0;
        if (!tiles.fits(surface.layers().size()) || tiles.mask!=0 && delta.length+pixels.length+uv.length+tiles.weight>FilmPose.MAX) {
            damaged=true;
            tiles=FilmTiles.NONE;
        }
        if (tiles.mask!=0) {
            var canonical=tiles.slots.clone();
            int need=bytes+delta.length+uv.length+96+(id<0 && pixels.length>0?pixels.length+96:0);
            refs=112+Integer.bitCount(tiles.mask)*8;
            for (int i=0;i<canonical.length;i++) {
                var tile=canonical[i];
                if (tile==null) continue;
                int cached=slot(tile);
                if (cached>=0) canonical[i]=palette.get(cached);
                else for (int j=0;j<=i;j++) {
                    if (j==i) need+=tile.length+96;
                    else if (Arrays.equals(canonical[j],tile)) { canonical[i]=canonical[j];break; }
                }
            }
            if (need+refs>TOTAL) {
                limited=true;tiles=FilmTiles.NONE;refs=0;
            } else tiles=FilmTiles.of(canonical);
        }
        if (!track.add(start,end,delta,surface,pixels,uv,tiles)) return false;
        if (pixels.length>0 && id<0) store(pixels);
        for (var tile:tiles.slots) if (tile!=null && slot(tile)<0) {
            store(tile);
            tileBytes+=tile.length;
        }
        if (!surface.form().isEmpty()) forms.add(surface.form());
        if (track.entries.size()>n) {
            entries++;
            bytes+=delta.length+uv.length+96+refs;
            tileRefs+=Integer.bitCount(tiles.mask);
            uvBytes+=uv.length;
        }
        active.add(ref.key);
        changed=true;
        return true;
    }
    void load(Photo f) {
        offset=f.data.getInt("ArtOffset");
        damaged=f.data.getBoolean("PoseDamage");
        limited=f.data.getBoolean("PoseLimit");
        var library=f.data.getList(FilmPixels.KEY,7);
        for (var raw:f.data.getList(KEY,10)) {
            var group=(CompoundTag)raw;
            var ref=new Ref(group.getString("Key"),group.getInt("Take"));
            var template=base(f,ref.key);
            if (template==null || !ref.key.startsWith("e/") || template.layout()!=group.getInt("Layout") || ref.take<0) {
                damaged=true;continue;
            }
            for (var sample:group.getList("Poses",10)) {
                var row=(CompoundTag)sample;
                int t=row.getInt("T"),end=row.getInt("Last");
                var delta=row.getByteArray("XYZ");
                var uv=FilmUv.NONE;
                if (row.contains("UV") || row.contains("UvCheck")) {
                    uv=row.getByteArray("UV");
                    if (uv.length==0 || !row.contains("UvCheck",3) || Arrays.hashCode(uv)!=row.getInt("UvCheck")) {
                        damaged=true;
                        uv=FilmUv.NONE;
                    }
                }
                var form=row.getString("Form");
                var surface=form.isEmpty()?template:form.startsWith("v/")?base(f,form):null;
                var pixels=FilmPixels.NONE;
                if (row.contains("Pixel")) {
                    int id=row.getInt("Pixel");
                    if (id>=0 && id<library.size()) pixels=((ByteArrayTag)library.get(id)).getAsByteArray();
                    if (pixels.length==0 || pixels.length>FilmPose.MAX || !FilmPixels.bounded(pixels) ||
                            Arrays.hashCode(pixels)!=row.getInt("PixelCheck")) {
                        damaged=true;
                        pixels=FilmPixels.NONE;
                    }
                }
                var tiles=FilmTiles.NONE;
                if (surface!=null && row.contains("Tiles")) {
                    var table=row.getIntArray("Tiles");
                    tiles=FilmTiles.load(table,surface.layers().size(),id->id>=0 && id<library.size()?
                            ((ByteArrayTag)library.get(id)).getAsByteArray():null);
                    if (tiles.mask==0 || tiles.mask!=table[0]) damaged=true;
                }
                if (surface==null || t< -f.before() || end<t || end>f.end || FilmTint.offset(delta,surface.rest().length/12)<0 ||
                        row.getInt("Check")!=(Arrays.hashCode(delta)^form.hashCode()) ||
                        !add(ref,template,t,end,delta,surface,pixels,uv,tiles)) damaged=true;
                if (limited && bytes>=TOTAL-96) break;
            }
        }
        changed=damaged;
    }
    void save(CompoundTag data) {
        if (offset!=0) data.putInt("ArtOffset",offset);
        if (damaged) data.putBoolean("PoseDamage",true);
        if (limited) data.putBoolean("PoseLimit",true);
        if (!changed) return;
        var groups=new ListTag();
        for (var e:tracks.entrySet()) {
            var group=new CompoundTag();
            group.putString("Key",e.getKey().key);
            group.putInt("Take",e.getKey().take);
            group.putInt("Layout",e.getValue().base.layout());
            var poses=new ListTag();
            for (var span:e.getValue().entries.values()) {
                var row=new CompoundTag();
                row.putInt("T",span.start);row.putInt("Last",span.end);
                row.putByteArray("XYZ",span.delta);
                var form=span.surface.form();
                if (!form.isEmpty()) row.putString("Form",form);
                row.putInt("Check",Arrays.hashCode(span.delta)^form.hashCode());
                if (span.uv.length>0) {
                    row.putByteArray("UV",span.uv);
                    row.putInt("UvCheck",Arrays.hashCode(span.uv));
                }
                if (span.pixels.length>0) {
                    row.putInt("Pixel",slot(span.pixels));
                    row.putInt("PixelCheck",Arrays.hashCode(span.pixels));
                }
                if (span.tiles.mask!=0) row.putIntArray("Tiles",span.tiles.save(this::slot));
                poses.add(row);
            }
            group.put("Poses",poses);
            groups.add(group);
        }
        if (groups.isEmpty()) data.remove(KEY); else data.put(KEY,groups);
        if (palette.isEmpty()) data.remove(FilmPixels.KEY);
        else {
            var library=new ListTag();
            for (var pixels:palette) library.add(new ByteArrayTag(pixels));
            data.put(FilmPixels.KEY,library);
        }
        changed=false;
    }
    // Copies only retained samples. If the edit falls between observations, bake the exact cut pose.
    void cut(FilmMotion out,int from,int to) {
        out.offset=offset+from;
        out.limited=limited;out.damaged=damaged;
        for (var entry:tracks.entrySet()) {
            var ref=entry.getKey();
            var track=entry.getValue();
            out.bases.put(ref.key,track.base);
            var first=track.entries.floorEntry(from);
            if (first!=null && first.getValue().end<from) edge(out,ref,track,from,0);
            for (var span:track.entries.values()) {
                if (span.end<from) continue;
                if (span.start>to) break;
                out.add(ref,track.base,Math.max(0,span.start-from),Math.min(to,span.end)-from,span.delta,span.surface,span.pixels,span.uv,span.tiles);
            }
            var last=track.entries.floorEntry(to);
            if (last!=null && last.getValue().end<to) edge(out,ref,track,to,to-from);
        }
    }
    private static void edge(FilmMotion out,Ref ref,FilmPose.Track track,int t,int dst) {
        var p=track.at(t);
        if (p==null) return;
        var prior=track.entries.floorEntry(t).getValue();
        var surface=prior.surface;
        var colors=track.colorsAt(t);
        if (colors==null) return;
        var delta=FilmTint.attach(FilmPose.pack(p,surface.rest()),FilmTint.runs(colors),surface.tint());
        if (delta!=null) out.add(ref,track.base,dst,dst,delta,surface,prior.pixels,FilmUv.pack(track.uvAt(t)),prior.tiles);
        else out.limited=true;
    }
    void pruneForms(CompoundTag art) {
        for (var key:new ArrayList<>(art.getAllKeys()))
            if (key.startsWith("v/") && !forms.contains(key)) art.remove(key);
    }
    void describe(CompoundTag card) {
        if (!palette.isEmpty()) card.putInt("MotionPixels",palette.size());
        if (!forms.isEmpty()) card.putInt("MotionForms",forms.size());
        if (entries!=0) {
            int from=Integer.MAX_VALUE,to=Integer.MIN_VALUE;
            for (var track:tracks.values()) {
                from=Math.min(from,track.entries.firstKey());
                to=Math.max(to,track.entries.lastEntry().getValue().end);
            }
            card.putInt("MotionActors",active.size());
            card.putInt("MotionStart",from);
            card.putInt("MotionEnd",to);
        }
        if (damaged) card.putBoolean("PoseDamage",true);
        if (limited) card.putBoolean("PoseLimit",true);
    }
}
