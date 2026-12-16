package com.abovethememe.photo;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Sheep;

/** Compact rolling positions. Only animals actually included by a shutter enter the portable file. */
final class AnimalHistory {
    private static final int STRIDE=5, PERIOD=4;
    private static final String TRACKS="AnimalTracks";
    // Relative times use wrapping subtraction, including when a save crosses Integer.MAX_VALUE.
    // Roughly 90 KB per continuously loaded animal at the default 15 minutes.
    private static final class Page {
        final int[] samples=new int[128*STRIDE];
        int size;
    }
    private final Map<UUID,Deque<Page>> trails=new HashMap<>();
    private static int angle(float a) { return Math.round(a*256/360)&255; }
    private static int coord(double n) { return (int)Math.round(n*64); }
    private static int flags(LivingEntity animal) {
        int bits=angle(animal.getYHeadRot()) | angle(animal.yBodyRot)<<8 | angle(animal.getXRot())<<16;
        if (animal.isBaby()) bits|=1<<24;
        if (animal.onGround()) bits|=1<<25;
        if (animal instanceof Sheep s) bits|=s.getColor().getId()<<26 | (s.isSheared()?1<<30:0);
        if (animal.isInvisible()) bits|=1<<31;
        return bits;
    }
    void observe(LivingEntity animal,long now) {
        if (now%PERIOD!=0 || !(animal instanceof Mob) ||
                !BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType()).getNamespace().equals("minecraft")) return;
        add(animal.getUUID(),(int)now,coord(animal.getX()),coord(animal.getY()),coord(animal.getZ()),flags(animal));
    }
    private void add(UUID id,int time,int x,int y,int z,int flags) {
        var pages=trails.computeIfAbsent(id,key->new ArrayDeque<>());
        var page=pages.peekLast();
        if (page==null || page.size==page.samples.length) pages.addLast(page=new Page());
        page.samples[page.size++]=time;
        page.samples[page.size++]=x;
        page.samples[page.size++]=y;
        page.samples[page.size++]=z;
        page.samples[page.size++]=flags;
    }
    void expire(long now,int window) {
        if (window==0) { trails.clear(); return; }
        trails.values().removeIf(pages->{
            while (!pages.isEmpty()) {
                var p=pages.peekFirst();
                if ((int)now-p.samples[p.size-STRIDE]<=window) break;
                pages.removeFirst();
            }
            return pages.isEmpty();
        });
    }
    void save(CompoundTag root) {
        var entries=new ListTag();
        trails.forEach((id,pages)->{
            var tag=new CompoundTag();
            tag.putUUID("Key",id);
            var samples=new IntArrayList();
            for (var p:pages) samples.addElements(samples.size(),p.samples,0,p.size);
            tag.putIntArray("Points",samples.toIntArray());
            entries.add(tag);
        });
        root.put(TRACKS,entries);
    }
    void load(CompoundTag root,long now,int window) {
        for (var raw:root.getList(TRACKS,10)) {
            var row=(CompoundTag)raw;
            var id=row.getUUID("Key");
            var a=row.getIntArray("Points");
            for (int i=0;i+STRIDE<=a.length;i+=STRIDE) {
                int age=(int)now-a[i];
                if (age>=0 && age<=window) add(id,a[i],a[i+1],a[i+2],a[i+3],a[i+4]);
            }
        }
    }
    void capture(PhotoTake take,LivingEntity actor,CompoundTag resident) {
        var pages=trails.get(actor.getUUID());
        if (pages==null || take.before==0) return;
        var out=new IntArrayList();
        for (var page:pages) for (int i=0;i<page.size;i+=STRIDE) {
            var a=page.samples;
            int time=a[i]-(int)take.taken;
            if (time< -take.before || time>=0) continue;
            var source=BlockPos.containing(a[i+1]/64.,a[i+2]/64.,a[i+3]/64.);
            if (!take.area.contains(take.film.key(source))) continue;
            out.add(time);
            out.addElements(out.size(),a,i+1,STRIDE-1);
        }
        if (out.isEmpty()) return;
        out.add(0);
        out.add(coord(actor.getX())); out.add(coord(actor.getY())); out.add(coord(actor.getZ())); out.add(flags(actor));
        var track=new CompoundTag();
        track.putString("Mob",resident.getCompound("Body").getString("id"));
        track.putUUID("Key",resident.getUUID("Role"));
        track.putIntArray("Points",out.toIntArray());
        take.film.list(TRACKS).add(track);
    }
    static void cut(Photo from,Photo to,int start,int end) {
        for (var raw:from.data.getList(TRACKS,10)) {
            var track=(CompoundTag)raw;
            if (track.getInt("Release")<=start) continue;
            int[] a=track.getIntArray("Points");
            var out=new IntArrayList();
            for (int i=0;i+STRIDE<=a.length;i+=STRIDE) {
                if (a[i]<start || a[i]>end) continue;
                out.add(a[i]-start);
                out.addElements(out.size(),a,i+1,STRIDE-1);
            }
            if (out.isEmpty()) continue;
            var piece=track.copy();
            piece.putInt("Release",track.getInt("Release")-start);
            piece.putIntArray("Points",out.toIntArray());
            to.list(TRACKS).add(piece);
        }
    }
    private static CompoundTag pose(CompoundTag track,int[] a,int index) {
        var row=new CompoundTag();
        int i=index*STRIDE, bits=a[i+4];
        row.putInt("T",a[i]);
        row.putUUID("Key",track.getUUID("Key"));
        row.putString("Mob",track.getString("Mob"));
        row.putBoolean("PastAnimal",true);
        row.putDouble("X",a[i+1]/64.); row.putDouble("Y",a[i+2]/64.); row.putDouble("Z",a[i+3]/64.);
        row.putFloat("Yaw",(byte)bits*(360f/256));
        row.putFloat("Body",(byte)(bits>>8)*(360f/256));
        row.putFloat("Pitch",(byte)(bits>>16)*(360f/256));
        row.putBoolean("Baby",(bits&(1<<24))!=0);
        row.putBoolean("Ground",(bits&(1<<25))!=0);
        row.putInt("Color",(bits>>26)&15);
        row.putBoolean("Sheared",(bits&(1<<30))!=0);
        if (bits<0) row.putBoolean("Absent",true);
        return row;
    }

    static void project(Photo f,ListTag visible) {
        for (var raw:f.data.getList(TRACKS,10)) {
            var track=(CompoundTag)raw;
            if (f.time>=track.getInt("Release") || !track.hasUUID("Key")) continue;
            var a=track.getIntArray("Points");
            int lo=0,hi=a.length/STRIDE;
            while (lo<hi) {
                int mid=(lo+hi)>>>1;
                if (a[mid*STRIDE]<=f.time) lo=mid+1; else hi=mid;
            }
            if (lo==0 || a[(lo-1)*STRIDE]<PhotoReel.contiguousFrom(f,f.time)) continue;
            var row=pose(track,a,lo-1);
            if (row.getBoolean("Absent")) continue;
            if (lo>=2) {
                var prior=pose(track,a,lo-2);
                if (PhotoMotion.connects(f,prior,row)) row.put("Behind",PhotoMotion.step(f,prior));
            }
            var ahead=new ListTag();
            var previous=row;
            for (int i=lo;i<a.length/STRIDE && a[i*STRIDE]<=Math.min(f.end,f.time+8);i++) {
                var next=pose(track,a,i);
                if (!PhotoMotion.connects(f,previous,next)) break;
                ahead.add(PhotoMotion.step(f,next));
                previous=next;
            }
            row.put("Ahead",ahead);
            row.putInt("Moment",f.time);
            row.putBoolean("Moving",f.playing);
            row.putDouble("X",row.getDouble("X")+f.dx);
            row.putDouble("Z",row.getDouble("Z")+f.dz);
            visible.add(row);
        }
    }
}
