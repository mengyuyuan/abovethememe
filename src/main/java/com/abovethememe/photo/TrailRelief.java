package com.abovethememe.photo;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/** Heights around recently visited terrain. A silhouette has no block states, inventories,
 * tickets or world references. The shutter copies only the ring bordering the actual take. */
final class TrailRelief {
    private record Outline(long tick,int[] samples) {}
    private static final int LIMIT=2048, QUEUE=128; // 1 MiB of height samples, shared by all subjects
    private final Long2ObjectLinkedOpenHashMap<Outline> known=new Long2ObjectLinkedOpenHashMap<>();
    private final LongLinkedOpenHashSet pending=new LongLinkedOpenHashSet();

    void left(long key) {
        int x=ChunkPos.getX(key),z=ChunkPos.getZ(key);
        for (int i=-1;i<=1;i++) for (int j=-1;j<=1;j++) {
            if (i==0 && j==0) continue;
            long near=ChunkPos.asLong(x+i,z+j);
            if (pending.size()<QUEUE) pending.add(near);
        }
    }
    void changed(long key) {
        if (known.remove(key)!=null && pending.size()<QUEUE) pending.add(key);
    }
    private void keep(long key,long now,int[] samples) {
        known.putAndMoveToLast(key,new Outline(now,samples));
        if (known.size()>LIMIT) known.removeFirst();
    }
    void tick(ServerLevel level,long now,int window) {
        if (window==0) {
            pending.clear();
            known.clear();
            return;
        }
        while (!known.isEmpty() && known.get(known.firstLongKey()).tick<now-window) known.removeFirst();
        // Adjacent steps normally share six of their nine columns. Spread new work over ticks.
        for (int i=0;i<2 && !pending.isEmpty();i++) {
            long k=pending.removeFirstLong();
            var chunk=level.getChunkSource().getChunkNow(ChunkPos.getX(k),ChunkPos.getZ(k));
            if (chunk==null) continue;
            var old=known.get(k);
            keep(k,now,old==null?PhotoRelief.outline(chunk,Scene.LOW):old.samples);
        }
    }
    int[] copy(long key,int fallback) {
        var old=known.get(key);
        if (old==null) return null;
        var result=old.samples.clone();
        int height=(Math.min(Scene.HIGH,Math.max(Scene.LOW,fallback))-Scene.LOW)<<3;
        // Void pixels were sampled before the shutter height was known.
        for (int i=0;i<result.length;i++) {
            if ((result[i]&4088)==0) result[i]|=height;
            if (((result[i]>>>16)&4088)==0) result[i]|=height<<16;
        }
        return result;
    }
    void save(CompoundTag root) {
        if (known.isEmpty()) return;
        var list=new ListTag();
        known.long2ObjectEntrySet().forEach(entry->{
            var tag=new CompoundTag();
            tag.putLong("Cell",entry.getLongKey());
            tag.putLong("Tick",entry.getValue().tick);
            tag.putIntArray("Surface",entry.getValue().samples.clone());
            list.add(tag);
        });
        root.put("TrailRelief",list);
    }
    void restore(CompoundTag root,long now,int window) {
        if (window<=0) return;
        var list=root.getList("TrailRelief",10);
        long previous=now-window;
        for (int i=Math.max(0,list.size()-LIMIT);i<list.size();i++) {
            var row=list.getCompound(i);
            long tick=row.getLong("Tick");
            int[] samples=row.getIntArray("Surface");
            if (tick<previous || tick>now || samples.length!=128 || !row.contains("Cell",4)) continue;
            keep(row.getLong("Cell"),tick,samples.clone());
            previous=tick;
        }
    }
}
