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
    private final PhotoLook looks=new PhotoLook();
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
        if (now%PERIOD==0) transition(animal,now);
    }
    void transition(LivingEntity animal,long now) {
        if (!(animal instanceof Mob) ||
                !BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType()).getNamespace().equals("minecraft")) return;
        looks.observe(animal,now);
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
        if (window==0) trails.clear();
        trails.values().removeIf(pages->{
            while (!pages.isEmpty()) {
                var p=pages.peekFirst();
                if ((int)now-p.samples[p.size-STRIDE]<=window) break;
                pages.removeFirst();
            }
            return pages.isEmpty();
        });
        looks.expire(trails.keySet(),now-window);
    }
    void save(CompoundTag root,long now,int window) {
        var entries=new ListTag();
        root.putLong("LookBase",now);
        trails.forEach((id,pages)->{
            var tag=new CompoundTag();
            tag.putUUID("Key",id);
            looks.write(id,tag,now,window);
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
            looks.load(id,row,root.getLong("LookBase"));
            var a=row.getIntArray("Points");
            for (int i=0;i+STRIDE<=a.length;i+=STRIDE) {
                int age=(int)now-a[i];
                if (age>=0 && age<=window) add(id,a[i],a[i+1],a[i+2],a[i+3],a[i+4]);
            }
        }
    }
    // Keep an expandable buffer only while developing. NBT, exports and reels
    // receive the used prefix, never the reserve capacity or a live entity.
    static final class Track {
        final CompoundTag row;
        final IntArrayList points;
        Track(CompoundTag row) {
            this.row=row;
            points=new IntArrayList(row.getIntArray("Points"));
        }
        void follow(int tick,LivingEntity e,boolean last) {
            row.putInt("Release",tick+1);
            // A dying body is still in the scene. A missing/unloaded entity has no death pose.
            boolean absent=e==null || e.isRemoved() || e.isInvisible();
            boolean hidden=!points.isEmpty() && points.getInt(points.size()-1)<0;
            if (tick>0 && hidden==absent && (absent || !last && tick%PERIOD!=0)) return;
            if (!absent) PhotoLook.track(row,tick,e);
            points.add(tick);
            points.add(e==null?0:coord(e.getX()));
            points.add(e==null?0:coord(e.getY()));
            points.add(e==null?0:coord(e.getZ()));
            points.add(absent?Integer.MIN_VALUE:flags(e));
        }
        void flush() {
            if (points.size()!=row.getIntArray("Points").length) row.putIntArray("Points",points.toIntArray());
        }
    }
    private static Track active(Photo f,CompoundTag row) {
        int i=row.getInt("Take");
        if (i<0 || i>=f.takes.size() || !row.hasUUID("Key")) return null;
        var track=f.takes.get(i).animals.get(row.getUUID("Key"));
        return track!=null && track.row==row?track:null;
    }
    void capture(PhotoTake take,LivingEntity actor,CompoundTag resident) {
        capture(take,actor,resident,0,null);
    }
    void arrive(PhotoTake take,LivingEntity actor,int tick,boolean born) {
        capture(take,actor,null,tick,born?"Newborn":"Reborn");
    }
    private void capture(PhotoTake take,LivingEntity actor,CompoundTag resident,int start,String arrival) {
        var pages=trails.get(actor.getUUID());
        var row=new CompoundTag();
        row.putString("Mob",BuiltInRegistries.ENTITY_TYPE.getKey(actor.getType()).toString());
        if (actor instanceof net.minecraft.world.entity.animal.horse.Horse horse) row.putInt("Coat",PhotoRide.coat(horse));
        if (actor.hasCustomName()) row.putString("Name",actor.getName().getString());
        row.putUUID("Key",resident==null?actor.getUUID():resident.getUUID("Role"));
        if (resident!=null) row.putUUID("CueActor",actor.getUUID());
        if (resident==null) row.putBoolean("Outside",true);
        row.putInt("Take",take.index);
        row.putFloat("Eye",actor.getEyeHeight());
        row.putFloat("Width",actor.getBbWidth());
        row.putFloat("Height",actor.getBbHeight());
        var track=new Track(row);
        var out=track.points;
        if (arrival!=null) {
            row.putBoolean(arrival,true);
            take.localActors.add(actor.getUUID());
        }
        if (arrival==null && pages!=null && take.before>0) for (var page:pages) for (int i=0;i<page.size;i+=STRIDE) {
            var a=page.samples;
            int time=a[i]-(int)take.taken;
            if (time< -take.before || time>=0) continue;
            var source=BlockPos.containing(a[i+1]/64.,a[i+2]/64.,a[i+3]/64.);
            if (!take.area.contains(take.film.key(source))) continue;
            out.add(time);
            out.addElements(out.size(),a,i+1,STRIDE-1);
        }
        if (resident!=null && out.isEmpty()) return;
        if (arrival==null && take.before>0) looks.write(actor.getUUID(),row,take.taken,take.before);
        track.follow(start,actor,true);
        take.film.list(TRACKS).add(row);
        if (resident==null) take.animals.put(actor.getUUID(),track);
        else {
            // At zero the sealed creature itself takes the place of the last historical pose.
            row.putInt("Release",0);
            track.flush();
        }
    }
    private static void edge(Photo from,CompoundTag track,int[] a,int t,int origin,IntArrayList out) {
        int lo=0,hi=a.length/STRIDE;
        while (lo<hi) {
            int mid=(lo+hi)>>>1;
            if (a[mid*STRIDE]<t) lo=mid+1; else hi=mid;
        }
        int b=lo*STRIDE, left=b-STRIDE;
        if (left<0 || b+STRIDE>a.length || a[b]==t || t>=track.getInt("Release")) return;
        if (!PhotoMotion.connects(from,pose(track,a,lo-1),pose(track,a,lo))) return;
        double fraction=(double)(t-a[left])/(a[b]-a[left]);
        out.add(t-origin);
        for (int i=1;i<=3;i++)
            out.add((int)Math.round(a[left+i]+fraction*((double)a[b+i]-a[left+i])));
        // Keep discrete attributes until their actual change. Packed angles wrap every 256 units.
        int flags=a[left+4]&0xff000000;
        for (int shift=0;shift<=16;shift+=8) {
            int first=a[left+4]>>>shift;
            int delta=(byte)((a[b+4]>>>shift)-first);
            flags|=((first+(int)Math.round(delta*fraction))&255)<<shift;
        }
        out.add(flags);
    }
    static void cut(Photo from,Photo to,int start,int end) {
        for (var raw:from.data.getList(TRACKS,10)) {
            var track=(CompoundTag)raw;
            if (track.getInt("Release")<=start) continue;
            var live=active(from,track);
            if (live!=null) live.flush();
            int[] a=track.getIntArray("Points");
            var out=new IntArrayList();
            edge(from,track,a,start,start,out);
            for (int i=0;i+STRIDE<=a.length;i+=STRIDE) {
                if (a[i]<start || a[i]>end) continue;
                out.add(a[i]-start);
                out.addElements(out.size(),a,i+1,STRIDE-1);
            }
            if (end>start) edge(from,track,a,end,start,out);
            if (out.isEmpty()) continue;
            var piece=track.copy();
            PhotoLook.cut(piece,start,end);
            piece.putInt("CueTake",track.getInt(track.contains("CueTake")?"CueTake":"Take"));
            piece.remove("Take");
            piece.putInt("Release",Math.min(end+1,track.getInt("Release"))-start);
            piece.putIntArray("Points",out.toIntArray());
            to.list(TRACKS).add(piece);
        }
    }
    // The cast index also sees samples that have not been flushed to the photo file yet.
    static void index(Photo f,PhotoCast cast) {
        for (var value:f.data.getList(TRACKS,10)) {
            var row=(CompoundTag)value;
            if (!row.hasUUID("Key")) continue;
            var live=active(f,row);
            var a=live==null?row.getIntArray("Points"):live.points.elements();
            int end=(live==null?a.length:live.points.size())/STRIDE;
            int release=row.getInt("Release");
            for (int i=0;i<end;i++) {
                int k=i*STRIDE,t=a[k];
                if (t>=release || a[k+4]<0) continue;
                int last=Math.min(release-1,t+4);
                if (i+1<end) last=Math.min(last,a[k+STRIDE]-1);
                cast.add(f,row,t,last,a[k+1]/64.,a[k+2]/64.,a[k+3]/64.);
            }
        }
    }
    private static CompoundTag pose(CompoundTag track,int[] a,int index) {
        var row=new CompoundTag();
        int i=index*STRIDE, bits=a[i+4];
        row.putInt("T",a[i]);
        row.putUUID("Key",track.getUUID("Key"));
        row.putString("Mob",track.getString("Mob"));
        if (track.contains("Coat")) row.putInt("Coat",track.getInt("Coat"));
        row.putBoolean("PastAnimal",true);
        row.putInt("CueTake",track.getInt(track.contains("CueTake")?"CueTake":"Take"));
        if (track.hasUUID("CueActor")) row.putUUID("CueActor",track.getUUID("CueActor"));
        if (track.getBoolean("Outside")) row.putBoolean("Outside",true);
        for (String k:List.of("Eye","Width","Height")) if (track.contains(k)) row.putFloat(k,track.getFloat(k));
        row.putDouble("X",a[i+1]/64.); row.putDouble("Y",a[i+2]/64.); row.putDouble("Z",a[i+3]/64.);
        row.putFloat("Yaw",(byte)bits*(360f/256));
        row.putFloat("Body",(byte)(bits>>8)*(360f/256));
        row.putFloat("Pitch",(byte)(bits>>16)*(360f/256));
        row.putBoolean("Baby",(bits&(1<<24))!=0);
        row.putBoolean("Ground",(bits&(1<<25))!=0);
        row.putInt("Color",(bits>>26)&15);
        row.putBoolean("Sheared",(bits&(1<<30))!=0);
        if (bits<0) row.putBoolean("Absent",true);
        PhotoLook.pose(track,row);
        return row;
    }

    static void project(Photo f,ListTag visible,Set<UUID> seen) {
        var tracks=f.data.getList(TRACKS,10);
        for (int n=tracks.size()-1;n>=0;n--) {
            var track=tracks.getCompound(n);
            if (f.time>=track.getInt("Release") || !track.hasUUID("Key")) continue;
            var live=active(f,track);
            var a=live==null?track.getIntArray("Points"):live.points.elements();
            int count=(live==null?a.length:live.points.size())/STRIDE;
            int lo=0,hi=count;
            while (lo<hi) {
                int mid=(lo+hi)>>>1;
                if (a[mid*STRIDE]<=f.time) lo=mid+1; else hi=mid;
            }
            if (lo==0 || a[(lo-1)*STRIDE]<PhotoReel.contiguousFrom(f,f.time)) continue;
            if (!seen.add(track.getUUID("Key"))) continue;
            var row=pose(track,a,lo-1);
            if (row.getBoolean("Absent")) continue;
            if (lo>=2) {
                var prior=pose(track,a,lo-2);
                if (PhotoMotion.connects(f,prior,row)) {
                    row.put("Behind",PhotoMotion.step(f,prior));
                    if (f.speed<0) {
                        var reverse=new ListTag();
                        for (int i=lo-3;i>=0 && prior.getInt("T")>f.time-8;i--) {
                            var older=pose(track,a,i);
                            if (!PhotoMotion.connects(f,older,prior)) break;
                            reverse.add(PhotoMotion.step(f,older));
                            prior=older;
                        }
                        if (!reverse.isEmpty()) row.put("Reverse",reverse);
                    }
                }
            }
            var ahead=new ListTag();
            var previous=row;
            for (int i=lo;i<count && a[i*STRIDE]<=Math.min(f.end,f.time+8);i++) {
                var next=pose(track,a,i);
                if (!PhotoMotion.connects(f,previous,next)) break;
                ahead.add(PhotoMotion.step(f,next));
                previous=next;
            }
            row.put("Ahead",ahead);
            PhotoLook.wardrobe(track,row,f.time);
            row.putInt("Moment",f.time);
            row.putBoolean("Moving",f.playing);
            row.putDouble("X",row.getDouble("X")+f.dx);
            row.putDouble("Z",row.getDouble("Z")+f.dz);
            visible.add(row);
        }
    }
}
