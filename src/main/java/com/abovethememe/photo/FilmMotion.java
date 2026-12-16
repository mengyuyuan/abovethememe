package com.abovethememe.photo;

import java.util.*;
import net.minecraft.nbt.*;

/** Portable, independently seekable motion. Stamps identify a surface, never an actor. */
final class FilmMotion {
    static final String KEY="FilmMotion";
    static final int TOTAL=16<<20;
    record Ref(String key,int take) {}
    private final Map<String,FilmPose.Base> bases=new HashMap<>();
    final Map<Ref,FilmPose.Track> tracks=new LinkedHashMap<>();
    private final Set<String> active=new HashSet<>();
    int bytes,entries,offset;
    boolean damaged,limited;
    private boolean changed;

    boolean animated(String key) { return active.contains(key); }
    static Ref ref(CompoundTag row) {
        return new Ref(FilmObjects.mobKey(row.getString("Mob"),FilmObjects.actorId(row)),
                row.getInt(row.contains("CueTake")?"CueTake":"Take"));
    }
    FilmPose.Base base(Photo f,String key) {
        var base=bases.get(key);
        if (base!=null) return base;
        if (!key.startsWith("e/") || key.length()>320) return null;
        var art=FilmArt.read(f.film.art().getByteArray(key));
        if (art==null) return null;
        base=new FilmPose.Base(art);
        bases.put(key,base);
        return base;
    }
    boolean append(Photo f,Ref ref,int layout,int start,int end,byte[] delta) {
        if (start< -f.before() || end<start || end>f.end || ref.take<0) return false;
        var template=base(f,ref.key);
        if (template==null || template.layout()!=layout || template.decode(delta)==null) return false;
        return add(ref,template,start,end,delta);
    }
    private boolean add(Ref ref,FilmPose.Base template,int start,int end,byte[] delta) {
        if (bytes+delta.length+96>TOTAL || tracks.size()>=FilmArt.COUNT && !tracks.containsKey(ref)) {
            limited=true; return false;
        }
        var track=tracks.computeIfAbsent(ref,k->new FilmPose.Track(template));
        int n=track.entries.size();
        if (!track.add(start,end,delta)) return false;
        if (track.entries.size()>n) {
            entries++;
            bytes+=delta.length+96;
        }
        active.add(ref.key);
        changed=true;
        return true;
    }
    void load(Photo f) {
        offset=f.data.getInt("ArtOffset");
        damaged=f.data.getBoolean("PoseDamage");
        limited=f.data.getBoolean("PoseLimit");
        for (var raw:f.data.getList(KEY,10)) {
            var group=(CompoundTag)raw;
            var ref=new Ref(group.getString("Key"),group.getInt("Take"));
            var template=base(f,ref.key);
            if (template==null || template.layout()!=group.getInt("Layout") || ref.take<0) {
                damaged=true;continue;
            }
            for (var sample:group.getList("Poses",10)) {
                var row=(CompoundTag)sample;
                int t=row.getInt("T"),end=row.getInt("Last");
                var delta=row.getByteArray("XYZ");
                if (t< -f.before() || end<t || end>f.end || delta.length==0 || delta.length>FilmPose.MAX ||
                        row.getInt("Check")!=Arrays.hashCode(delta) || !add(ref,template,t,end,delta)) damaged=true;
                if (limited && bytes>=TOTAL-96) break;
            }
        }
        changed=damaged;
    }
    void save(CompoundTag data) {
        if (offset!=0) data.putInt("ArtOffset",offset);
        if (damaged) data.putBoolean("PoseDamage",true);
        if (limited) data.putBoolean("PoseLimit",true);
        if (!changed) return;
        var groups=new ListTag();
        for (var e:tracks.entrySet()) {
            var group=new CompoundTag();
            group.putString("Key",e.getKey().key);
            group.putInt("Take",e.getKey().take);
            group.putInt("Layout",e.getValue().base.layout());
            var poses=new ListTag();
            for (var span:e.getValue().entries.values()) {
                var row=new CompoundTag();
                row.putInt("T",span.start);row.putInt("Last",span.end);
                row.putByteArray("XYZ",span.delta);
                row.putInt("Check",Arrays.hashCode(span.delta));
                poses.add(row);
            }
            group.put("Poses",poses);
            groups.add(group);
        }
        if (groups.isEmpty()) data.remove(KEY); else data.put(KEY,groups);
        changed=false;
    }
    // Copies only retained samples. If the edit falls between observations, bake the exact cut pose.
    void cut(FilmMotion out,int from,int to) {
        out.offset=offset+from;
        out.limited=limited;out.damaged=damaged;
        for (var entry:tracks.entrySet()) {
            var ref=entry.getKey();
            var track=entry.getValue();
            out.bases.put(ref.key,track.base);
            var first=track.entries.floorEntry(from);
            if (first!=null && first.getValue().end<from) edge(out,ref,track,from,0);
            for (var span:track.entries.values()) {
                if (span.end<from) continue;
                if (span.start>to) break;
                out.add(ref,track.base,Math.max(0,span.start-from),Math.min(to,span.end)-from,span.delta);
            }
            var last=track.entries.floorEntry(to);
            if (last!=null && last.getValue().end<to) edge(out,ref,track,to,to-from);
        }
    }
    private static void edge(FilmMotion out,Ref ref,FilmPose.Track track,int t,int dst) {
        var p=track.at(t);
        if (p==null) return;
        var delta=FilmPose.pack(p,track.base.rest());
        if (delta!=null) out.add(ref,track.base,dst,dst,delta);
        else out.limited=true;
    }
    void describe(CompoundTag card) {
        if (entries!=0) {
            int from=Integer.MAX_VALUE,to=Integer.MIN_VALUE;
            for (var track:tracks.values()) {
                from=Math.min(from,track.entries.firstKey());
                to=Math.max(to,track.entries.lastEntry().getValue().end);
            }
            card.putInt("MotionActors",active.size());
            card.putInt("MotionStart",from);
            card.putInt("MotionEnd",to);
        }
        if (damaged) card.putBoolean("PoseDamage",true);
        if (limited) card.putBoolean("PoseLimit",true);
    }
}
