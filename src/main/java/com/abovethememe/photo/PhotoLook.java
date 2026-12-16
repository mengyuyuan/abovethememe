package com.abovethememe.photo;

import com.abovethememe.capability.sever.*;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/** Only the visible shell. Never copy disguise NBT, inventory, capabilities or AI into a pose. */
final class PhotoLook {
    static final String KEY="Looks";
    private static final String MISSING="missing";
    private static String read(ISeveredCapability cap) {
        if (cap==null) return "";
        if (cap.hasBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE)) {
            var kind=cap.getBorrowedDisguiseEntityId();
            if ("minecraft:player".equals(kind)) {
                var profile=cap.getBorrowedDisguiseNbt();
                String skin=profile==null?"":profile.getString("abovethememe:player_uuid");
                if (skin.length()==36) return "@"+skin;
            } else if (kind!=null && !kind.isBlank() && kind.length()<160) return kind;
        }
        return cap.hasSeveredTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE)?MISSING:"";
    }
    private static void apply(CompoundTag row,String look) {
        if (look.isEmpty() || look.length()>160) return;
        if (look.equals(MISSING)) row.putBoolean("MissingSkin",true);
        else if (look.startsWith("@")) {
            try {
                row.putUUID("Skin",UUID.fromString(look.substring(1)));
                row.remove("Mob");
                if (!row.contains("Name")) row.putString("Name","");
            } catch (IllegalArgumentException ignored) {}
        } else if (!look.equals("minecraft:player") && ResourceLocation.tryParse(look)!=null) {
            row.putString("Mob",look);
            row.remove("Sheared"); row.remove("Color"); row.remove("Coat");
        }
    }
    static void player(CompoundTag pose,ISeveredCapability cap) { apply(pose,read(cap)); }
    static void sample(ListTag list,int t,String model) {
        sample(list,t,new Appearance(model,0,0,new CompoundTag(),0));
    }
    private record Appearance(String model,int paper,int mouth,CompoundTag outfit,long aura) {
        static final Appearance EMPTY=new Appearance("",0,0,new CompoundTag(),0);
        boolean isEmpty() { return model.isEmpty() && paper==0 && mouth==0 && outfit.isEmpty() && aura==0; }
        Appearance after(long ticks) {
            var next=PhotoMob.after(outfit,ticks);
            return mouth==0 && next==outfit && aura==0 || ticks==0?this:
                    new Appearance(model,paper,PhotoGesture.advance(mouth,ticks),next,PhotoAlchemy.advance(aura,ticks));
        }
    }
    private static Appearance capture(LivingEntity actor) {
        var model=read(SeveredCapabilityProvider.existing(actor));
        int paper=PhotoFold.capture(actor);
        int mouth=PhotoGesture.mouth(actor);
        var outfit=PhotoMob.capture(actor);
        long aura=PhotoAlchemy.capture(actor);
        return model.isEmpty() && paper==0 && mouth==0 && outfit.isEmpty() && aura==0?
                Appearance.EMPTY:new Appearance(model,paper,mouth,outfit,aura);
    }
    private static Appearance saved(CompoundTag row) {
        return new Appearance(row.getString("View"),PhotoFold.read(row),row.getInt(PhotoGesture.MOUTH),
                PhotoMob.read(row),row.getLong(PhotoAlchemy.AURA));
    }
    private static void sample(ListTag list,int t,Appearance look) {
        var row=new CompoundTag();
        row.putInt("T",t); row.putString("View",look.model);
        PhotoFold.write(row,look.paper);
        PhotoGesture.writeMouth(row,look.mouth);
        PhotoAlchemy.put(row,look.aura);
        if (!look.outfit.isEmpty()) row.put(PhotoMob.KEY,look.outfit.copy());
        list.add(row);
    }
    static void track(CompoundTag track,int tick,LivingEntity actor) {
        var look=capture(actor);
        if (look.isEmpty() && !track.contains(KEY)) return;
        var list=track.getList(KEY,10);
        if (!list.isEmpty()) {
            var prior=list.getCompound(list.size()-1);
            if (saved(prior).after(tick-prior.getInt("T")).equals(look)) return;
        }
        sample(list,tick,look);
        track.put(KEY,list);
    }
    private static int upper(ListTag list,int time) {
        int lo=0,hi=list.size();
        while (lo<hi) {
            int mid=(lo+hi)>>>1;
            if (list.getCompound(mid).getInt("T")<=time) lo=mid+1; else hi=mid;
        }
        return lo;
    }
    static void pose(CompoundTag track,CompoundTag row) {
        if (!track.contains(KEY)) return;
        var list=track.getList(KEY,10);
        int i=upper(list,row.getInt("T"));
        if (i>0) {
            var look=list.getCompound(i-1);
            apply(row,look.getString("View"));
            PhotoAlchemy.put(row,PhotoAlchemy.advance(look.getLong(PhotoAlchemy.AURA),row.getInt("T")-look.getInt("T")));
            PhotoFold.write(row,PhotoFold.read(look));
            PhotoGesture.writeMouth(row,PhotoGesture.advance(look.getInt(PhotoGesture.MOUTH),
                    row.getInt("T")-look.getInt("T")));
        }
    }
    // One baseline and just the changes within the interpolation window, even during reverse playback.
    static void wardrobe(CompoundTag track,CompoundTag row,int time) {
        if (!track.contains(KEY)) return;
        var list=track.getList(KEY,10);
        var changes=new ListTag();
        int start=time-8;
        int first=upper(list,start);
        for (int i=Math.max(0,first-1);i<list.size() && changes.size()<17;i++) {
            var entry=list.getCompound(i);
            int tick=entry.getInt("T");
            if (tick>time+8) break;
            var state=PhotoMob.after(PhotoMob.read(entry),(long)start-tick);
            if (state.isEmpty() && changes.isEmpty()) continue;
            var change=state.copy();
            change.putInt("T",Math.max(start,tick));
            changes.add(change);
        }
        if (!changes.isEmpty()) row.put(PhotoMob.KEY,changes);
    }
    static void cut(CompoundTag piece,int start,int end) {
        if (!piece.contains(KEY)) return;
        var list=piece.getList(KEY,10);
        var out=new ListTag();
        int index=upper(list,start);
        for (int i=Math.max(0,index-1);i<list.size();i++) {
            var row=list.getCompound(i);
            int t=row.getInt("T");
            if (t>end) break;
            var model=saved(row).after(Math.max(0,start-t));
            if (!model.isEmpty() || !out.isEmpty()) sample(out,Math.max(t,start)-start,model);
        }
        if (out.isEmpty()) piece.remove(KEY); else piece.put(KEY,out);
    }

    // Ordinary animals have no extra per-frame data. Only actual appearance changes acquire a timeline.
    private final Map<UUID,NavigableMap<Long,Appearance>> history=new HashMap<>();
    void observe(LivingEntity actor,long now) {
        var look=capture(actor);
        var map=history.get(actor.getUUID());
        if (map==null && look.isEmpty() || map!=null && look.equals(map.lastEntry().getValue().after(now-map.lastKey()))) return;
        history.computeIfAbsent(actor.getUUID(),id->new TreeMap<>()).put(now,look);
    }
    void expire(Set<UUID> present,long oldest) {
        history.entrySet().removeIf(e->{
            if (!present.contains(e.getKey())) return true;
            var map=e.getValue();
            var from=map.floorKey(oldest);
            if (from!=null) map.headMap(from,false).clear();
            return map.size()==1 && map.firstEntry().getValue().isEmpty();
        });
    }
    void write(UUID id,CompoundTag row,long zero,int before) {
        write(id,row,zero,before,0);
    }
    void write(UUID id,CompoundTag row,long zero,int before,int end) {
        var map=history.get(id);
        if (map==null) return;
        var out=new ListTag();
        long from=zero-before;
        var first=map.floorEntry(from);
        if (first!=null && !first.getValue().isEmpty()) sample(out,-before,first.getValue().after(from-first.getKey()));
        map.subMap(from,false,zero+end,true).forEach((t,m)->sample(out,(int)(t-zero),m));
        if (!out.isEmpty()) row.put(KEY,out);
    }
    void load(UUID id,CompoundTag row,long zero) {
        for (var raw:row.getList(KEY,10)) {
            var r=(CompoundTag)raw;
            history.computeIfAbsent(id,k->new TreeMap<>()).put(zero+r.getInt("T"),saved(r));
        }
    }
}
