package com.abovethememe.photo;

import java.util.*;
import net.minecraft.nbt.CompoundTag;

/** Short, bidirectional window. Decode only the two observations bounding the current frame. */
final class FilmWindow {
    static final int COUNT=96;
    record Stamp(FilmMotion.Ref ref,int start) {}
    record Blend(short[] a,short[] b,float alpha,String form,int[] from,int[] to,byte[] pixels,short[] uv,short[] travel,FilmTiles tiles) {
        float coord(int i) { return a[i]+(b[i]-a[i])*alpha; }
        int color(int i) { return FilmTint.mix(from[i],to[i],alpha); }
        float shift(int i) { return FilmUv.offset(uv,i)+(travel==null?0:FilmUv.offset(travel,i)*alpha); }
    }
    private static final class Sample {
        final int start,end;
        final byte[] data,pixels,uv;
        final FilmPose.Base surface;
        final FilmTiles tiles;
        short[] decoded;
        short[] offset,travel,destination;
        int[] colors;
        boolean tried;
        Sample(int start,int end,byte[] data,FilmPose.Base surface,byte[] pixels,byte[] uv,FilmTiles tiles) {
            this.start=start;this.end=end;this.data=data;this.surface=surface;
            this.pixels=pixels;
            this.uv=uv;
            this.tiles=tiles;
        }
        short[] read() {
            if (!tried) {
                tried=true;decoded=surface.decode(data);
                offset=surface.uv().decode(uv);
                if (decoded!=null) colors=FilmTint.colors(surface,data);
            }
            return decoded;
        }
        Blend blend(Sample other,float alpha) {
            if (other!=this && destination!=other.offset) {
                destination=other.offset;
                travel=surface.uv().steps(offset,destination);
            }
            return new Blend(decoded,other.decoded,alpha,surface.form(),colors,other.colors,pixels,offset,other==this?null:travel,tiles);
        }
    }
    private final Set<Stamp> queue=new LinkedHashSet<>();
    private final Map<Integer,byte[]> palette=new LinkedHashMap<>();
    private final FilmTiles.Receiver tiles=new FilmTiles.Receiver();
    private final Map<FilmMotion.Ref,NavigableMap<Integer,Sample>> tracks=new HashMap<>();
    void accept(CompoundTag packet,FilmPose.Base base) {
        int start=packet.getInt("T"),end=packet.getInt("Last");
        var bytes=packet.getByteArray("XYZ");
        if (start>end || bytes.length==0 || bytes.length>FilmPose.MAX || packet.getInt("Layout")!=base.layout()) return;
        var ref=new FilmMotion.Ref(packet.getString("Key"),packet.getInt("Take"));
        var map=tracks.computeIfAbsent(ref,k->new TreeMap<>());
        byte[] pixels=FilmPixels.NONE;
        if (packet.contains("Pixel")) {
            int id=packet.getInt("Pixel");
            if (packet.contains("Pixels")) {
                var data=packet.getByteArray("Pixels");
                if (data.length<=FilmPose.MAX && FilmPixels.bounded(data)) palette.put(id,data);
                if (palette.size()>COUNT) palette.remove(palette.keySet().iterator().next());
            }
            pixels=palette.getOrDefault(id,FilmPixels.NONE);
        }
        var uv=packet.getByteArray("UV");
        if (uv.length+bytes.length+pixels.length>FilmPose.MAX || !base.uv().valid(uv)) uv=FilmUv.NONE;
        var sprites=tiles.read(packet.getByteArray("Tiles"),FilmPose.MAX-bytes.length-pixels.length-uv.length);
        if (sprites==null || !sprites.fits(base.layers().size())) sprites=FilmTiles.NONE;
        map.put(start,new Sample(start,end,bytes,base,pixels,uv,sprites));
        queue.add(new Stamp(ref,start));
        if (queue.size()>COUNT) {
            var stamp=queue.iterator().next();
            queue.remove(stamp);
            var old=tracks.get(stamp.ref);
            old.remove(stamp.start);
            if (old.isEmpty()) tracks.remove(stamp.ref);
        }
    }
    Blend sample(FilmMotion.Ref ref,float time,int low,int high) {
        var map=tracks.get(ref);
        if (map==null || time<low || time>high) return null;
        int t=(int)Math.floor(time);
        var left=map.floorEntry(t);
        if (left==null || left.getValue().end<low) return null;
        var a=left.getValue();
        if (time-a.end>FilmPose.STEP) return null;
        var points=a.read();
        if (points==null) return null;
        if (time<=a.end) return a.blend(a,0);
        var right=map.higherEntry(t);
        if (right==null || right.getKey()>high || right.getKey()-a.end>FilmPose.STEP ||
                right.getValue().surface!=a.surface) return a.blend(a,0);
        var next=right.getValue();
        return next.read()==null?null:a.blend(next,(time-a.end)/(right.getKey()-a.end));
    }
}
