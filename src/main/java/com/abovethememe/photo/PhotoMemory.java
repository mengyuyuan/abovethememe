package com.abovethememe.photo;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import java.nio.file.*;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.world.level.storage.LevelResource;

/** The rolling negative and the physical locations of the prints belong to this save only. */
final class PhotoMemory {
    private final Path file;
    final CompoundTag mounts=new CompoundTag();
    private final CompoundTag recalls=new CompoundTag();
    final CompoundTag exits=new CompoundTag();

    PhotoMemory(Photos photos) {
        file=photos.server.getWorldPath(LevelResource.ROOT).resolve("data/oob-photo-local.nbt");
        if (!Files.isRegularFile(file)) return;
        try {
            var root=PhotoPort.read(file);
            if (!photos.origin.equals(root.getUUID("Origin"))) return;
            recalls.merge(root.getCompound("Recalls"));
            exits.merge(root.getCompound("Exits"));
            mounts.merge(root.getCompound("Mounts"));
            photos.motion.restore(root);
            restore(photos.history,photos.now(),ServerConfig.PHOTO_MAX_BEFORE.get()*1200,root);
            photos.journey.restore(photos.now(),ServerConfig.PHOTO_MAX_BEFORE.get()*1200,root);
        } catch (Exception e) { AboveTheMemeMod.LOGGER.warn("Incomplete local photo history",e); }
    }

    static void restore(FrameHistory h,long now,int window,CompoundTag root) {
        long elapsed=now-root.getLong("Tick");
        h.now=now;
        if (elapsed<0 || elapsed>window) return;
        h.animals.load(root,now,window);
        h.relief.restore(root,now,window);
        h.props.load(root,now,window);
        h.ink.load(root,now,window);
        h.weather.decode(root.getLongArray(PhotoWeather.KEY),now-window,now,null);
        h.age=Math.min(window,root.getInt("Age")+(int)elapsed);
        for (Tag t:root.getList("History",10)) {
            var entry=(CompoundTag)t;
            long tick=entry.getLong("Tick");
            if (tick>=now-window && tick<=now)
                h.rememberRecord(new FrameHistory.Record(tick,entry.getLong("Chunk"),entry.getBoolean("Actor"),entry.getCompound("Data")));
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
        h.animals.save(root,h.now,h.age);
        h.relief.save(root);
        h.props.save(root);
        h.ink.save(root);
        root.putLongArray(PhotoWeather.KEY,h.weather.encode(h.now-h.age,h.now));
        return root;
    }

    void close(Photos photos) {
        photos.exits.flush();
        var root=snapshot(photos.history);
        photos.journey.save(root);
        photos.motion.save(root,photos.journey.histories.values());
        root.putUUID("Origin",photos.origin);
        root.put("Recalls",recalls);
        root.put("Exits",exits);
        root.put("Mounts",mounts);
        try { Album.write(file,root); }
        catch (Exception e) { AboveTheMemeMod.LOGGER.warn("Cannot save the rolling photo history",e); }
    }

    // Receipt numbers live in this save, never in the global album or an exported photo.
    void recall(UUID id,boolean everyone,boolean pressure) {
        advance(id.toString(),pressure);
        if (everyone) advance("all/"+id,pressure);
    }
    private void advance(String key,boolean pressure) {
        // Offline guests may return long after the four-second suppression has ended.
        // Remember only the consecutive finger events, never excuse a normal release or a destroyed print.
        String first="finger/"+key;
        long next=recalls.getLong(key)+1;
        if (!pressure) recalls.remove(first);
        else if (!recalls.contains(first)) recalls.putLong(first,next);
        recalls.putLong(key,next);
    }
    boolean onlyPressure(UUID id,boolean captive,long previous) {
        String key=(captive?"":"all/")+id;
        long first=recalls.getLong("finger/"+key);
        return first>0 && previous>=first-1 && previous<recalls.getLong(key);
    }

    long receipt(UUID id,boolean captive) {
        return recalls.getLong((captive?"":"all/")+id);
    }
}
