package com.abovethememe.photo;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** One piece per object, source column and ten-second strip. No item NBT or entity snapshots. */
final class PhotoProps {
    static final String KEY="Props";
    static final int LENGTH=200;
    static final int DROP=1,XP=2,ARROW=3,TRIDENT=4,THROWN=5,SPECTRAL=6;
    static final int FALL=12,FUSE=13,MIST=14;
    private static final double ANGLE=360.0/65536;
    private static final int WIDTH=4;
    static final class Page {
        final UUID id;
        final long start,chunk;
        final int age,kind,count;
        final String item;
        int span,used;
        int[] trail=new int[WIDTH];
        PhotoRide ride;
        PhotoDayun rig;
        CompoundTag block;
        boolean settled;
        int fuse;
        int tint=-1;
        String emitter="";
        private int[] drive;

        Page(UUID id,long start,long chunk,int age,int kind,String item,int count) {
            this.id=id; this.start=start; this.chunk=chunk; this.age=age;
            this.kind=kind; this.item=item; this.count=count;
        }
        // x and z are local unsigned 16-bit coordinates, y signed, angles modulo one turn.
        void sample(int t,Vec3 at,float yaw,float pitch) {
            sample(t,at,yaw,pitch,0);
        }
        void sample(int t,Vec3 at,float yaw,float pitch,int state) {
            int xz=((Mth.floor(at.x*4096-ChunkPos.getX(chunk)*65536.0)&65535)<<16)
                    |(Mth.floor(at.z*4096-ChunkPos.getZ(chunk)*65536.0)&65535);
            int y=Mth.floor(at.y*4096);
            int angles=((int)Math.round(yaw/ANGLE)<<16)|((int)Math.round(pitch/ANGLE)&65535);
            if (used!=0) {
                int previous=drive==null?0:drive[used/WIDTH-1];
                if (trail[used-3]==xz && trail[used-2]==y && trail[used-1]==angles && state==previous) {
                    span=t;
                    return;
                }
                // Hold exactly until the last still tick, even after a long pause on the ground.
                if (span>trail[used-WIDTH]) point(span,trail[used-3],trail[used-2],trail[used-1],previous);
            }
            point(t,xz,y,angles,state);
            span=t;
        }
        private void point(int t,int xz,int y,int angles,int state) {
            if (used==trail.length) trail=Arrays.copyOf(trail,Math.min(WIDTH*LENGTH,used*2));
            if (state!=0 && drive==null) drive=new int[trail.length/WIDTH];
            if (drive!=null) {
                if (used/WIDTH==drive.length) drive=Arrays.copyOf(drive,trail.length/WIDTH);
                drive[used/WIDTH]=state;
            }
            trail[used++]=t; trail[used++]=xz; trail[used++]=y; trail[used++]=angles;
        }
        static Page read(CompoundTag row,long start) {
            int[] points=row.getIntArray("Trail");
            int span=row.getInt("Span"),kind=row.getInt("Kind");
            if (!row.hasUUID("Object") || kind<DROP || kind>MIST || span<0 || span>=LENGTH
                    || points.length<WIDTH || points.length>WIDTH*(span+1) || points.length%WIDTH!=0
                    || points[0]!=0 || row.getString("Item").length()>256) return null;
            for (int i=WIDTH;i<points.length;i+=WIDTH)
                if (points[i]<=points[i-WIDTH] || points[i]>span) return null;
            var page=new Page(row.getUUID("Object"),start,row.getLong("Chunk"),row.getInt("Age"),
                    kind,row.getString("Item"),Math.max(1,row.getInt("N")));
            page.trail=points; page.used=points.length; page.span=span;
            if ((kind==THROWN || kind==DROP || kind==MIST) && row.contains("Tint",3))
                page.tint=row.getInt("Tint")&PhotoAlchemy.RGB;
            if (kind==THROWN && page.tint>=0) page.settled=row.getBoolean("Settled");
            if (kind==MIST) {
                if (page.tint<0) return null;
                page.emitter=row.getString("Emitter");
                if (!PhotoCues.known(page.emitter)) return null;
            }
            if (kind==FALL) {
                page.block=PhotoPistons.appearance(row.getCompound("Falling"),true);
                if (page.block==null) return null;
                page.settled=row.getBoolean("Settled");
            } else if (kind==FUSE) {
                page.fuse=row.getInt("Fuse");
                if (!row.contains("Fuse") || page.fuse<span) return null;
            } else if (kind==PhotoDayun.TRUCK) {
                page.rig=PhotoDayun.read(row,span);
                if (page.rig==null) return null;
            } else if (kind>=PhotoRide.BOAT && kind<=PhotoRide.HORSE) {
                page.ride=PhotoRide.read(row);
                if (page.ride==null) return null;
            }
            if ((page.ride!=null || kind==PhotoDayun.FLAT || kind==MIST) && row.contains("Drive")) {
                page.drive=row.getIntArray("Drive");
                if (page.drive.length!=points.length/WIDTH) return null;
                if (kind==MIST) for (int value:page.drive)
                    if (value < ~32768 || value>32768) return null;
                if (kind==PhotoDayun.FLAT) for (int value:page.drive)
                    if ((value&~63)!=0 || (value&7)>5) return null;
            }
            return page;
        }
        // All motion ticks have a point. Unrepresented ticks repeat the previous position.
        private int floor(int t) {
            int lo=0,hi=used/WIDTH;
            while (hi-lo>1) {
                int mid=(lo+hi)>>>1;
                if (trail[mid*WIDTH]<=t) lo=mid; else hi=mid;
            }
            return lo*WIDTH;
        }
        CompoundTag write(int from,int until,long column) {
            int a=floor(from),b=floor(until);
            var points=Arrays.copyOfRange(trail,a,b+WIDTH);
            points[0]=0;
            for (int i=WIDTH;i<points.length;i+=WIDTH) points[i]-=from;
            var row=new CompoundTag();
            row.putUUID("Object",id);
            row.putLong("Chunk",column);
            row.putInt("Age",age+from);
            row.putByte("Kind",(byte)kind);
            if (!item.isEmpty()) row.putString("Item",item);
            if (count!=1) row.putInt("N",count);
            row.putInt("Span",until-from);
            row.putIntArray("Trail",points);
            if (ride!=null) ride.write(row);
            if (rig!=null) rig.write(row,from,until);
            if (kind==FUSE) row.putInt("Fuse",fuse-from);
            if (kind==FALL) row.put("Falling",block.copy());
            if (tint>=0) row.putInt("Tint",tint);
            if (kind==MIST) row.putString("Emitter",emitter);
            if (settled && until==span) row.putBoolean("Settled",true);
            if (drive!=null) row.putIntArray("Drive",Arrays.copyOfRange(drive,a/WIDTH,b/WIDTH+1));
            return row;
        }
    }

    // Several shutters may reference the same growing page. Only the selected part leaves the server.
    private static final class Slice {
        final Page page;
        final int take,t,lo,hi;
        CompoundTag saved;
        long column;
        Slice(Page page,int take,int t,int lo,int hi) {
            this.column=page.chunk;
            this.page=page; this.take=take; this.t=t; this.lo=lo; this.hi=hi;
        }
        int end() { return t+Math.min(hi,page.span)-lo; }
        CompoundTag write(int first,int last,long chunk) {
            var row=page.write(lo+first-t,lo+last-t,chunk);
            row.putInt("T",first);
            if (take!=0) row.putInt("Take",take);
            return row;
        }
    }
    private final Map<Page,Slice> slices=new LinkedHashMap<>();
    private final Map<Integer,List<Slice>> buckets=new HashMap<>();
    private void add(Slice s) {
        if (s.lo>s.hi || s.lo>s.page.span || slices.putIfAbsent(s.page,s)!=null) return;
        int a=Math.floorDiv(s.t,LENGTH),b=Math.floorDiv(s.t+s.hi-s.lo,LENGTH);
        for (int i=a;i<=b;i++) buckets.computeIfAbsent(i,k->new ArrayList<>()).add(s);
    }
    void attach(PhotoTake shot,Page page,long zero) {
        attach(shot,page,zero,page.chunk);
    }
    void attach(PhotoTake shot,Page page,long zero,long column) {
        long offset=page.start-zero;
        if (offset>shot.after || offset+page.span < -shot.before) return;
        int lo=Math.max(0,-shot.before-(int)offset),hi=Math.min(LENGTH-1,shot.after-(int)offset);
        if (shot.after==0) hi=Math.min(hi,page.span);
        var s=new Slice(page,shot.index,(int)offset+lo,lo,hi);
        s.column=column;
        add(s);
    }
    void load(Photo f) {
        for (Tag raw:f.data.getList(KEY,10)) {
            var row=(CompoundTag)raw;
            int t=row.getInt("T");
            if (t < -f.before() || t>f.end || !f.terrain.containsKey(row.getLong("Chunk"))) continue;
            var page=Page.read(row,t);
            if (page!=null) add(new Slice(page,row.getInt("Take"),t,0,Math.min(page.span,f.end-t)));
        }
    }
    void save(CompoundTag data) {
        if (slices.isEmpty()) return;
        var rows=new ListTag();
        for (var s:slices.values()) {
            if (s.saved==null || s.saved.getInt("Span")!=s.end()-s.t)
                s.saved=s.write(s.t,s.end(),s.column);
            rows.add(s.saved);
        }
        data.put(KEY,rows);
    }
    void cut(PhotoProps dest,int from,int to) {
        for (var s:slices.values()) {
            int a=Math.max(from,s.t),b=Math.min(to,s.end());
            if (a<=b) dest.add(new Slice(s.page,s.take,a-from,s.lo+a-s.t,s.lo+b-s.t));
        }
    }
    void window(Photo f,Vec3 eye,CompoundTag packet) {
        if (buckets.isEmpty() || PhotoReel.gap(f,f.time)) return;
        int from=Math.max(-f.before(),f.time-8),to=Math.min(f.end,f.time+8);
        for (var raw:f.data.getList("Cuts",10)) {
            var gap=(CompoundTag)raw;
            if (gap.getInt("In")>f.time) to=Math.min(to,gap.getInt("In")-1);
            if (gap.getInt("Out")<f.time) from=Math.max(from,gap.getInt("Out")+1);
        }
        var rows=new ListTag();
        int startBucket=Math.floorDiv(from,LENGTH);
        for (int i=startBucket;i<=Math.floorDiv(to,LENGTH);i++) {
            var bucket=buckets.get(i);
            if (bucket==null) continue;
            for (var s:bucket) {
                if (i>startBucket && Math.floorDiv(s.t,LENGTH)<i) continue;
                int first=Math.max(from,s.t),last=Math.min(to,s.end());
                if (first>last) continue;
                int x=ChunkPos.getX(s.column)+(f.dx>>4),z=ChunkPos.getZ(s.column)+(f.dz>>4);
                if (Math.abs(x*16.0+8-eye.x)>104 || Math.abs(z*16.0+8-eye.z)>104) continue;
                rows.add(s.write(first,last,ChunkPos.asLong(x,z)));
                if (s.page.kind==FALL) f.film.inFlight(s.page.block);
                if (s.page.kind==FUSE) packet.putBoolean("FuseTrail",true);
                if (s.page.kind==MIST) packet.putBoolean("Mist",true);
            }
        }
        if (!rows.isEmpty()) packet.put(KEY,rows);
    }

    record Pose(Vec3 at,float yaw,float pitch,float age,int state,com.abovethememe.core.dayun.DayunPose truck) {}
    private static int state(CompoundTag row,int i) {
        return row.contains("Drive")?row.getIntArray("Drive")[i/WIDTH]:0;
    }
    private static int mix(int kind,int a,int b,double u) {
        if (a==b || u==0 || kind==PhotoDayun.FLAT) return a;
        // Waiting, exposure and a sudden radius loss on contact are discrete observations.
        if (kind==MIST) return (a^b)<0 || Math.abs(b-a)>256?a:(int)Math.round(Mth.lerp(u,a,b));
        int hi=(a>>>16)+(int)Math.round((short)((b>>>16)-(a>>>16))*u);
        int lo=kind==PhotoRide.HORSE?
                (int)Math.round(Mth.lerp(u,a&255,b&255)) | (int)Math.round(Mth.lerp(u,a>>8&255,b>>8&255))<<8:
                (a+(int)Math.round((short)(b-a)*u))&65535;
        return hi<<16 | lo;
    }
    private static Vec3 at(long column,int[] path,int i) {
        return new Vec3(ChunkPos.getX(column)*16.0+(path[i+1]>>>16)/4096.0,path[i+2]/4096.0,
                ChunkPos.getZ(column)*16.0+(path[i+1]&65535)/4096.0);
    }
    static Pose pose(ListTag rows,CompoundTag row,double frame) {
        double elapsed=frame-row.getInt("T");
        if (elapsed<0 || elapsed>=row.getInt("Span")+1) return null;
        // Landing and breakage are interpolation endpoints. The surface or splash takes over.
        if (row.getBoolean("Settled") && elapsed>=row.getInt("Span")) return null;
        int[] path=row.getIntArray("Trail");
        int i=0;
        while (i+WIDTH<path.length && path[i+WIDTH]<=elapsed) i+=WIDTH;
        long key=row.getLong("Chunk");
        Vec3 a=at(key,path,i),b=a;
        int origin=path[i+3],end=origin;
        int kind=row.getInt("Kind"),drive=state(row,i),target=drive;
        double u=elapsed-(int)elapsed;
        CompoundTag following=null;
        if (i+WIDTH<path.length && path[i+WIDTH]==(int)elapsed+1) {
            b=at(key,path,i+WIDTH);
            end=path[i+WIDTH+3];
            target=state(row,i+WIDTH);
        } else if (u>0 && (int)elapsed==row.getInt("Span")) {
            // Consecutive pages can cross a column seam. Never bridge an unloaded or cut tick.
            for (Tag raw:rows) {
                var next=(CompoundTag)raw;
                if (next.getInt("T")!=Mth.floor(frame)+1 || next.getInt("Take")!=row.getInt("Take")
                        || next.getInt("Kind")!=kind || !next.getUUID("Object").equals(row.getUUID("Object"))) continue;
                var other=next.getIntArray("Trail");
                b=at(next.getLong("Chunk"),other,0); end=other[3];
                target=state(next,0);
                following=next;
                break;
            }
        }
        if (kind>=PhotoRide.BOAT && a.distanceToSqr(b)>16) u=0;
        float age=(float)(row.getInt("Age")+elapsed);
        var truck=kind==PhotoDayun.TRUCK?PhotoDayun.pose(row,(int)elapsed,following,(float)u,age):null;
        int state=kind==FUSE?row.getInt("Fuse")-(int)elapsed:mix(kind,drive,target,u);
        return new Pose(a.lerp(b,u),angle(origin>>>16,end>>>16,u),angle(origin,end,u),age,state,truck);
    }
    private static float angle(int a,int b,double u) {
        return (float)(((short)a+(short)(b-a)*u)*ANGLE);
    }
}
