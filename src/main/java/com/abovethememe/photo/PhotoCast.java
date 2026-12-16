package com.abovethememe.photo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.core.registries.BuiltInRegistries;

/** Sparse visibility intervals, indexed only when somebody asks for a subject.
 * Numbers are independent of the viewing player's locale and the studio slot. */
final class PhotoCast {
    static final int PAGE=4;
    static final class Role {
        final UUID id;
        final NavigableMap<Integer,Integer> ranges=new TreeMap<>();
        String name="",mob="";
        BlockPos place;
        int closest=Integer.MAX_VALUE,number;
        Role(UUID id) { this.id=id; }
        void add(int first,int end) {
            var prior=ranges.floorEntry(first);
            if (prior!=null && prior.getValue()+1>=first) {
                if (prior.getValue()>=end) return;
                first=prior.getKey();
            }
            var next=ranges.higherEntry(first);
            while (next!=null && next.getKey()<=end+1) {
                end=Math.max(end,next.getValue());
                ranges.remove(next.getKey());
                next=ranges.higherEntry(first);
            }
            ranges.put(first,end);
        }
        boolean visible(int tick) {
            var r=ranges.floorEntry(tick);
            return r!=null && tick<=r.getValue();
        }
        Integer previous(int tick) {
            var r=ranges.floorEntry(tick);
            if (r!=null && tick<=r.getValue()) r=ranges.lowerEntry(r.getKey());
            return r==null?null:r.getValue();
        }
        Integer next(int tick) { return ranges.higherKey(tick); }
        void write(CompoundTag row,int tick) {
            row.putUUID("Subject",id);
            row.putString("SubjectName",name);
            row.putString("Mob",mob);
            row.putInt("Number",number);
            row.putLong("Place",place.asLong());
            row.putBoolean("Visible",visible(tick));
            Integer prev=previous(tick),next=next(tick);
            if (prev!=null) row.putInt("PreviousPart",prev);
            if (next!=null) row.putInt("NextPart",next);
        }
    }
    final Map<UUID,Role> byId=new HashMap<>();
    private final List<Role> order=new ArrayList<>();
    private final int frameCount,trackCount,cutCount,end;
    boolean current(Photo f) {
        return frameCount==f.data.getList("Frames",10).size() && trackCount==f.data.getList("AnimalTracks",10).size()
                && cutCount==f.data.getList("Cuts",10).size() && end==f.end;
    }
    PhotoCast(Photo f) {
        frameCount=f.data.getList("Frames",10).size();
        trackCount=f.data.getList("AnimalTracks",10).size();
        cutCount=f.data.getList("Cuts",10).size();
        end=f.end;
        // Descending order replicates the precedence of FrameHistory.poses, including invisibility.
        Map<UUID,Integer> until=new HashMap<>();
        for (var e:f.frames.descendingMap().entrySet()) {
            int t=e.getKey();
            var rows=e.getValue();
            for (int i=rows.size()-1;i>=0;i--) {
                var row=rows.get(i);
                if (!row.hasUUID("Key")) continue;
                Integer next=until.put(row.getUUID("Key"),t);
                if (row.getBoolean("Absent") || row.getBoolean("FilmTrack") && !row.getBoolean("Outside")
                        && !FilmObjects.absent(row.getString("Mob"),BuiltInRegistries.ENTITY_TYPE)) continue;
                add(f,row,t,next==null?t+4:Math.min(t+4,next-1),row.getDouble("X"),row.getDouble("Y"),row.getDouble("Z"));
            }
        }
        AnimalHistory.index(f,this);
        order.addAll(byId.values());
        order.sort(Comparator.comparing((Role r)->!f.subjects.contains(r.id)).thenComparing(r->r.id));
        for (int i=0;i<order.size();i++) order.get(i).number=i+1;
    }
    void add(Photo f,CompoundTag row,int tick,int last,double x,double y,double z) {
        if (tick < -f.before() || tick>end || last<tick || !Double.isFinite(x+y+z)) return;
        last=Math.min(end,last);
        for (var raw:f.data.getList("Cuts",10)) {
            var cut=(CompoundTag)raw;
            if (cut.getInt("Out")>=tick) last=Math.min(last,cut.getInt("In")-1);
        }
        if (last<tick) return;
        var pos=BlockPos.containing(x,y,z);
        if (!f.terrain.containsKey(f.key(pos))) return;
        var r=byId.computeIfAbsent(row.getUUID("Key"),Role::new);
        r.add(tick,last);
        if (Math.abs(tick)<r.closest) {
            r.closest=Math.abs(tick);
            r.place=pos;
            r.mob=row.getString("Mob");
            r.name=row.getString("Name");
        }
    }
    CompoundTag page(Photo f,int page,UUID prefer) {
        var out=new CompoundTag();
        var rows=new ListTag();
        if (prefer!=null && byId.containsKey(prefer)) page=(byId.get(prefer).number-1)/PAGE;
        page=Math.max(0,Math.min(page,(order.size()-1)/PAGE));
        out.putUUID("Id",f.id);
        out.putInt("Page",page); out.putInt("Count",order.size());
        for (int i=page*PAGE;i<Math.min(order.size(),(page+1)*PAGE);i++) {
            var row=new CompoundTag();
            order.get(i).write(row,f.time);
            rows.add(row);
        }
        out.put("Roles",rows);
        return out;
    }
}
