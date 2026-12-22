package com.abovethememe.photo;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

/** Copy simple terrain just after a crossing, while the previous column is still accessible.
 * A column can already be absent from getChunkNow well before its final unload callback. */
final class TrailColumns {
    private static final int LIMIT=8<<20;
    private record Copy(long tick,CompoundTag data,int bytes) {}
    private final Map<Long,Copy> snapshots=new LinkedHashMap<>();
    private final LongLinkedOpenHashSet crossed=new LongLinkedOpenHashSet();
    private int bytes;
    int hits;

    void left(long key) {
        if (crossed.size()<64 && !snapshots.containsKey(key)) crossed.add(key);
    }
    void invalidate(long key) {
        if (snapshots.isEmpty()) return;
        var old=snapshots.remove(key);
        if (old!=null) bytes-=old.bytes;
    }
    static void event(LevelChunk chunk,boolean unload) {
        var m=Photos.current;
        if (m==null || !(chunk.getLevel() instanceof ServerLevel sl) || !m.server.isSameThread()
                || sl.dimension()==Photos.STUDIO || m.server!=sl.getServer()) return;
        var pool=m.history(sl).footprints;
        if (pool.snapshots.isEmpty()) return;
        if (!unload || complex(chunk)) pool.invalidate(chunk.getPos().toLong());
    }
    private static boolean complex(LevelChunk chunk) {
        return !chunk.getBlockEntitiesPos().isEmpty() || chunk.getBlockTicks().count()!=0 || chunk.getFluidTicks().count()!=0;
    }
    void tick(ServerLevel level,long now,int window) {
        if (window==0) {
            crossed.clear();
            snapshots.clear();
            bytes=0;
            return;
        }
        while (!snapshots.isEmpty()) {
            var oldest=snapshots.entrySet().iterator().next();
            if (oldest.getValue().tick>=now-window) break;
            invalidate(oldest.getKey());
        }
        // No tickets, no block entity serializers and at most one new column per tick across all actors.
        if (crossed.isEmpty()) return;
        long key=crossed.removeFirstLong();
        var pos=new ChunkPos(key);
        var chunk=level.getChunkSource().getChunkNow(pos.x,pos.z);
        if (chunk==null || complex(chunk)) return;
        var copy=new CompoundTag();
        Scene.terrain(copy,chunk,Scene.LOW);
        // A void height needs the as-yet-unknown shutter height for its silhouette.
        for (int pair:copy.getIntArray("Outline"))
            if ((pair&4088)==0 || ((pair>>>16)&4088)==0) return;
        int cost=copy.sizeInBytes()+128;
        if (cost>LIMIT) return;
        while (bytes+cost>LIMIT || snapshots.size()>=256) invalidate(snapshots.keySet().iterator().next());
        snapshots.put(key,new Copy(now,copy,cost));
        bytes+=cost;
    }
    CompoundTag find(ServerLevel sl,ChunkPos pos) {
        var copy=snapshots.get(pos.toLong());
        if (copy==null || sl.getChunkSource().getChunkNow(pos.x,pos.z)!=null) return null;
        hits++;
        return copy.data;
    }
}
