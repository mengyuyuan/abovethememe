package com.abovethememe.photo;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Sheep;

/** Compact rolling positions. Shutter subjects and local event participants share the same samples. */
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
        // The small rolling trail also covers modded mobs outside the renderer's
        // budget. A recorded mesh, when available, still supplies the animation.
        if (!(animal instanceof Mob) || animal instanceof com.abovethememe.entity.ImpostorEntity) return;
        looks.observe(animal,now);
        add(animal.getUUID(),(int)now,coord(animal.getX()),coord(animal.getY()),coord(animal.getZ()),flags(animal));
    }
    void leave(UUID id,long now) {
        var pages=trails.get(id);
        if (pages==null || pages.isEmpty()) return;
        var last=pages.peekLast();
        if (last.samples[last.size-1]>=0) add(id,(int)now,0,0,0,Integer.MIN_VALUE);
    }
    boolean returning(UUID id) {
        var pages=trails.get(id);
        if (pages==null || pages.isEmpty()) return false;
        var last=pages.peekLast();
        return last.samples[last.size-1]<0;
    }
    private void add(UUID id,int time,int x,int y,int z,int flags) {
        var pages=trails.computeIfAbsent(id,key->new ArrayDeque<>());
        var page=pages.peekLast();
        if (page!=null && page.size>0 && page.samples[page.size-STRIDE]==time) page.size-=STRIDE;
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
        ChunkPos lastChunk() {
            if (!row.getBoolean("Fallen")) for (int i=points.size()-STRIDE;i>=0;i-=STRIDE) {
                if (points.getInt(i)<0) break;
                if (points.getInt(i+4)>=0) return new ChunkPos(points.getInt(i+1)>>10,points.getInt(i+3)>>10);
            }
            return null;
        }
        void follow(int tick,LivingEntity e,boolean last) {
            follow(tick,e,last,e==null?PhotoAtlas.NONE:e.chunkPosition().toLong());
        }
        void follow(int tick,LivingEntity e,boolean last,long dest) {
            row.putInt("Release",tick+1);
            // A dying body is still in the scene. A missing/unloaded entity has no death pose.
            boolean absent=e==null || e.isRemoved() || e.isInvisible();
            boolean hidden=!points.isEmpty() && points.getInt(points.size()-1)<0;
            long src=absent?dest:e.chunkPosition().toLong();
            int dx=PhotoAtlas.dx(src,dest),dz=PhotoAtlas.dz(src,dest);
            if (!absent && !hidden && !points.isEmpty()) {
                int i=points.size()-STRIDE;
                if (points.getInt(i+1)>>10!=ChunkPos.getX(dest) || points.getInt(i+3)>>10!=ChunkPos.getZ(dest)) last=true;
            }
            if (tick>0 && hidden==absent && (absent || !last && tick%PERIOD!=0)) return;
            if (!absent) PhotoLook.track(row,tick,e);
            points.add(tick);
            points.add(absent?0:coord(e.getX()+dx));
            points.add(absent?0:coord(e.getY()));
            points.add(absent?0:coord(e.getZ()+dz));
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
    static CompoundTag description(LivingEntity actor) {
        var row=new CompoundTag();
        row.putString("Mob",BuiltInRegistries.ENTITY_TYPE.getKey(actor.getType()).toString());
        if (actor instanceof net.minecraft.world.entity.animal.horse.Horse horse) row.putInt("Coat",PhotoRide.coat(horse));
        row.putFloat("Eye",actor.getEyeHeight());
        row.putFloat("Width",actor.getBbWidth());
        row.putFloat("Height",actor.getBbHeight());
        return row;
    }
    private void history(PhotoTake take,UUID id,Track track,long zero,int end,boolean local) {
        String dim=take.world;
        var manager=Photos.current;
        if (manager!=null && take.worlds.size()>1) {
            for (var entry:manager.journey.histories.entrySet()) {
                if (entry.getValue().animals==this) dim=entry.getKey();
            }
        }
        historyPart(take,id,track,zero,end,local,dim);
        if (local || manager==null || take.worlds.size()<2) return;
        for (String other:take.worlds) {
            var h=manager.journey.histories.get(other);
            if (h==null || h.animals==this || !h.animals.trails.containsKey(id)) continue;
            var extra=new Track(new CompoundTag());
            h.animals.historyPart(take,id,extra,zero,end,false,other);
            merge(track,extra);
        }
    }
    private static void merge(Track track,Track extra) {
        if (extra.points.isEmpty()) return;
        var a=track.points;
        var b=extra.points;
        var merged=new IntArrayList(a.size()+b.size());
        int i=0,j=0;
        while (i<a.size() || j<b.size()) {
            if (i<a.size() && j<b.size() && a.elements()[i]==b.elements()[j]) {
                // Leave and arrival can share a tick. The real arrival wins over the missing pose.
                if (b.elements()[j+4]<0) j+=STRIDE; else i+=STRIDE;
                continue;
            }
            if (j>=b.size() || i<a.size() && a.elements()[i]<b.elements()[j]) {
                merged.addElements(merged.size(),a.elements(),i,STRIDE);
                i+=STRIDE;
            } else {
                merged.addElements(merged.size(),b.elements(),j,STRIDE);
                j+=STRIDE;
            }
        }
        a.clear();
        a.addAll(merged);
        if (!extra.row.contains(PhotoLook.KEY)) return;
        var changes=new java.util.TreeMap<Integer,CompoundTag>();
        for (var group:List.of(track,extra)) for (var raw:group.row.getList(PhotoLook.KEY,10)) {
            var look=(CompoundTag)raw;
            changes.put(look.getInt("T"),look);
        }
        var list=new ListTag();
        list.addAll(changes.values());
        track.row.put(PhotoLook.KEY,list);
    }
    private void historyPart(PhotoTake take,UUID id,Track track,long zero,int end,boolean local,String dim) {
        var pages=trails.get(id);
        if (pages==null || end<=-take.before) return;
        var out=track.points;
        for (var page:pages) for (int i=0;i<page.size;i+=STRIDE) {
            var a=page.samples;
            int time=a[i]-(int)zero;
            if (time< -take.before || time>=end) continue;
            // Positions are in 1/64 blocks. Arithmetic shift floors negative coordinates too.
            long key=ChunkPos.asLong(a[i+1]>>10,a[i+3]>>10);
            long dest=take.film.atlas.key(dim,key);
            // A legacy track may be decoded before its terrain is materialised.
            if (dest==PhotoAtlas.NONE && dim.equals(take.film.atlas.home) && take.area.contains(key)) dest=key;
            if (a[i+4]<0 || !(local?take.owns(dest):take.area.contains(dest))) {
                // Do not hold the last visible pose into an unloaded or out-of-frame column.
                if (!out.isEmpty() && out.getInt(out.size()-1)>=0) track.follow(time,null,true);
                continue;
            }
            out.add(time);
            out.add(a[i+1]+PhotoAtlas.dx(key,dest)*64);
            out.add(a[i+2]);
            out.add(a[i+3]+PhotoAtlas.dz(key,dest)*64);
            out.add(a[i+4]);
        }
        looks.write(id,track.row,zero,take.before,end);
    }
    // An observed encounter can outlive both participants. Recover their recorded poses
    // without resolving an entity from disk or creating an independent studio resident.
    void encounter(PhotoTake take,UUID id,CompoundTag body,Mob current,long zero,int end) {
        var row=body.copy();
        row.putUUID("Key",id);
        row.putInt("Take",take.index);
        row.putBoolean("Encounter",true);
        var track=new Track(row);
        history(take,id,track,zero,end,true);
        if (take.outside) {
            if (track.points.isEmpty() && current==null) return;
            row.putBoolean("Outside",true);
            long dest=current==null?PhotoAtlas.NONE:take.mapped((net.minecraft.server.level.ServerLevel)current.level(),current.chunkPosition().toLong());
            track.follow(end,current!=null && take.owns(dest)?current:null,true,dest);
            take.localActors.add(id);
        } else {
            if (track.points.isEmpty()) return;
            row.putInt("Release",0);
        }
        take.film.list(TRACKS).add(row);
        take.animals.put(id,track);
    }
    private void capture(PhotoTake take,LivingEntity actor,CompoundTag resident,int start,String arrival) {
        var row=description(actor);
        if (actor.hasCustomName()) row.putString("Name",actor.getName().getString());
        row.putUUID("Key",resident==null?actor.getUUID():resident.getUUID("Role"));
        if (resident!=null) row.putUUID("CueActor",actor.getUUID());
        if (resident==null) row.putBoolean("Outside",true);
        row.putInt("Take",take.index);
        var track=new Track(row);
        if (arrival!=null) {
            row.putBoolean(arrival,true);
            take.localActors.add(actor.getUUID());
        } else history(take,actor.getUUID(),track,take.taken,0,false);
        if (resident!=null && track.points.isEmpty()) return;
        long dest=take.mapped((net.minecraft.server.level.ServerLevel)actor.level(),actor.chunkPosition().toLong());
        track.follow(start,actor,true,dest==PhotoAtlas.NONE?actor.chunkPosition().toLong():dest);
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
