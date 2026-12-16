package com.abovethememe.photo;

import java.nio.ByteBuffer;
import java.util.*;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

/** Complete animated sprite frames. The same image can occupy different slots and
 * have different shutter images. Only its binding to a pose carries a slot number. */
final class FilmTiles {
    static final FilmTiles NONE=new FilmTiles(new byte[0][]);
    final byte[][] slots;
    final int mask,weight;
    private FilmTiles(byte[][] slots) {
        this.slots=slots;
        int occupied=0,bytes=0;
        for (int i=0;i<slots.length;i++) if (slots[i]!=null) {
            occupied|=1<<i;
            bytes+=6+slots[i].length;
        }
        mask=occupied;
        weight=occupied==0?0:2+bytes; // largest wire size, with all images inlined
    }
    static FilmTiles of(byte[][] data) {
        var set=new FilmTiles(data);
        return set.mask==0?NONE:set;
    }
    boolean same(FilmTiles other) {
        return this==other || mask==other.mask && Arrays.deepEquals(slots,other.slots);
    }
    boolean fits(int layers) {
        if (mask==0) return true;
        if (layers>FilmPixels.LAYERS || mask<0 || mask>=(1<<layers) || weight>FilmPose.MAX) return false;
        int raw=0;
        for (var tile:slots) if (tile!=null) {
            if (tile.length<5 || !FilmPixels.bounded(tile)) return false;
            raw+=ByteBuffer.wrap(tile).getInt()-5;
        }
        return raw<=65536*4;
    }
    static byte[] pack(FilmArt.Ink tile) {
        int w=tile.width(),h=tile.height();
        if (w<1 || w>256 || h<1 || h>256 || w*h!=tile.rgba().length) return null;
        var data=ByteBuffer.allocate(5+w*h*4);
        data.put((byte)-1).putShort((short)w).putShort((short)h);
        data.asIntBuffer().put(tile.rgba());
        return FilmPixels.pack(data,FilmPose.MAX-8);
    }
    static FilmArt.Ink image(byte[] bytes) {
        var data=FilmPixels.unpack(bytes);
        if (data==null || data.get()!=-1) return null;
        int w=data.getShort(),h=data.getShort();
        if (w<1 || w>256 || h<1 || h>256 || w*h*4!=data.remaining()) return null;
        int[] rgba=new int[w*h];
        data.asIntBuffer().get(rgba);
        return new FilmArt.Ink(w,h,rgba);
    }
    // Preserve the old rectangle codec for the other layers, including sparse dynamic textures.
    List<FilmArt.Ink> select(List<FilmArt.Ink> base,boolean include) {
        if (mask==0 || base==null) return base;
        var out=new ArrayList<>(base);
        for (int i=0;i<slots.length;i++) if (slots[i]!=null) {
            var tile=include?image(slots[i]):null;
            if (include && tile==null) return null;
            out.set(i,tile);
        }
        return out;
    }

    /** Count compressed bytes once in the observer ring. Release exactly when the last frame expires. */
    static final class Pool {
        private static final class Entry {
            final byte[] data;
            int refs;
            Entry(byte[] data) { this.data=data; }
        }
        private final Map<ByteBuffer,Entry> held=new HashMap<>();
        int bytes;
        void clear() { held.clear();bytes=0; }
        FilmTiles retain(FilmTiles set) {
            if (set.mask==0) return NONE;
            var refs=set.slots.clone();
            for (int i=0;i<refs.length;i++) if (refs[i]!=null) {
                var key=ByteBuffer.wrap(refs[i]);
                var entry=held.computeIfAbsent(key,b->new Entry(b.array()));
                if (entry.refs++==0) bytes+=128+entry.data.length;
                refs[i]=entry.data;
            }
            return new FilmTiles(refs);
        }
        void release(FilmTiles set) {
            for (var tile:set.slots) if (tile!=null) {
                var key=ByteBuffer.wrap(tile);
                if (--held.get(key).refs==0) {
                    held.remove(key);
                    bytes-=128+tile.length;
                }
            }
        }
    }

    // The library also holds legacy rectangle payloads. A checksum includes the destination
    // material so a corrupt binding cannot quietly put a decal on a different part of the body.
    int[] save(ToIntFunction<byte[]> id) {
        int[] table=new int[1+2*Integer.bitCount(mask)];
        table[0]=mask;
        for (int i=0,k=1;i<slots.length;i++) if (slots[i]!=null) {
            table[k++]=id.applyAsInt(slots[i]);
            table[k++]=Arrays.hashCode(slots[i])^i;
        }
        return table;
    }
    static FilmTiles load(int[] table,int layers,IntFunction<byte[]> lookup) {
        if (table.length==0 || table[0]<=0 || table[0]>=(1<<Math.min(layers,FilmPixels.LAYERS)) ||
                table.length!=1+2*Integer.bitCount(table[0])) return NONE;
        var data=new byte[FilmPixels.LAYERS][];
        for (int i=0,k=1;i<data.length;i++) if ((table[0]&(1<<i))!=0) {
            var bytes=lookup.apply(table[k++]);
            int check=table[k++]^i;
            if (bytes!=null && bytes.length>0 && bytes.length<=FilmPose.MAX && FilmPixels.bounded(bytes)
                    && Arrays.hashCode(bytes)==check) data[i]=bytes;
        }
        return of(data);
    }

    // A dictionary belongs to one exposure (upload) or one viewer's photo (download).
    // Assign increasing IDs, never infer a tile from the previous point on the timeline.
    private static final int CACHE=128<<10;
    static final class Sender {
        private final Map<ByteBuffer,Integer> ids=new LinkedHashMap<>();
        private int next=1,used;
        byte[] write(FilmTiles tiles) {
            if (tiles.mask==0) return FilmPixels.NONE;
            var out=ByteBuffer.allocate(tiles.weight);
            out.putShort((short)tiles.mask);
            for (var tile:tiles.slots) if (tile!=null) {
                var key=ByteBuffer.wrap(tile);
                var id=ids.get(key);
                if (id!=null) { out.putInt(id); continue; }
                ids.put(key,next);
                out.putInt(-next++).putShort((short)tile.length).put(tile);
                used+=tile.length;
                while (used>CACHE || ids.size()>FilmWindow.COUNT) {
                    var oldest=ids.keySet().iterator();
                    used-=oldest.next().remaining();
                    oldest.remove();
                }
            }
            return out.hasRemaining()?Arrays.copyOf(out.array(),out.position()):out.array();
        }
    }
    static final class Receiver {
        private final Map<Integer,byte[]> data=new LinkedHashMap<>();
        private int used;
        FilmTiles read(byte[] wire,int limit) {
            if (wire.length==0) return NONE;
            if (wire.length<6 || wire.length>limit || wire.length>FilmPose.MAX) return null;
            var in=ByteBuffer.wrap(wire);
            int mask=in.getShort()&65535;
            if (mask==0) return null;
            var refs=new byte[FilmPixels.LAYERS][];
            Map<Integer,byte[]> pending=null;
            int weight=2,raw=0;
            for (int i=0;i<refs.length;i++) if ((mask&(1<<i))!=0) {
                if (in.remaining()<4) return null;
                int id=in.getInt();
                if (id==0 || id==Integer.MIN_VALUE) return null;
                if (id<0) {
                    if (in.remaining()<2) return null;
                    int n=in.getShort()&65535;
                    if (n<5 || n>in.remaining()) return null;
                    var tile=new byte[n];
                    in.get(tile);
                    if (!FilmPixels.bounded(tile) || raw+ByteBuffer.wrap(tile).getInt()-5>65536*4 || image(tile)==null) return null;
                    if (pending==null) pending=new LinkedHashMap<>();
                    if (pending.put(-id,tile)!=null) return null;
                    refs[i]=tile;
                } else refs[i]=pending==null?data.get(id):pending.getOrDefault(id,data.get(id));
                if (refs[i]==null || (weight+=6+refs[i].length)>limit) return null;
                raw+=ByteBuffer.wrap(refs[i]).getInt()-5;
                if (raw>65536*4) return null;
            }
            if (in.hasRemaining()) return null;
            // A truncated or malformed packet must not change the dictionary of later poses.
            if (pending!=null) for (var entry:pending.entrySet()) {
                var old=data.put(entry.getKey(),entry.getValue());
                used+=entry.getValue().length-(old==null?0:old.length);
                while (used>CACHE || data.size()>FilmWindow.COUNT) {
                    var oldest=data.values().iterator();
                    used-=oldest.next().length;
                    oldest.remove();
                }
            }
            return new FilmTiles(refs);
        }
    }
}
