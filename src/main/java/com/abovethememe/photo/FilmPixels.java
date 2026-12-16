package com.abovethememe.photo;

import java.nio.ByteBuffer;
import java.util.*;
import java.util.zip.*;

/** Per-material changes relative to a known appearance, never to the previous frame.
 * A null slot is a regular resource which does not need a live pixel sample. */
final class FilmPixels {
    static final String KEY="FilmPixels";
    static final byte[] NONE=new byte[0];
    static final int LAYERS=16; // low four bits of a rectangle header
    static final int MAX=65536*4+LAYERS*5;
    private record Box(int slot,int x,int y,int w,int h,FilmArt.Ink image) {}

    // Fit the live layer to the size the appearance actually retained after sharing its texture budget.
    private static FilmArt.Ink fit(FilmArt.Ink image,FilmArt.Ink target) {
        int w=target.width(),h=target.height();
        if (image.width()==w && image.height()==h) return image;
        int[] pixels=new int[w*h];
        for (int y=0;y<h;y++) for (int x=0;x<w;x++)
            pixels[y*w+x]=image.rgba()[y*image.height()/h*image.width()+x*image.width()/w];
        return new FilmArt.Ink(w,h,pixels);
    }

    static byte[] encode(List<FilmArt.Ink> base,List<FilmArt.Ink> live,int limit) {
        return encode(base,live,limit,false);
    }
    static byte[] preview(List<FilmArt.Ink> base,List<FilmArt.Ink> live,int limit) {
        return encode(base,live,limit,true);
    }
    private static int tiles(int n,int step) { return (n+step-1)/step; }
    private static byte[] encode(List<FilmArt.Ink> base,List<FilmArt.Ink> live,int limit,boolean preview) {
        if (live.isEmpty()) return NONE;
        if (base.size()!=live.size() || live.size()>LAYERS) return null;
        var boxes=new ArrayList<Box>();
        int raw=0;
        for (int slot=0;slot<live.size();slot++) {
            var rest=base.get(slot);
            if (live.get(slot)==null) continue;
            if (rest==null) return null;
            var image=fit(live.get(slot),rest);
            if (Arrays.equals(rest.rgba(),image.rgba())) continue;
            int w=rest.width(),x0=w,y0=rest.height(),x1=0,y1=0;
            for (int i=0;i<rest.rgba().length;i++) if (rest.rgba()[i]!=image.rgba()[i]) {
                int x=i%w,y=i/w;
                x0=Math.min(x0,x);x1=Math.max(x1,x);
                y0=Math.min(y0,y);y1=Math.max(y1,y);
            }
            var box=new Box(slot,x0,y0,x1-x0+1,y1-y0+1,image);
            boxes.add(box);
            raw+=5+box.w*box.h*4;
        }
        if (raw==0) return NONE;
        if (raw>MAX || limit<=4) return null;
        // If a noisy layer could not fit losslessly, send the changed rectangle at a lower resolution.
        // The rest of the image remains identical, including unrelated high-resolution materials.
        int shift=0;
        if (preview) {
            do {
                int step=1<<++shift;
                raw=0;
                for (var b:boxes) raw+=5+tiles(b.w,step)*tiles(b.h,step)*4;
            } while (shift<8 && raw+32>limit);
            if (raw+4>limit) return null;
        }
        var data=ByteBuffer.allocate(raw);
        for (var b:boxes) {
            data.put((byte)(b.slot|shift<<4)).put((byte)b.x).put((byte)b.y).put((byte)(b.w-1)).put((byte)(b.h-1));
            var rest=base.get(b.slot);
            int step=1<<shift;
            for (int y=0;y<b.h;y+=step) for (int x=0;x<b.w;x+=step) {
                int i=(b.y+Math.min(y+step/2,b.h-1))*rest.width()+b.x+Math.min(x+step/2,b.w-1);
                data.putInt(shift==0?rest.rgba()[i]^b.image.rgba()[i]:b.image.rgba()[i]);
            }
        }
        return pack(data,limit);
    }
    static byte[] pack(ByteBuffer data,int limit) {
        int raw=data.capacity();
        if (limit<=4 || raw<9 || raw>MAX) return null;
        var zip=new Deflater(Deflater.BEST_SPEED);
        try {
            zip.setInput(data.array());zip.finish();
            var out=new byte[Math.min(limit,raw+512)];
            ByteBuffer.wrap(out).putInt(raw);
            int used=zip.deflate(out,4,out.length-4);
            return zip.finished()?Arrays.copyOf(out,used+4):null;
        } finally { zip.end(); }
    }

    static boolean bounded(byte[] bytes) {
        if (bytes.length==0) return true;
        if (bytes.length<5 || bytes.length>MAX+512) return false;
        int n=ByteBuffer.wrap(bytes).getInt();
        return n>=9 && n<=MAX;
    }
    static List<FilmArt.Ink> decode(List<FilmArt.Ink> base,byte[] bytes) {
        return read(base,bytes,true);
    }
    static boolean valid(List<FilmArt.Ink> base,byte[] bytes) {
        return read(base,bytes,false)!=null;
    }
    static ByteBuffer unpack(byte[] bytes) {
        if (bytes.length==0 || !bounded(bytes)) return null;
        int n=ByteBuffer.wrap(bytes).getInt();
        var data=ByteBuffer.allocate(n+1);
        var zip=new Inflater();
        try {
            zip.setInput(bytes,4,bytes.length-4);
            if (zip.inflate(data.array())!=n || !zip.finished() || zip.getRemaining()!=0) return null;
        } catch (DataFormatException invalid) { return null; }
        finally { zip.end(); }
        data.limit(n);
        return data;
    }
    private static List<FilmArt.Ink> read(List<FilmArt.Ink> base,byte[] bytes,boolean render) {
        if (bytes.length==0) return base;
        var data=unpack(bytes);
        if (data==null) return null;
        var result=render?new ArrayList<>(base):base;
        int prev=-1;
        while (data.hasRemaining()) {
            if (data.remaining()<5) return null;
            int flags=data.get()&255,slot=flags&15,shift=flags>>>4,x0=data.get()&255,y0=data.get()&255;
            int w=1+(data.get()&255),h=1+(data.get()&255);
            if (slot<=prev || slot>=base.size() || shift>8) return null;
            int step=1<<shift,stride=tiles(w,step);
            int length=stride*tiles(h,step)*4;
            if (data.remaining()<length) return null;
            prev=slot;
            var rest=base.get(slot);
            if (rest==null || x0+w>rest.width() || y0+h>rest.height()) return null;
            if (!render) { data.position(data.position()+length); continue; }
            var pixels=rest.rgba().clone();
            if (shift==0) {
                for (int y=y0;y<y0+h;y++) for (int x=x0;x<x0+w;x++)
                    pixels[y*rest.width()+x]^=data.getInt();
            } else {
                int start=data.position();
                for (int y=0;y<h;y++) for (int x=0;x<w;x++)
                    pixels[(y0+y)*rest.width()+x0+x]=data.getInt(start+4*((y>>shift)*stride+(x>>shift)));
                data.position(start+length);
            }
            result.set(slot,new FilmArt.Ink(rest.width(),rest.height(),pixels));
        }
        return result;
    }
}
