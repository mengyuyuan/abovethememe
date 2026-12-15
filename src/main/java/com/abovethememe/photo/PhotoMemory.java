package com.abovethememe.photo;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

/** The rolling negative and the physical locations of the prints belong to this save only. */
final class PhotoMemory {
    private final Path file;
    final CompoundTag mounts=new CompoundTag();
    private final CompoundTag recalls=new CompoundTag();
    private final CompoundTag exits=new CompoundTag();

    PhotoMemory(Photos photos) {
        file=photos.server.getWorldPath(LevelResource.ROOT).resolve("data/oob-photo-local.nbt");
        if (!Files.isRegularFile(file)) return;
        try {
            var root=PhotoPort.read(file);
            if (!photos.origin.equals(root.getUUID("Origin"))) return;
            recalls.merge(root.getCompound("Recalls"));
            exits.merge(root.getCompound("Exits"));
            mounts.merge(root.getCompound("Mounts"));
            restore(photos.history,photos.now(),ServerConfig.PHOTO_MAX_BEFORE.get()*1200,root);
        } catch (Exception e) { AboveTheMemeMod.LOGGER.warn("Incomplete local photo history",e); }
    }

    static void restore(FrameHistory h,long now,int window,CompoundTag root) {
        long elapsed=now-root.getLong("Tick");
        h.now=now;
        if (elapsed<0 || elapsed>window) return;
        h.age=Math.min(window,root.getInt("Age")+(int)elapsed);
        for (Tag t:root.getList("History",10)) {
            var entry=(CompoundTag)t;
            long tick=entry.getLong("Tick");
            if (tick>=now-window && tick<=now)
                h.history.add(new FrameHistory.Record(tick,entry.getLong("Chunk"),entry.getBoolean("Actor"),entry.getCompound("Data")));
        }
        for (Tag t:root.getList("Tracks",10)) {
            var entry=(CompoundTag)t;
            UUID id=entry.getUUID("Id");
            long[] steps=entry.getLongArray("Steps");
            for (int i=0;i+1<steps.length;i+=2)
                if (steps[i]>=now-window && steps[i]<=now) h.footstep(id,steps[i],steps[i+1]);
        }
    }

    static CompoundTag snapshot(FrameHistory h) {
        var root=new CompoundTag();
        root.putLong("Tick",h.now);
        root.putInt("Age",h.age);
        var history=new ListTag();
        for (var r:h.history) {
            var tag=new CompoundTag();
            tag.putLong("Tick",r.tick());
            tag.putLong("Chunk",r.chunk());
            tag.putBoolean("Actor",r.actor());
            tag.put("Data",r.body());
            history.add(tag);
        }
        root.put("History",history);
        var tracks=new ListTag();
        h.trails.forEach((id,trail)->{
            var tag=new CompoundTag();
            tag.putUUID("Id",id);
            long[] steps=new long[trail.size()*2];
            int i=0;
            for (var step:trail) {
                steps[i++]=step.tick();
                steps[i++]=step.chunk();
            }
            tag.putLongArray("Steps",steps);
            tracks.add(tag);
        });
        root.put("Tracks",tracks);
        return root;
    }

    void close(Photos photos) {
        for (var f:photos.album.active.values()) remember(f);
        var root=snapshot(photos.history);
        root.putUUID("Origin",photos.origin);
        root.put("Recalls",recalls);
        root.put("Exits",exits);
        root.put("Mounts",mounts);
        try { Album.write(file,root); }
        catch (Exception e) { AboveTheMemeMod.LOGGER.warn("Cannot save the rolling photo history",e); }
    }

    // Receipt numbers live in this save, never in the global album or an exported photo.
    void recall(UUID id,boolean everyone) {
        String key=id.toString();
        recalls.putLong(key,recalls.getLong(key)+1);
        if (everyone) recalls.putLong("all/"+key,recalls.getLong("all/"+key)+1);
    }

    long receipt(UUID id,boolean captive) {
        return recalls.getLong((captive?"":"all/")+id);
    }

    void remember(Photo f) {
        if (f.exitLevel==null || f.exit==null || f.exitLevel.dimension()==Photos.STUDIO) return;
        var t=new CompoundTag();
        t.putString("World",f.exitLevel.dimension().location().toString());
        t.putDouble("X",f.exit.x);
        t.putDouble("Y",f.exit.y);
        t.putDouble("Z",f.exit.z);
        exits.put(f.id.toString(),t);
    }

    void locate(Photos photos,Photo f) {
        if (f.exitLevel!=null || !exits.contains(f.id.toString())) return;
        var t=exits.getCompound(f.id.toString());
        var loc=ResourceLocation.tryParse(t.getString("World"));
        if (loc==null) return;
        ServerLevel level=photos.server.getLevel(ResourceKey.create(Registries.DIMENSION,loc));
        if (level==null || level==photos.studio()) return;
        f.exitLevel=level;
        f.exit=new Vec3(t.getDouble("X"),t.getDouble("Y"),t.getDouble("Z"));
    }
}
