package com.abovethememe.photo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** Keep source histories independent. One shared server tick advances a take once,
 * regardless of how many dimensions the participants currently occupy. */
final class PhotoJourney {
    final Map<String,FrameHistory> histories=new LinkedHashMap<>();
    private final Map<UUID,Last> previous=new HashMap<>();
    private final Set<UUID> respawns=new HashSet<>();
    private final Set<UUID> cuts=new HashSet<>();
    private record Last(String dim,BlockPos pos,boolean dead,long tick,int band) {}

    PhotoJourney(FrameHistory main) { histories.put(PhotoAtlas.HOME,main); }
    FrameHistory source(String dim) {
        return histories.computeIfAbsent(dim,d->new FrameHistory());
    }
    FrameHistory source(ServerLevel level) {
        return source(PhotoAtlas.name(level));
    }
    static Entity locate(ServerLevel home,UUID id) {
        Entity e=home.getEntity(id);
        if (e!=null && !e.isRemoved()) return e;
        for (var level:home.getServer().getAllLevels()) {
            if (level==home || level.dimension()==Photos.STUDIO) continue;
            e=level.getEntity(id);
            if (e!=null && !e.isRemoved()) return e;
        }
        return null;
    }
    void respawn(UUID id) { respawns.add(id); }
    boolean cut(UUID id) { return cuts.contains(id); }

    private void observe(ServerPlayer p,long now) {
        UUID id=p.getUUID();
        var level=p.serverLevel();
        var h=source(level);
        var dim=PhotoAtlas.name(level);
        var pos=p.blockPosition();
        var old=previous.get(id);
        boolean alive=p.isAlive();
        boolean crossed=old!=null && !old.dim.equals(dim) && now-old.tick<=2;
        boolean again=alive && (respawns.remove(id) || old!=null && old.dead);
        boolean death=!alive && (old==null || !old.dead);
        boolean visible=!p.isInvisible() && !p.isSpectator();
        int height=pos.getY();
        int band=Math.floorDiv(height,32);
        if (old!=null && !crossed && !again && now-old.tick<=2) {
            // A two-block overlap avoids a stream of markers when climbing a staircase.
            if (height>=old.band*32-2 && height<(old.band+1)*32+2) band=old.band;
        }
        previous.put(id,new Last(dim,pos,!alive,now,band));
        boolean jump=old!=null && (crossed || now-old.tick>2 || old.pos.distSqr(pos)>256);
        if (jump || again || death) {
            cuts.add(id);
            h.changedLooks.add(id);
            h.footstep(id,now,p.chunkPosition().toLong());
        }
        if (!visible) return;
        if (death) note(h,p,now,"Death",dim);
        if (again) note(h,p,now,"Respawn",dim);
        if (crossed) note(h,p,now,"Dimension",dim);
        if (old!=null && !jump && !again && alive && band<old.band && height<48
                && level.dimension()==Level.OVERWORLD && !level.canSeeSky(pos)) {
            note(h,p,now,"Descend",dim);
            h.changedLooks.add(id);
        }
    }
    private static void note(FrameHistory h,ServerPlayer p,long now,String kind,String dim) {
        var mark=PhotoCues.at(kind,p.position());
        mark.putUUID("Actor",p.getUUID());
        mark.putString("World",dim);
        h.cue(now,mark);
    }
    void tick(Photos m,List<PhotoTake> developing) {
        long now=m.now();
        cuts.clear();
        var levels=new LinkedHashMap<String,ServerLevel>();
        for (var sl:m.server.getAllLevels()) {
            if (sl.dimension()==Photos.STUDIO) continue;
            String name=PhotoAtlas.name(sl);
            levels.put(name,sl);
            for (ServerPlayer p:sl.players()) observe(p,now);
        }
        if (now%100==0) previous.entrySet().removeIf(e->now-e.getValue().tick>100);
        // Joins and player observations already create histories. A dimension may
        // also have a developing shutter after a restart, before anyone returns.
        for (var shot:developing) if (levels.containsKey(shot.world)) source(shot.world);
        for (var entry:levels.entrySet()) {
            var h=histories.get(entry.getKey());
            if (h!=null) h.begin(entry.getValue());
        }
        for (var shot:developing) {
            var base=levels.get(shot.world);
            if (base==null) continue;
            source(base).develop(base,shot,levels);
        }
        for (var entry:levels.entrySet()) {
            var h=histories.get(entry.getKey());
            if (h!=null) h.finish(entry.getValue());
        }
    }
    void collect(PhotoTake take,ServerLevel main,long shutter) {
        if (take.before==0 || take.subjects.isEmpty()) return;
        for (var level:main.getServer().getAllLevels()) {
            if (level==main || level.dimension()==Photos.STUDIO) continue;
            var history=histories.get(PhotoAtlas.name(level));
            if (history==null) continue;
            for (var id:take.subjects) {
                var trail=history.trails.get(id);
                if (trail==null) continue;
                for (var step:trail) if (step.tick()>=shutter-take.before && step.tick()<=shutter
                        && take.add(level,step.chunk(),0)) {
                    history.copyColumn(take,level,step.chunk(),shutter,0);
                    Scene.extendLandscape(take.film,level,take.mapped(level,step.chunk()));
                }
            }
        }
    }
    void restore(long now,int window,CompoundTag root) {
        var other=root.getCompound("OtherWorlds");
        for (var key:other.getAllKeys()) if (!key.equals(PhotoAtlas.HOME))
            PhotoMemory.restore(source(key),now,window,other.getCompound(key));
    }
    void save(CompoundTag root) {
        var other=new CompoundTag();
        histories.forEach((name,h)->{
            if (!name.equals(PhotoAtlas.HOME) && (!h.history.isEmpty() || !h.trails.isEmpty()))
                other.put(name,PhotoMemory.snapshot(h));
        });
        if (!other.isEmpty()) root.put("OtherWorlds",other);
    }
}
