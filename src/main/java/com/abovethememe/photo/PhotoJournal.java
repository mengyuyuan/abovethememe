package com.abovethememe.photo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.world.level.ChunkPos;

/** A page of named moments, built on request from the existing timeline. No sound or frame stream. */
final class PhotoJournal {
    static final int PAGE=6, ACTOR=1, ITEMS=2, WORLD=3, SPECIAL=4, BOOKS=5;
    private static int category(CompoundTag row) {
        String kind=row.getString("Cue");
        if (kind.startsWith("Dayun") || PhotoInk.is(row) || PhotoBlade.event(row)) return SPECIAL;
        return switch (kind) {
            case "Open","Take","Store","Drop","Merge","Pickup","Experience","Land" -> ITEMS;
            case "Extend","Retract","Launch","Impact","Fall","Settle","Burst","Prime","Bolt","Splash","Lingering" -> WORLD;
            case "Bite","Spit","Touch","Recoil","Join","Unjoin","RestoreFace" -> SPECIAL;
            default -> ACTOR;
        };
    }
    static boolean journey(CompoundTag row) {
        return switch (row.getString("Cue")) {
            case "Respawn","Dimension","Descend","Death" -> true;
            default -> false;
        };
    }
    private static String label(CompoundTag row) {
        if (PhotoInk.is(row)) return PhotoInk.title(row);
        if (PhotoBlade.event(row)) return PhotoBlade.title(row);
        return PhotoCues.title(row);
    }
    private static BlockPos at(CompoundTag row) {
        return BlockPos.containing(row.getDouble("X"),row.getDouble("Y"),row.getDouble("Z"));
    }
    private static UUID actor(CompoundTag row) {
        for (String key:PARTIES) if (row.hasUUID(key)) return row.getUUID(key);
        return null;
    }
    private static final List<String> PARTIES=List.of("Author","Actor","Collector","Source");
    private static boolean involved(CompoundTag row,UUID id) {
        for (String key:PARTIES) if (row.hasUUID(key) && id.equals(row.getUUID(key))) return true;
        return false;
    }

    static CompoundTag page(Photo f,CompoundTag request,boolean blade) {
        int group=request.getInt("Group");
        UUID subject=request.hasUUID("Subject")?request.getUUID("Subject"):null;
        boolean local=request.contains("Cell");
        long cell=request.getLong("Cell");
        var hits=new ArrayList<CompoundTag>();
        var times=f.markers.navigableKeySet();
        if (blade && !f.bladeMarks.isEmpty()) {
            times=new TreeSet<>(times);
            times.addAll(f.bladeMarks.keySet());
        }
        int anchor=0;
        for (int tick:times) {
            if (tick < -f.before() || tick>f.end || PhotoReel.gap(f,tick)) continue;
            if (subject==null && !local && (group==0 || group==WORLD) && f.skyMarks.containsKey(tick)) {
                var sky=new CompoundTag();
                sky.putInt("T",tick); sky.putString("Sky",f.skyMarks.get(tick));
                hits.add(sky);
            }
            for (var row:f.cues.getOrDefault(tick,List.of())) {
                if (row.getInt("Age")!=0 || !blade && PhotoBlade.event(row) && PhotoBlade.secret(row)) continue;
                if (group!=0 && category(row)!=group || subject!=null && (row.getInt("Take")!=request.getInt("Take") || !involved(row,subject))) continue;
                if (label(row).isEmpty() || local && ChunkPos.asLong(at(row))!=cell) continue;
                hits.add(row);
            }
            if (tick<=f.time) anchor=Math.max(0,hits.size()-1);
        }
        int index=request.getInt("Page");
        int page=index<0?anchor/PAGE:Math.min(index,Math.max(0,hits.size()-1)/PAGE);
        var reply=new CompoundTag();
        reply.putUUID("Id",f.id);
        reply.putInt("Request",request.getInt("Request"));
        reply.putInt("Page",page);
        reply.putInt("Count",hits.size());
        var rows=new ListTag();
        for (int i=page*PAGE;i<Math.min(hits.size(),(page+1)*PAGE);i++) {
            var src=hits.get(i);
            var item=new CompoundTag();
            int tick=src.getInt("T");
            item.putInt("T",tick);
            rows.add(item);
            if (!src.contains("Cue")) {
                item.putString("Label",src.getString("Sky"));
                item.putInt("Group",WORLD);
                continue;
            }
            int type=category(src);
            item.putInt("Group",type);
            item.putString("Label",PhotoInk.clean(label(src)));
            if (type==ITEMS && src.getInt("N")>0) item.putInt("N",src.getInt("N"));
            if (PhotoBlade.event(src) && PhotoBlade.secret(src)) item.putBoolean("Private",true);
            var pos=at(src);
            long key=f.key(pos);
            item.putLong("Pos",f.atlas.original(pos).asLong());
            item.putLong("Cell",key);
            item.putString("World",PhotoAtlas.label(f.atlas.dimension(key)));
            if (journey(src)) item.putBoolean("Journey",true);
            var who=subject!=null?subject:actor(src);
            if (who==null) continue;
            var cast=f.focus.cast(f);
            var role=cast.byId.get(who);
            if (role==null) continue;
            var face=role.face(f,tick);
            if (face==null) continue;
            var origin=role.animal!=null?role.animal:face;
            int take=origin.getInt(origin.contains("CueTake")?"CueTake":"Take");
            if (take!=src.getInt("Take")) continue;
            item.putUUID("Subject",who);
            item.putInt("Take",take);
            item.putInt("Number",role.number);
            item.putString("SubjectName",PhotoInk.clean(PhotoFace.name(face)));
            String mob=PhotoFace.kind(face);
            if (mob.length()<=160) item.putString("Mob",mob);
        }
        reply.put("Rows",rows);
        return reply;
    }
}
