package com.abovethememe.photo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/** Map recorded source columns to separate islands in one studio. A film only pays
 * for the columns actually visited. The mapping lives on the columns themselves,
 * so old prints, cuts and exports do not need a second index or a live dimension. */
final class PhotoAtlas {
    static final String HOME="minecraft:overworld";
    static final long NONE=Long.MIN_VALUE;
    static String name(Level level) { return level.dimension().location().toString(); }
    static String world(CompoundTag row) {
        String s=row.getString("World");
        return s.isEmpty()?HOME:s;
    }
    static int dx(long from,long to) { return (ChunkPos.getX(to)-ChunkPos.getX(from))*16; }
    static int dz(long from,long to) { return (ChunkPos.getZ(to)-ChunkPos.getZ(from))*16; }

    private final Photo film;
    final String home;
    private final Map<String,Map<Long,Long>> sources=new HashMap<>();
    private final Map<Long,Long> shifted=new HashMap<>();
    private final Map<String,List<Shift>> islands=new HashMap<>();
    private record Shift(int x,int z) {
        long apply(long key) { return ChunkPos.asLong(ChunkPos.getX(key)+x,ChunkPos.getZ(key)+z); }
    }
    PhotoAtlas(Photo f) { film=f; home=world(f.data); }
    void index(long dest,CompoundTag column) {
        if (!column.contains("SourceColumn")) return;
        long src=column.getLong("SourceColumn");
        String dim=world(column);
        shifted.put(dest,src);
        sources.computeIfAbsent(dim,k->new HashMap<>()).put(src,dest);
        var offsets=islands.computeIfAbsent(dim,k->new ArrayList<>());
        var shift=new Shift(ChunkPos.getX(dest)-ChunkPos.getX(src),ChunkPos.getZ(dest)-ChunkPos.getZ(src));
        if (!offsets.contains(shift)) offsets.add(shift);
    }
    long source(long key) { return shifted.getOrDefault(key,key); }
    String dimension(long key) {
        return shifted.containsKey(key)?world(film.terrain.get(key)):home;
    }
    long key(String dim,long src) {
        if (home.equals(dim) && !shifted.containsKey(src) && film.terrain.containsKey(src)) return src;
        var map=sources.get(dim);
        return map==null?NONE:map.getOrDefault(src,NONE);
    }
    private boolean free(long k) {
        return Math.abs(ChunkPos.getX(k)-(long)(film.center.getX()>>4))<4094
                && Math.abs(ChunkPos.getZ(k)-(long)(film.center.getZ()>>4))<4094 && !film.terrain.containsKey(k);
    }
    // Continue the same offset on both sides of a seam. A long teleport (including
    // a distant respawn) can start a new island without loading intermediate terrain.
    long place(String dim,long src) {
        long old=key(dim,src);
        if (old!=NONE) return old;
        var map=sources.get(dim);
        if (map!=null) {
            int x=ChunkPos.getX(src),z=ChunkPos.getZ(src);
            for (int i=-1;i<=1;i++) for (int j=-1;j<=1;j++) {
                var neighbour=map.get(ChunkPos.asLong(x+i,z+j));
                if (neighbour==null) continue;
                long dest=ChunkPos.asLong(ChunkPos.getX(neighbour)-i,ChunkPos.getZ(neighbour)-j);
                if (free(dest)) return dest;
            }
        }
        if (home.equals(dim) && free(src) && (shifted.isEmpty() || awayFromOtherWorlds(dim,src))) return src;
        var offsets=islands.get(dim);
        if (offsets!=null) for (var shift:offsets) {
            long dest=shift.apply(src);
            if (free(dest) && awayFromOtherWorlds(dim,dest)) return dest;
        }
        int cx=film.center.getX()>>4,cz=film.center.getZ()>>4;
        for (int step=2048;step>=64;step/=2) {
            for (int i=3072;i>=-3072;i-=step) for (int j=3072;j>=-3072;j-=step) {
                if (i==0 && j==0) continue;
                long dest=ChunkPos.asLong(cx+i,cz+j);
                if (free(dest) && awayFromOtherWorlds(dim,dest)) return dest;
            }
        }
        return NONE;
    }
    private boolean awayFromOtherWorlds(String dim,long dest) {
        int x=ChunkPos.getX(dest),z=ChunkPos.getZ(dest);
        for (int i=-3;i<=3;i++) for (int j=-3;j<=3;j++) {
            long neighbour=ChunkPos.asLong(x+i,z+j);
            if (film.terrain.containsKey(neighbour) && !dim.equals(dimension(neighbour))) return false;
        }
        return true;
    }
    void register(ServerLevel sl,long src,long dest,CompoundTag column) {
        String dim=name(sl);
        if (src==dest && home.equals(dim)) return;
        column.putString("World",dim);
        column.putLong("SourceColumn",src);
        index(dest,column);
    }
    static FrameHistory.Record project(FrameHistory.Record r,long dest) {
        if (dest==r.chunk()) return r;
        int x=dx(r.chunk(),dest),z=dz(r.chunk(),dest);
        var row=r.body().copy();
        if (row.contains("X")) row.putDouble("X",row.getDouble("X")+x);
        if (row.contains("Z")) row.putDouble("Z",row.getDouble("Z")+z);
        for (String key:List.of("Pos","Lid","ExchangeAt"))
            if (row.contains(key,4)) row.putLong(key,BlockPos.of(row.getLong(key)).offset(x,0,z).asLong());
        return new FrameHistory.Record(r.tick(),dest,r.actor(),row);
    }
    BlockPos original(BlockPos pos) {
        long k=film.key(pos),src=source(k);
        return pos.offset(dx(k,src),0,dz(k,src));
    }
    static String label(String dim) {
        return switch(dim) {
            case HOME -> "主世界";
            case "minecraft:the_nether" -> "下界";
            case "minecraft:the_end" -> "末地";
            default -> PhotoInk.clean(dim);
        };
    }
}
