package com.abovethememe.photo;

import com.abovethememe.AboveTheMemeMod;
import java.lang.reflect.Method;
import java.util.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;

/**
 * Sodium and Embeddium wait for block and light flags in a 3x3 neighbourhood.
 * A photo may contain just one column. Neighbours outside its footprint are already
 * empty in ClientChunkCache. Tell only the mesh tracker about that empty border.
 * No tickets, packets, synthetic LevelChunks or changes to the player's view centre.
 */
final class PhotoRenderColumns {
    private record Bridge(Method get,Method add,Method remove,int flags) {
        static Bridge find() {
            for (String prefix:List.of("net.caffeinemc.mods.sodium","me.jellysquid.mods.sodium")) {
                String pkg=prefix+".client.render.chunk.map.";
                try {
                    var holder=Class.forName(pkg+"ChunkTrackerHolder");
                    Method get=holder.getMethod("get",ClientLevel.class);
                    Class<?> tracker=get.getReturnType();
                    return new Bridge(get,tracker.getMethod("onChunkStatusAdded",int.class,int.class,int.class),
                            tracker.getMethod("onChunkStatusRemoved",int.class,int.class,int.class),
                            Class.forName(pkg+"ChunkStatus").getField("FLAG_ALL").getInt(null));
                } catch (ClassNotFoundException absent) {
                    // Optional renderer.
                } catch (ReflectiveOperationException | LinkageError | RuntimeException incompatible) {
                    AboveTheMemeMod.LOGGER.warn("Photo camera could not bind {} chunk events",prefix,incompatible);
                }
            }
            return null;
        }
    }
    private static final Bridge bridge=Bridge.find();
    private static final Set<Long> notified=new HashSet<>();
    private static final Set<Long> solid=new HashSet<>();
    private static boolean reported;
    static void update(ClientLevel level,Set<Long> columns) {
        if (bridge==null) return;
        if (level==null) { notified.clear(); solid.clear(); return; }
        var keep=new HashSet<Long>();
        var cache=level.getChunkSource();
        for (long key:columns) {
            int x=ChunkPos.getX(key),z=ChunkPos.getZ(key);
            for (int a=x-1;a<=x+1;a++) for (int b=z-1;b<=z+1;b++) {
                long k=ChunkPos.asLong(a,b);
                if (columns.contains(k) || cache.getChunk(a,b,false)==null) keep.add(k);
            }
        }
        try {
            Object tracker=bridge.get.invoke(null,level);
            for (var it=notified.iterator();it.hasNext();) {
                long k=it.next();
                if (keep.contains(k) && solid.contains(k)==columns.contains(k)) continue;
                int x=ChunkPos.getX(k),z=ChunkPos.getZ(k);
                // Ordinary tracking may have taken ownership in the meantime.
                if (columns.contains(k) || cache.getChunk(x,z,false)==null) bridge.remove.invoke(tracker,x,z,bridge.flags);
                it.remove();
            }
            for (long k:keep) if (!notified.contains(k)) {
                bridge.add.invoke(tracker,ChunkPos.getX(k),ChunkPos.getZ(k),bridge.flags);
                notified.add(k);
            }
            solid.clear();
            solid.addAll(columns);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            if (!reported) AboveTheMemeMod.LOGGER.warn("Could not update photo camera terrain",e);
            reported=true;
        }
    }
    static boolean empty() { return notified.isEmpty(); }
}
