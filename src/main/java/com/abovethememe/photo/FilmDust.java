package com.abovethememe.photo;

import java.nio.ByteBuffer;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** Short, independently seekable samples of the particles the photographer actually saw.
 * File coordinates stay in the source world. No particle factory or resource path is sent. */
final class FilmDust {
    static final String KEY="FilmDust", ICONS="FilmSprites";
    static final int STRIDE=33, COUNT=96, ICON_LIMIT=128, TOTAL=8<<20, CACHE=40;
    static final int TILE=32, MAX_TILE=3+TILE*TILE*4;
    record Dot(int id,long icon,double x,double y,double z,float size,float roll,int color,int light) {
        long cell() { return ChunkPos.asLong(BlockPos.containing(x,y,z)); }
        private static int fraction(double x) { return (int)((x-Math.floor(x))*1024); }
        void put(ByteBuffer data) {
            data.putInt(id).putLong(icon).putLong(BlockPos.containing(x,y,z).asLong());
            data.putInt(fraction(x)<<20|fraction(y)<<10|fraction(z));
            data.putShort((short)Math.min(65535,Math.max(1,Math.round(size*4096))));
            data.putShort((short)Math.round(Math.IEEEremainder(roll,Math.PI*2)*32768/Math.PI));
            data.putInt(color).put((byte)((light>>>16&240)|(light>>>4&15)));
        }
        static Dot read(ByteBuffer data) {
            int id=data.getInt();long icon=data.getLong();
            var b=BlockPos.of(data.getLong());
            int f=data.getInt();
            float scale=Short.toUnsignedInt(data.getShort())/4096f,angle=(float)(data.getShort()*Math.PI/32768);
            int color=data.getInt(),light=data.get()&255;
            return new Dot(id,icon,b.getX()+((f>>>20)&1023)/1024d,b.getY()+((f>>>10)&1023)/1024d,
                    b.getZ()+(f&1023)/1024d,scale,angle,color,(light&240)<<16|(light&15)<<4);
        }
        Dot between(Dot next,float u) {
            if (next==null || id!=next.id || u<=0) return this;
            if (u>=1) return next;
            double dx=next.x-x,dy=next.y-y,dz=next.z-z;
            if (dx*dx+dy*dy+dz*dz>16*16) return this;
            return new Dot(id,icon,x+dx*u,y+dy*u,z+dz*u,size+(next.size-size)*u,
                    roll+(float)Math.IEEEremainder(next.roll-roll,Math.PI*2)*u,FilmTint.mix(color,next.color,u),light);
        }
    }
    static long digest(byte[] pixels) {
        return Long.parseUnsignedLong(AvatarData.hash(pixels).substring(0,16),16);
    }
    static boolean valid(byte[] pixels) {
        return pixels.length>=7 && pixels.length<=MAX_TILE && pixels[0]==1 &&
                pixels[1]>0 && pixels[1]<=TILE && pixels[2]>0 && pixels[2]<=TILE &&
                pixels.length==3+pixels[1]*pixels[2]*4;
    }
    static boolean validFrame(byte[] data) {
        return data.length>=STRIDE && data.length<=STRIDE*COUNT && data.length%STRIDE==0;
    }
    record Slice(int tick,int take) {}
    private record Row(byte[] data,long[] icons,double x,double y,double z,double radius) {}
    final NavigableMap<Integer,Map<Integer,Row>> frames=new TreeMap<>();
    final Map<Long,byte[]> icons=new HashMap<>();
    private final Photo film;
    int bytes;
    boolean limited,damaged;
    FilmDust(Photo film) {
        this.film=film;
        var data=film.data;
        limited=data.getBoolean("DustLimit");damaged=data.getBoolean("DustDamage");
        var sprites=data.getCompound(ICONS);
        var rows=data.getList(KEY,10);
        if (rows.isEmpty() && sprites.isEmpty()) return;
        data.remove(ICONS);data.remove(KEY);
        for (var key:sprites.getAllKeys()) {
            var raw=sprites.getByteArray(key);
            if (icons.size()>=ICON_LIMIT || !valid(raw) || !Long.toHexString(digest(raw)).equals(key)) {
                damaged=true;continue;
            }
            icons.put(Long.parseUnsignedLong(key,16),raw);
        }
        for (var tag:rows) {
            var row=(CompoundTag)tag;
            byte[] points=row.getByteArray("Points");
            if (!validFrame(points) || row.getInt("Check")!=Arrays.hashCode(points) ||
                    !add(row.getInt("T"),row.getInt("Take"),points,null,Collections.emptyMap())) damaged=true;
        }
        if (damaged) data.putBoolean("DustDamage",true);
    }
    private void include(long key,byte[] pixels) {
        icons.put(key,pixels);
        var tiles=film.data.getCompound(ICONS);
        String name=Long.toHexString(key);
        if (tiles.contains(name)) return;
        tiles.putByteArray(name,pixels);
        film.data.put(ICONS,tiles);
    }
    // A registered emitter is a fallback for unobserved effects. Prefer recorded sprites
    // at that position, which carry the actual tint, shape, trajectory and texture.
    boolean near(int tick,int take,CompoundTag cue) {
        for (int i=tick;i<=tick+3;i++) {
            var entries=frames.get(i);
            if (entries==null) continue;
            var row=entries.get(take);
            if (row==null) continue;
            var points=ByteBuffer.wrap(row.data);
            while (points.hasRemaining()) {
                var p=Dot.read(points);
                double x=p.x-cue.getDouble("X"),y=p.y-cue.getDouble("Y"),z=p.z-cue.getDouble("Z");
                if (x*x+y*y+z*z<4) return true;
            }
        }
        return false;
    }
    boolean has(int tick,int take) {
        return frames.containsKey(tick) && frames.get(tick).containsKey(take);
    }
    boolean add(int tick,int take,byte[] points,PhotoTake shot,Map<Long,byte[]> offered) {
        if (tick< -film.before() || tick>film.end || take<0 || !validFrame(points) || has(tick,take)) return false;
        if (points.length+bytes+128>TOTAL) {
            limited=true;film.data.putBoolean("DustLimit",true);film.dirty=true;return false;
        }
        ByteBuffer buffer=ByteBuffer.wrap(points);
        var used=new HashSet<Long>();
        var ids=new HashSet<Integer>();
        double minX=Double.MAX_VALUE,minY=minX,minZ=minX,maxX=-minX,maxY=-minY,maxZ=-minZ;
        int n=0;
        while (buffer.hasRemaining()) {
            int start=buffer.position();
            var dot=Dot.read(buffer);
            if (dot.id<=0 || dot.size<=0 || !ids.add(dot.id) || !film.terrain.containsKey(dot.cell()) ||
                    shot!=null && !shot.owns(dot.cell()) || !icons.containsKey(dot.icon) && !offered.containsKey(dot.icon)) {
                if (shot==null && offered.isEmpty()) damaged=true;
                continue;
            }
            used.add(dot.icon);
            if (start!=n) System.arraycopy(points,start,points,n,STRIDE);
            n+=STRIDE;
            minX=Math.min(minX,dot.x);minY=Math.min(minY,dot.y);minZ=Math.min(minZ,dot.z);
            maxX=Math.max(maxX,dot.x);maxY=Math.max(maxY,dot.y);maxZ=Math.max(maxZ,dot.z);
        }
        if (n==0) return false;
        int count=icons.size();
        for (long key:used) if (!icons.containsKey(key)) {
            var pixels=offered.get(key);
            if (!valid(pixels) || digest(pixels)!=key) return false;
            if (++count>ICON_LIMIT) {
                limited=true;film.data.putBoolean("DustLimit",true);film.dirty=true;return false;
            }
        }
        for (long key:used) include(key,icons.getOrDefault(key,offered.get(key)));
        if (n!=points.length) points=Arrays.copyOf(points,n);
        var row=new CompoundTag();
        row.putInt("T",tick);row.putInt("Take",take);row.putByteArray("Points",points);
        row.putInt("Check",Arrays.hashCode(points));
        film.list(KEY).add(row);
        double radius=Math.sqrt((maxX-minX)*(maxX-minX)+(maxY-minY)*(maxY-minY)+(maxZ-minZ)*(maxZ-minZ))*.5;
        var group=new Row(points,used.stream().mapToLong(Long::longValue).toArray(),
                (minX+maxX)*.5,(minY+maxY)*.5,(minZ+maxZ)*.5,radius);
        frames.computeIfAbsent(tick,k->new LinkedHashMap<>()).put(take,group);
        bytes+=n+128;
        return true;
    }
    void cut(FilmDust out,int from,int to) {
        if (damaged) { out.damaged=true;out.film.data.putBoolean("DustDamage",true); }
        if (limited) { out.limited=true;out.film.data.putBoolean("DustLimit",true); }
        for (var frame:frames.subMap(from,true,to,true).entrySet()) for (var element:frame.getValue().entrySet())
            out.add(frame.getKey()-from,element.getKey(),element.getValue().data.clone(),null,icons);
    }
    void describe(CompoundTag tag) {
        if (!frames.isEmpty()) tag.putInt("SparkFrames",frames.size());
        if (limited) tag.putBoolean("DustLimit",true);
        if (damaged) tag.putBoolean("DustDamage",true);
    }
    static final class Sender {
        private final Set<Long> sent=new HashSet<>();
        private final Set<Slice> delivered=new LinkedHashSet<>();
        void send(ServerPlayer p,Photo f,CompoundTag clock,Vec3 eye) {
            var dust=f.dust;
            int now=f.time;
            if (dust.frames.isEmpty() || eye==null || PhotoReel.gap(f,now)) return;
            clock.putInt("SparkX",f.dx);clock.putInt("SparkZ",f.dz);
            int lo=Math.max(-f.before(),now-4),hi=Math.min(f.end,now+4);
            for (var tag:f.data.getList("Cuts",10)) {
                var cut=(CompoundTag)tag;
                if (cut.getInt("Out")<now) lo=Math.max(lo,cut.getInt("Out")+1);
                else if (cut.getInt("In")>now) hi=Math.min(hi,cut.getInt("In")-1);
            }
            clock.putInt("SparkFrom",lo);clock.putInt("SparkTo",hi);
            int budget=32768;
            for (int i=0;i<=8;i++) {
                int t=now+(i%2==0?-i/2:(i+1)/2);
                if (t<lo || t>hi) continue;
                var frame=dust.frames.get(t);
                if (frame==null) continue;
                for (var entry:frame.entrySet()) {
                    var slice=new Slice(t,entry.getKey());
                    if (delivered.contains(slice)) continue;
                    var row=entry.getValue();
                    double range=96+row.radius;
                    if (eye.distanceToSqr(row.x+f.dx,row.y,row.z+f.dz)>range*range) continue;
                    for (long id:row.icons) if (sent.add(id)) {
                        var packet=new CompoundTag();
                        packet.putUUID("Id",f.id);
                        var bytes=dust.icons.get(id);
                        packet.putByteArray("Pixels",bytes);
                        PhotoActions.send(p,"filmDust",packet);
                        budget-=bytes.length+64;
                        if (budget<=0) return;
                    }
                    var packet=new CompoundTag();
                    packet.putUUID("Id",f.id);
                    packet.putInt("T",t);packet.putInt("Take",entry.getKey());
                    packet.putByteArray("Points",row.data);
                    PhotoActions.send(p,"filmDust",packet);
                    delivered.add(slice);
                    if (delivered.size()>CACHE) delivered.remove(delivered.iterator().next());
                    budget-=row.data.length+96;
                    if (budget<=0) return;
                }
            }
        }
    }
}
