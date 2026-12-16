package com.abovethememe.photo;

import java.util.*;
import net.minecraft.nbt.CompoundTag;

/** Short, bidirectional window. Decode only the two observations bounding the current frame. */
final class FilmWindow {
    static final int COUNT=96;
    record Stamp(FilmMotion.Ref ref,int start) {}
    record Blend(short[] a,short[] b,float alpha) {
        float coord(int i) { return a[i]+(b[i]-a[i])*alpha; }
    }
    private static final class Sample {
        final int start,end;
        final byte[] data;
        short[] decoded;
        boolean tried;
        Sample(int start,int end,byte[] data) { this.start=start;this.end=end;this.data=data; }
        short[] read(FilmPose.Base base) {
            if (!tried) { tried=true;decoded=base.decode(data); }
            return decoded;
        }
    }
    private final Set<Stamp> queue=new LinkedHashSet<>();
    private final Map<FilmMotion.Ref,NavigableMap<Integer,Sample>> tracks=new HashMap<>();
    void accept(CompoundTag packet,FilmPose.Base base) {
        int start=packet.getInt("T"),end=packet.getInt("Last");
        var bytes=packet.getByteArray("XYZ");
        if (start>end || bytes.length==0 || bytes.length>FilmPose.MAX || packet.getInt("Layout")!=base.layout()) return;
        var ref=new FilmMotion.Ref(packet.getString("Key"),packet.getInt("Take"));
        var map=tracks.computeIfAbsent(ref,k->new TreeMap<>());
        map.put(start,new Sample(start,end,bytes));
        queue.add(new Stamp(ref,start));
        if (queue.size()>COUNT) {
            var stamp=queue.iterator().next();
            queue.remove(stamp);
            var old=tracks.get(stamp.ref);
            old.remove(stamp.start);
            if (old.isEmpty()) tracks.remove(stamp.ref);
        }
    }
    Blend sample(FilmMotion.Ref ref,FilmPose.Base base,float time,int low,int high) {
        var map=tracks.get(ref);
        if (map==null || time<low || time>high) return null;
        int t=(int)Math.floor(time);
        var left=map.floorEntry(t);
        if (left==null || left.getValue().end<low) return null;
        var a=left.getValue();
        if (time-a.end>FilmPose.STEP) return null;
        var points=a.read(base);
        if (points==null) return null;
        if (time<=a.end) return new Blend(points,points,0);
        var right=map.higherEntry(t);
        if (right==null || right.getKey()>high || right.getKey()-a.end>FilmPose.STEP)
            return new Blend(points,points,0);
        var next=right.getValue().read(base);
        return next==null?null:new Blend(points,next,(time-a.end)/(right.getKey()-a.end));
    }
}
