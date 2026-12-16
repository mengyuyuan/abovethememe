package com.abovethememe.photo;

import java.nio.ByteBuffer;
import java.util.*;

/** Translations in 1/16384 texture units. All runs are relative to one immutable mesh. */
final class FilmUv {
    static final byte[] NONE=new byte[0];
    private static final short[] ZERO=new short[0];
    static final int UNIT=16384;
    private final short[] origin,extent;

    FilmUv(List<FilmArt.Quad> mesh) {
        origin=origins(mesh);
        extent=new short[origin.length];
        for (int i=0;i<mesh.size();i++) {
            var p=mesh.get(i).points();
            for (int axis=0;axis<2;axis++) {
                int low=p[3+axis],high=low;
                for (int j=8+axis;j<20;j+=5) { low=Math.min(low,p[j]);high=Math.max(high,p[j]); }
                extent[2*i+axis]=(short)Math.min(UNIT,high-low);
            }
        }
    }
    static short[] origins(List<FilmArt.Quad> mesh) {
        var a=new short[mesh.size()*2];
        for (int i=0;i<mesh.size();i++) System.arraycopy(mesh.get(i).points(),3,a,2*i,2);
        return a;
    }
    int size() { return origin.length; }
    int origin(int i) { return origin[i]; }
    // Only remove the translation. Vertex order, UV edges, folds and material order remain significant.
    static int shape(List<FilmArt.Quad> faces) {
        int h=faces.size();
        for (var face:faces) {
            var p=face.points();
            h=h*31+face.material();
            for (int j=8;j<20;j+=5) h=(31*h+p[j]-p[3])*31+p[j+1]-p[4];
        }
        return h;
    }
    static boolean same(List<FilmArt.Quad> a,List<FilmArt.Quad> b) {
        if (a.size()!=b.size()) return false;
        for (int i=0;i<a.size();i++) {
            var x=a.get(i);var y=b.get(i);
            if (x.material()!=y.material()) return false;
            var p=x.points();var q=y.points();
            int u=q[3]-p[3],v=q[4]-p[4];
            for (int j=8;j<20;j+=5) if (q[j]-p[j]!=u || q[j+1]-p[j+1]!=v) return false;
        }
        return true;
    }
    static byte[] capture(short[] anchor,List<FilmArt.Quad> mesh) {
        short[] delta=null;
        for (int i=0;i<mesh.size();i++) {
            var p=mesh.get(i).points();
            if (p[3]==anchor[i*2] && p[4]==anchor[i*2+1]) continue;
            if (delta==null) delta=new short[anchor.length];
            delta[2*i]=(short)(p[3]-anchor[2*i]);
            delta[2*i+1]=(short)(p[4]-anchor[2*i+1]);
        }
        return delta==null?NONE:pack(delta);
    }
    byte[] rebase(short[] anchor,byte[] data) {
        if (Arrays.equals(anchor,origin)) return data;
        short[] d=decode(data);
        if (d.length==0) d=new short[origin.length];
        for (int i=0;i<d.length;i++) d[i]=(short)(anchor[i]+d[i]-origin[i]);
        return pack(d);
    }
    // Exclusive end face, signed U, signed V. A whole scrolling layer is one six-byte run.
    static byte[] pack(short[] d) {
        int runs=0;
        for (int i=0;i<d.length;i+=2) if (i==0 || d[i]!=d[i-2] || d[i+1]!=d[i-1]) runs++;
        if (runs==0 || runs==1 && d[0]==0 && d[1]==0) return NONE;
        var bytes=ByteBuffer.allocate(runs*6);
        for (int i=0;i<d.length;i+=2) {
            if (i+2<d.length && d[i]==d[i+2] && d[i+1]==d[i+3]) continue;
            bytes.putShort((short)(i/2+1)).putShort(d[i]).putShort(d[i+1]);
        }
        return bytes.array();
    }
    boolean valid(byte[] data) {
        if (data.length==0) return true;
        if (data.length%6!=0 || data.length>origin.length*3) return false;
        int end=0;
        for (int k=0;k<data.length;k+=6) {
            int next=(data[k]&255)*256+(data[k+1]&255);
            if (next<=end) return false;
            end=next;
        }
        return end*2==origin.length;
    }
    short[] decode(byte[] data) {
        if (data.length==0 || !valid(data)) return ZERO;
        var out=new short[origin.length];
        var src=ByteBuffer.wrap(data);
        int pos=0;
        while (src.hasRemaining()) {
            int end=src.getShort()*2;
            short u=src.getShort(),v=src.getShort();
            while (pos<end) { out[pos++]=u;out[pos++]=v; }
        }
        return out;
    }
    static int offset(short[] d,int i) { return d.length==0?0:d[i]; }
    // Small displacements scroll. A jump to another cell holds the previous cell on BOTH axes.
    // A full texture can wrap around the seam, a sprite inside an atlas cannot.
    private int step(short[] a,short[] b,int i) {
        int diff=(short)(offset(b,i)-offset(a,i));
        if (extent[i]==UNIT && Math.abs(diff)>UNIT*3/4) diff=Math.floorMod(diff+UNIT/2,UNIT)-UNIT/2;
        return diff;
    }
    short[] steps(short[] a,short[] b) {
        if (a==b || Arrays.equals(a,b)) return ZERO;
        short[] travel=new short[origin.length];
        for (int i=0;i<travel.length;i+=2) {
            int u=step(a,b,i),v=step(a,b,i+1);
            if (Math.abs(u)>Math.min(UNIT/4,extent[i]/2) || Math.abs(v)>Math.min(UNIT/4,extent[i+1]/2)) continue;
            travel[i]=(short)u;travel[i+1]=(short)v;
        }
        return travel;
    }
    short[] between(short[] a,short[] b,float alpha) {
        if (alpha<=0) return a;
        if (alpha>=1) return b;
        var d=steps(a,b);
        if (d.length==0) return a;
        for (int i=0;i<d.length;i++) d[i]=(short)Math.round(offset(a,i)+d[i]*alpha);
        return d;
    }
}
