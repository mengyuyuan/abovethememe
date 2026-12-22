package com.abovethememe.photo;

import java.util.*;
import net.minecraft.nbt.*;

/** Changes are indexed by the person in the original shot, never the replay entity.
 * Static bodies keep the old s/UUID entry. Multiple takes and returning outfits share pixels. */
final class SkinTrack {
    private static final String KEY="WardrobeChanges";
    static final String[] LAYERS={"FilmBody","FilmCape","FilmWings"};
    static final int MAX=4096;
    private record Channel(UUID person,int take,int part) {}
    private final Map<Channel,NavigableMap<Integer,String>> tracks=new HashMap<>();
    private final CompoundTag data;
    private int count;

    SkinTrack(CompoundTag data) {
        this.data=data;
        var art=data.getCompound(FilmArt.KEY);
        for (var tag:data.getList(KEY,10)) {
            if (count>=MAX) break;
            var row=(CompoundTag)tag;
            int part=row.getInt("Part"),take=row.getInt("Take");
            if (!row.hasUUID("Who") || part<0 || part>=LAYERS.length || take<0) continue;
            var ref=new Channel(row.getUUID("Who"),take,part);
            String key=row.getString("Style");
            if (!key.isEmpty() && (!matches(ref,key) || !art.contains(key))) continue;
            tracks.computeIfAbsent(ref,k->new TreeMap<>()).put(row.getInt("T"),key);
            count++;
        }
    }
    private static boolean matches(Channel ref,String key) {
        return ref.part==0 && key.equals("s/"+ref.person) ||
                key.length()==66 && key.startsWith(ref.part==0?"s/":"c/");
    }
    private void add(Channel ref,int t,String key) {
        if (count>=MAX) return;
        var line=tracks.computeIfAbsent(ref,k->new TreeMap<>());
        if (line.containsKey(t)) return;
        var before=line.lowerEntry(t);
        if (before!=null && before.getValue().equals(key)) return;
        line.put(t,key);
        var row=new CompoundTag();
        row.putUUID("Who",ref.person);row.putInt("Take",ref.take);row.putInt("Part",ref.part);
        row.putInt("T",t);row.putString("Style",key);
        if (!data.contains(KEY)) data.put(KEY,new ListTag());
        data.getList(KEY,10).add(row);
        count++;
    }
    void receive(Photo f,int take,int t,UUID person,int part,String key,byte[] bytes) {
        if (count>=MAX || part<0 || part>=LAYERS.length) return;
        var ref=new Channel(person,take,part);
        var art=f.film.art();
        if (key.isEmpty()) {
            if (part==0 || bytes!=null) return;
        } else {
            if (!matches(ref,key)) return;
            if (!art.contains(key)) {
                if (bytes==null || !FilmArt.valid(key,bytes) || art.size()>=FilmArt.COUNT ||
                        FilmArt.used(art)+bytes.length>FilmArt.TOTAL) return;
                f.film.received(key,bytes);
            }
        }
        add(ref,t,key);
        f.dirty=true;
    }
    void project(CompoundTag message,int time) {
        if (tracks.isEmpty()) return;
        for (var raw:message.getList("Poses",10)) {
            var row=(CompoundTag)raw;
            if (!row.hasUUID("Skin") || row.getBoolean("MissingSkin")) continue;
            for (int part=0;part<LAYERS.length;part++) {
                var line=tracks.get(new Channel(row.getUUID("Skin"),row.getInt("Take"),part));
                if (line==null) continue;
                var entry=line.floorEntry(time);
                if (entry!=null) row.putString(LAYERS[part],entry.getValue());
            }
        }
    }
    void cut(SkinTrack out,int from,int to) {
        tracks.forEach((ref,line)->{
            var initial=line.floorEntry(from);
            if (initial!=null) out.add(ref,0,initial.getValue());
            line.subMap(from,false,to,true).forEach((t,key)->out.add(ref,t-from,key));
        });
        // A clip inherits the shutter pixels, but not costumes used only outside the cut.
        var keep=new HashSet<String>();
        for (var timeline:out.tracks.values()) keep.addAll(timeline.values());
        var art=out.data.getCompound(FilmArt.KEY);
        for (var key:new HashSet<>(art.getAllKeys()))
            if (key.length()==66 && (key.startsWith("s/") || key.startsWith("c/")) && !keep.contains(key))
                art.remove(key);
    }
}
