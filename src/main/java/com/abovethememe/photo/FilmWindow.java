package com.abovethememe.photo;

import java.util.*;
import net.minecraft.nbt.CompoundTag;

/** Short, bidirectional window. Decode only the two observations bounding the current frame. */
final class FilmWindow {
    static final int COUNT=96;
    record Stamp(FilmMotion.Ref ref,int start) {}
    record Blend(short[] a,short[] b,float alpha,String form,int[] from,int[] to,byte[] pixels) {
        float coord(int i) { return a[i]+(b[i]-a[i])*alpha; }
        int color(int i) { return FilmTint.mix(from[i],to[i],alpha); }
    }
    private static final class Sample {
        final int start,end;
        final byte[] data,pixels;
        final FilmPose.Base surface;
        short[] decoded;
        int[] colors;
        boolean tried;
        Sample(int start,int end,byte[] data,FilmPose.Base surface,byte[] pixels) {
            this.start=start;this.end=end;this.data=data;this.surface=surface;
            this.pixels=pixels;
        }
        short[] read() {
            if (!tried) {
                tried=true;decoded=surface.decode(data);
                if (decoded!=null) colors=FilmTint.colors(surface,data);
            }
            return decoded;
        }
    }
    private final Set<Stamp> queue=new LinkedHashSet<>();
    private final Map<Integer,byte[]> palette=new LinkedHashMap<>();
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
        map.put(start,new Sample(start,end,bytes,base,pixels));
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
        var form=a.surface.form();
        if (time<=a.end) return new Blend(points,points,0,form,a.colors,a.colors,a.pixels);
        var right=map.higherEntry(t);
        if (right==null || right.getKey()>high || right.getKey()-a.end>FilmPose.STEP ||
                right.getValue().surface!=a.surface) return new Blend(points,points,0,form,a.colors,a.colors,a.pixels);
        var next=right.getValue().read();
        return next==null?null:new Blend(points,next,(time-a.end)/(right.getKey()-a.end),form,a.colors,right.getValue().colors,a.pixels);
    }
}
