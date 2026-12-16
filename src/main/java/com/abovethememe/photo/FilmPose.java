package com.abovethememe.photo;

import java.util.*;
import java.util.zip.*;

/** Fixed point XYZ in the same order and units as the last art frame. No model code or private state. */
final class FilmPose {
    static final int STEP=3, MAX=FilmArt.PART-256;
    static List<FilmArt.Quad> base(FilmArt art) {
        return art.frames().get(art.frames().size()-1).faces();
    }
    static int layout(List<FilmArt.Quad> faces) {
        // Ignore positions. A changed material index, UV order or number of vertices starts a new surface.
        int hash=faces.size();
        for (var f:faces) {
            hash=31*hash+f.material();
            for (int i=3;i<20;i+=5) hash=31*(31*hash+f.points()[i])+f.points()[i+1];
        }
        return hash;
    }
    static short[] xyz(List<FilmArt.Quad> faces) {
        var values=new short[faces.size()*12];
        int index=0;
        for (var face:faces) for (int j=0;j<20;j+=5) {
            System.arraycopy(face.points(),j,values,index,3);
            index+=3;
        }
        return values;
    }
    static short[] between(short[] a,short[] b,float alpha) {
        if (a==b || alpha<=0) return a;
        if (alpha>=1) return b;
        short[] out=new short[a.length];
        for (int i=0;i<out.length;i++) out[i]=(short)Math.round(a[i]+(b[i]-a[i])*alpha);
        return out;
    }
    // A random seek needs one base and two independently decodable poses. Never chain across a missing frame.
    static byte[] pack(short[] point,short[] rest) {
        if (point.length==0 || point.length>FilmArt.QUADS*12 || rest!=null && rest.length!=point.length) return null;
        var raw=new byte[point.length*2];
        boolean changed=false;
        for (int i=0;i<point.length;i++) {
            int d=point[i]-(rest==null?0:rest[i]);
            if (d!=0) changed=true;
            raw[i*2]=(byte)d;
            raw[i*2+1]=(byte)(d>>8);
        }
        if (!changed) return new byte[]{0};
        var zip=new Deflater(Deflater.BEST_SPEED);
        try {
            zip.setInput(raw);zip.finish();
            byte[] buffer=new byte[Math.min(MAX,raw.length+128)];
            int used=zip.deflate(buffer);
            return zip.finished()?Arrays.copyOf(buffer,used):null;
        } finally { zip.end(); }
    }
    static short[] unpack(byte[] data,int n,short[] rest) {
        if (n<1 || n>FilmArt.QUADS*12 || data.length==0 || data.length>MAX || rest!=null && rest.length!=n) return null;
        if (data.length==1 && data[0]==0) return rest==null?new short[n]:rest;
        var zip=new Inflater();
        try {
            zip.setInput(data);
            var raw=new byte[n*2+1];
            if (zip.inflate(raw)!=n*2 || !zip.finished() || zip.getRemaining()!=0) return null;
            var point=new short[n];
            for (int i=0;i<n;i++) {
                int delta=(raw[i*2]&255)|(raw[i*2+1]<<8);
                point[i]=(short)((rest==null?0:rest[i])+delta);
            }
            return point;
        } catch (DataFormatException bad) { return null; }
        finally { zip.end(); }
    }

    record Base(int layout,short[] rest,String form,byte[] tint,List<FilmArt.Ink> layers,FilmUv uv) {
        Base(FilmArt art) { this(art,""); }
        Base(FilmArt art,String form) {
            this(FilmPose.layout(base(art)),xyz(base(art)),form,FilmTint.runs(base(art)),art.ink(),new FilmUv(base(art)));
        }
        short[] decode(byte[] bytes) {
            int skip=FilmTint.offset(bytes,rest.length/12);
            if (skip<0) return null;
            return unpack(skip==0?bytes:Arrays.copyOfRange(bytes,skip,bytes.length),rest.length,rest);
        }
    }
    static final class Span {
        final int start,end;
        final byte[] delta,pixels,uv;
        final Base surface;
        final FilmTiles tiles;
        Span(int start,int end,byte[] delta,Base surface,byte[] pixels,byte[] uv,FilmTiles tiles) {
            this.start=start;this.end=end;this.delta=delta;this.surface=surface;this.pixels=pixels;
            this.uv=uv;this.tiles=tiles;
        }
    }
    static final class Track {
        final Base base;
        final NavigableMap<Integer,Span> entries=new TreeMap<>();
        Track(Base base) { this.base=base; }

        // Adjacent identical samples, including a completely still actor, share one interval.
        boolean add(int start,int end,byte[] delta,Base surface) {
            return add(start,end,delta,surface,FilmPixels.NONE);
        }
        boolean add(int start,int end,byte[] delta,Base surface,byte[] pixels) {
            return add(start,end,delta,surface,pixels,FilmUv.NONE);
        }
        boolean add(int start,int end,byte[] delta,Base surface,byte[] pixels,byte[] uv) {
            return add(start,end,delta,surface,pixels,uv,FilmTiles.NONE);
        }
        boolean add(int start,int end,byte[] delta,Base surface,byte[] pixels,byte[] uv,FilmTiles tiles) {
            if (end<start || delta==null || delta.length==0 || delta.length>MAX || pixels.length>MAX) return false;
            var left=entries.floorEntry(start);
            var right=entries.higherEntry(start);
            if (right!=null && end>=right.getKey()) return false;
            if (left!=null) {
                var prior=left.getValue();
                if (prior.end>=start) return false;
                if (start-prior.end<=STEP && surface==prior.surface && Arrays.equals(prior.delta,delta) &&
                        Arrays.equals(prior.pixels,pixels) && Arrays.equals(prior.uv,uv) && prior.tiles.same(tiles)) {
                    entries.put(prior.start,new Span(prior.start,end,prior.delta,surface,prior.pixels,prior.uv,prior.tiles));
                    return true;
                }
            }
            entries.put(start,new Span(start,end,delta,surface,pixels,uv,tiles));
            return true;
        }
        // Source time, even when the clip starts inside an interpolation interval.
        short[] uvAt(int tick) {
            var left=entries.floorEntry(tick);
            if (left==null) return null;
            var a=left.getValue();
            var uv=a.surface.uv();
            var current=uv.decode(a.uv);
            if (tick<=a.end) return current;
            var next=entries.higherEntry(tick);
            if (next==null || next.getKey()-a.end>STEP) return null;
            var b=next.getValue();
            if (a.surface!=b.surface) return current;
            return uv.between(current,uv.decode(b.uv),(tick-a.end)/(float)(b.start-a.end));
        }
        int[] colorsAt(int tick) {
            var left=entries.floorEntry(tick);
            if (left==null) return null;
            var a=left.getValue();
            var colors=FilmTint.colors(a.surface,a.delta);
            if (tick<=a.end || colors==null) return colors;
            var next=entries.higherEntry(tick);
            if (next==null || next.getKey()-a.end>STEP) return null;
            var b=next.getValue();
            if (a.surface!=b.surface) return colors;
            var target=FilmTint.colors(b.surface,b.delta);
            if (target==null) return null;
            float alpha=(tick-a.end)/(float)(b.start-a.end);
            for (int i=0;i<colors.length;i++) colors[i]=FilmTint.mix(colors[i],target[i],alpha);
            return colors;
        }
        short[] at(int tick) {
            var left=entries.floorEntry(tick);
            if (left==null) return null;
            var a=left.getValue();
            if (a.end>=tick) return a.surface.decode(a.delta);
            var next=entries.higherEntry(tick);
            if (next==null || next.getKey()-a.end>STEP) return null;
            var b=next.getValue();
            var p=a.surface.decode(a.delta);
            // Appearance is discrete even when the two sets of vertices have the same length.
            if (a.surface!=b.surface) return p;
            var q=b.surface.decode(b.delta);
            return p==null || q==null?null:between(p,q,(tick-a.end)/(float)(b.start-a.end));
        }
    }
}
