package com.abovethememe.photo;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/** Additional shutters share zero on the dial, but each develops in its own source world. */
final class PhotoTake {
    // Shared by chunk, including when several developing exposures follow the same flock.
    private static final TicketType<ChunkPos> SUBJECT=TicketType.create("abovethememe:photo_subject",
            Comparator.comparingLong(ChunkPos::toLong),20);
    private boolean following;
    final Photo film;
    final UUID origin;
    final String world;
    final Set<String> worlds=new HashSet<>();
    final long taken;
    final int index, before, after;
    final int climate;
    int end;
    boolean outside;
    final Map<UUID,AnimalHistory.Track> animals=new HashMap<>();
    final Set<UUID> localActors=new HashSet<>();
    final Set<Long> area=new HashSet<>();
    final Set<UUID> subjects=new HashSet<>();

    PhotoTake(Photo film,CompoundTag row) {
        this.film=film;
        this.world=PhotoAtlas.world(row);
        worlds.add(world);
        this.index=film.takes.size();
        climate=row.contains(PhotoWeather.LANE)?row.getInt(PhotoWeather.LANE):film.weather.newLane(index);
        origin=row.hasUUID("Origin")?row.getUUID("Origin"):null;
        taken=row.getLong("Taken");
        before=row.getInt("Before");
        after=row.getInt("After");
        end=row.getInt("End");
        outside=row.getBoolean("Outside");
        if (outside && end<after) for (var raw:film.data.getList("AnimalTracks",10)) {
            var data=(CompoundTag)raw;
            if (data.getBoolean("Outside") && data.getInt("Take")==index && data.hasUUID("Key")) {
                animals.put(data.getUUID("Key"),new AnimalHistory.Track(data));
                if (!data.getBoolean("Ended") &&
                        (data.getBoolean("Reborn") || data.getBoolean("Newborn") || data.getBoolean("Encounter")))
                    localActors.add(data.getUUID("Key"));
            }
        }
        for (long key:row.getLongArray("Area")) {
            area.add(key);
            worlds.add(film.atlas.dimension(key));
        }
        for (Tag t:row.getList("Actors",10)) subjects.add(((CompoundTag)t).getUUID("Actor"));
        film.takes.add(this);
    }

    static PhotoTake start(Photo f,CompoundTag shutter,boolean append) {
        if (append && f.takes.isEmpty()) {
            // An older/imported print has a single, possibly finished exposure.
            f.commit();
            var old=new PhotoTake(f,f.data);
            old.area.addAll(f.terrain.keySet());
        }
        var take=new PhotoTake(f,shutter);
        f.data.putInt("Before",Math.max(f.before(),take.before));
        f.data.putInt("After",Math.max(f.after(),take.after));
        return take;
    }

    static void resume(Photo f) {
        if (f.takes.isEmpty() && f.data.hasUUID("Origin") && f.end<f.after()) {
            var old=new PhotoTake(f,f.data);
            old.area.addAll(f.terrain.keySet());
        }
    }
    boolean running(UUID world) { return world.equals(origin) && end<after; }

    // Entering the studio removes the last local player ticket in singleplayer.
    // Keep only current subject positions ticking, never the whole recorded route.
    void followOutside(ServerLevel sl,boolean visiting) {
        if (!visiting || !outside) { following=false; return; }
        if (following && sl.getGameTime()%4!=0) return;
        Map<ServerLevel,Set<ChunkPos>> cells=new HashMap<>();
        for (UUID id:subjects) {
            var entity=PhotoJourney.locate(sl,id);
            if (entity instanceof net.minecraft.world.entity.Mob mob && mob.isAlive()) {
                cells.computeIfAbsent((ServerLevel)mob.level(),k->new HashSet<>()).add(mob.chunkPosition());
            } else if (entity==null && !following) {
                // Resume a visit after a world reload. Never chase a missing animal indefinitely.
                var track=animals.get(id);
                ChunkPos last=track==null?null:track.lastChunk();
                if (last!=null && area.contains(last.toLong())) {
                    for (var level:sl.getServer().getAllLevels()) if (level.dimension()!=Photos.STUDIO &&
                            PhotoAtlas.name(level).equals(film.atlas.dimension(last.toLong())))
                    {
                        long cell=film.atlas.source(last.toLong());
                        cells.computeIfAbsent(level,k->new HashSet<>()).add(new ChunkPos(ChunkPos.getX(cell),ChunkPos.getZ(cell)));
                    }
                }
            }
        }
        following=true;
        cells.forEach((level,columns)->{
            if (level.players().isEmpty()) level.resetEmptyTime();
            for (var cell:columns) level.getChunkSource().addRegionTicket(SUBJECT,cell,2,cell);
        });
    }

    void subject(UUID who) { subjects.add(who); film.subject(who); }
    long mapped(ServerLevel sl,long source) { return film.atlas.key(PhotoAtlas.name(sl),source); }
    boolean covers(ServerLevel sl,long source) { return area.contains(mapped(sl,source)); }
    boolean add(ServerLevel sl,long source,int cursor) {
        String dim=PhotoAtlas.name(sl);
        long key=film.atlas.key(dim,source);
        if (area.contains(key)) return false;
        boolean fresh=key==PhotoAtlas.NONE;
        if (fresh) {
            Scene.add(film,sl,source);
            key=film.atlas.key(dim,source);
        }
        var col=film.terrain.get(key);
        if (col==null) return false;
        if (fresh) {
            col.putInt("Take",index);
            col.putInt(PhotoWeather.LANE,climate);
            col.putInt("BaseTime",cursor);
        }
        worlds.add(dim);
        area.add(key);
        return true;
    }
    boolean owns(long key) { return area.contains(key) && film.terrain.containsKey(key) && film.terrain.get(key).getInt("Take")==index; }

    void record(FrameHistory.Record r,int at) {
        if (at==0 && r.actor() && r.body().getBoolean("FilmObject")) return;
        if (!area.contains(r.chunk())) return;
        if (!r.actor() && r.body().contains("Cue")) {
            boolean subject=r.body().hasUUID("Actor") && subjects.contains(r.body().getUUID("Actor"));
            if (owns(r.chunk()) || subject) PhotoCues.append(film,at,r.body(),index);
            return;
        }
        // Do not overlay the new village on an earlier landscape or duplicate its bystanders.
        if (!owns(r.chunk()) && !(r.actor() && subjects.contains(r.body().getUUID("Key")))) return;
        // The shutter pose is exact, including between server samples. Compact tracks
        // take over from the rolling foreign-model frames after the shutter.
        if (outside && r.actor() && subjects.contains(r.body().getUUID("Key")) &&
                (at==0 || at>0 && r.body().getBoolean("FilmTrack"))) return;
        film.append(r.actor(),at,r.body(),index);
    }

    static void save(Photo f) {
        if (f.takes.isEmpty()) return;
        ListTag out=new ListTag(),pending=new ListTag();
        for (var shot:f.takes) {
            var t=new CompoundTag();
            if (shot.origin!=null) {
                t.putUUID("Origin",shot.origin);
                if (shot.end<shot.after) {
                    var ref=new CompoundTag();
                    ref.putUUID("Origin",shot.origin);
                    if (!pending.contains(ref)) pending.add(ref);
                }
            }
            if (shot.outside) t.putBoolean("Outside",true);
            for (var animal:shot.animals.values()) animal.flush();
            if (shot.end>=shot.after) shot.animals.clear();
            t.putString("World",shot.world);
            t.putLong("Taken",shot.taken);
            t.putInt(PhotoWeather.LANE,shot.climate);
            t.putInt("Before",shot.before);
            t.putInt("After",shot.after);
            t.putInt("End",shot.end);
            t.putLongArray("Area",shot.area.stream().mapToLong(Long::longValue).toArray());
            var actors=new ListTag();
            for (UUID id:shot.subjects) {
                var a=new CompoundTag();
                a.putUUID("Actor",id);
                actors.add(a);
            }
            t.put("Actors",actors);
            out.add(t);
        }
        f.data.put("Takes",out);
        f.data.put("Developing",pending);
    }
}
