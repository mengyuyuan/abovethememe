package com.abovethememe.photo;

import java.util.*;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Measured time and weather, in the source world's clock for the negative and in film ticks for prints. */
final class PhotoWeather {
    static final String KEY="WeatherTrack", LANE="Climate", GRID="Precipitation";
    private static final int WIDTH=5, RUNNING=1<<20, RAMP=1<<21;
    private static final int SCALE=1000;
    private final Map<Integer,Track> tracks=new TreeMap<>();
    record Sky(long day,double phase,float rain,float thunder) {}

    static int pack(float rain,float thunder,boolean daylight) {
        return (daylight?RUNNING:0) | Math.round(Mth.clamp(rain,0,1)*SCALE)
                | (Math.round(Mth.clamp(thunder,0,1)*SCALE)<<10);
    }
    static int conditions(ServerLevel level) {
        return pack(level.getRainLevel(1),level.getThunderLevel(1),
                level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT));
    }
    private static long day(long base,long dt,int flags) { return base+((flags&RUNNING)!=0?dt:0); }
    private static float rain(int code) { return (code&1023)/(float)SCALE; }
    private static float thunder(int code) { return ((code>>10)&1023)/(float)SCALE; }

    private static final class Span {
        final long start,day,phase;
        final int flags;
        long end;
        Span(long start,long end,long day,long phase,int flags) {
            this.start=start; this.end=end; this.day=day; this.phase=phase; this.flags=flags;
        }
        long dayAt(long t) { return day(day,t-start,flags); }
        long phaseAt(long t) { return phase+t-start; }
    }
    static final class Track {
        private final NavigableMap<Long,Span> spans=new TreeMap<>();
        private Span tail;

        void add(long t,long day,long phase,int code,Photo film) { add(t,t,day,phase,code,film); }
        private void add(long t,long end,long day,long phase,int code,Photo film) {
            if (t>end || tail!=null && t<=tail.end) return;
            if (tail!=null && tail.end+1==t) {
                if (tail.flags==code && tail.dayAt(t)==day && tail.phaseAt(t)==phase) {
                    tail.end=end;
                    return;
                }
                if (film!=null) {
                    String mark=null;
                    if (rain(tail.flags)==0 && rain(code)>0) mark="开始降水";
                    else if (rain(tail.flags)>0 && rain(code)==0) mark="放晴";
                    else if (thunder(tail.flags)==0 && thunder(code)>0) mark="雷暴";
                    else if (thunder(tail.flags)>0 && thunder(code)==0) mark="雷暴消退";
                    else if (Math.abs(day-tail.dayAt(t))>20) mark="天色变化";
                    if (mark!=null) {
                        film.markers.putIfAbsent((int)t,mark);
                        film.skyMarks.putIfAbsent((int)t,mark);
                    }
                }
            }
            tail=new Span(t,end,day,phase,code);
            spans.put(t,tail);
        }
        void expire(long first) {
            while (!spans.isEmpty() && spans.firstEntry().getValue().end<first) spans.pollFirstEntry();
            if (spans.isEmpty()) tail=null;
        }
        // Never extrapolate from a previous session into an unobserved interval.
        private long first(long a) {
            Long floor=spans.floorKey(a);
            return floor==null?a:floor;
        }
        void copy(Track dest,long from,long to,long offset,Photo film) {
            if (from>to || spans.isEmpty()) return;
            for (var s:spans.subMap(first(from),true,to,true).values()) {
                long a=Math.max(from,s.start),b=Math.min(to,s.end);
                if (a<=b) dest.add(a+offset,b+offset,s.dayAt(a),s.phaseAt(a),s.flags,film);
            }
        }
        long[] encode(long from,long to) {
            if (from>to || spans.isEmpty()) return new long[0];
            var out=new LongArrayList(WIDTH);
            for (var s:spans.subMap(first(from),true,to,true).values()) {
                long a=Math.max(from,s.start),b=Math.min(to,s.end);
                if (a>b) continue;
                out.add(a); out.add(b); out.add(s.dayAt(a)); out.add(s.phaseAt(a)); out.add(s.flags);
            }
            return out.toLongArray();
        }
        void decode(long[] data,long from,long to,Photo film) {
            for (int i=0;i+WIDTH<=data.length;i+=WIDTH) {
                long a=Math.max(from,data[i]),b=Math.min(to,data[i+1]);
                int code=(int)data[i+4];
                if (b<a || code<0 || code>=RAMP || (code&1023)>SCALE || (code>>10&1023)>SCALE) continue;
                long delta=a-data[i];
                add(a,b,day(data[i+2],delta,code),data[i+3]+delta,code,film);
            }
        }
    }
    // Most ramps share both clocks. Send one clock pair and relative transition ticks.
    // A jump, frozen daylight, missing interval or restart can always use the general spans.
    static long[] compact(long[] keys) {
        if (keys.length<=WIDTH) return keys;
        for (int i=WIDTH;i<keys.length;i+=WIDTH) {
            long dt=keys[i]-keys[0];
            if (keys[i-WIDTH+1]+1!=keys[i] || dt<0 || dt>16 || ((keys[4]^keys[i+4])&RUNNING)!=0
                    || keys[3]+dt!=keys[i+3] || day(keys[2],dt,(int)keys[4])!=keys[i+2]) return keys;
        }
        var out=Arrays.copyOf(keys,WIDTH+keys.length/WIDTH-1);
        out[1]=keys[keys.length-WIDTH+1];
        out[4]|=RAMP;
        for (int i=WIDTH;i<keys.length;i+=WIDTH)
            out[WIDTH-1+i/WIDTH]=((keys[i]-keys[0])<<32)|keys[i+4];
        return out;
    }
    static Sky sample(long[] data,double t) {
        long tick=(long)Math.floor(t);
        for (int i=0;i+WIDTH<=data.length;i+=WIDTH) {
            if (tick<data[i]) return null;
            if (tick>data[i+1]) continue;
            int code=(int)data[i+4];
            int next=code;
            if ((code&RAMP)!=0) {
                for (int j=WIDTH;j<data.length;j++) {
                    long transition=data[i]+(data[j]>>>32);
                    if (transition<=tick) code=next=(int)data[j];
                    else {
                        if (transition==tick+1) next=(int)data[j];
                        break;
                    }
                }
            } else if (tick==data[i+1] && i+WIDTH*2<=data.length && data[i+WIDTH]==tick+1)
                next=(int)data[i+WIDTH+4];
            float r=rain(code),s=thunder(code);
            if (next!=code) {
                r=Mth.lerp((float)(t-tick),r,rain(next));
                s=Mth.lerp((float)(t-tick),s,thunder(next));
            }
            return new Sky(day(data[i+2],tick-data[i],code),data[i+3]+(t-data[i]),r,s);
        }
        return null;
    }

    int newLane(int preferred) {
        while (tracks.containsKey(preferred)) preferred++;
        return preferred;
    }
    Track track(int key) { return tracks.computeIfAbsent(key,k->new Track()); }
    void collect(PhotoTake shot,Track history,ServerLevel level,long shutter) {
        var track=track(shot.climate);
        history.copy(track,shutter-shot.before,shutter-1,-shutter,shot.film);
        track.add(0,level.getDayTime(),level.getGameTime(),conditions(level),shot.film);
    }
    void load(Photo film) {
        for (var raw:film.data.getList(KEY,10)) {
            var record=(CompoundTag)raw;
            track(record.getInt(LANE)).decode(record.getLongArray("Keys"),-film.before(),film.end,film);
        }
    }
    void save(Photo film) {
        if (tracks.isEmpty()) return;
        var rows=new ListTag();
        tracks.forEach((lane,track)->{
            var data=track.encode(-film.before(),film.end);
            if (data.length==0) return;
            var row=new CompoundTag();
            row.putInt(LANE,lane); row.putLongArray("Keys",data);
            rows.add(row);
        });
        film.data.put(KEY,rows);
    }
    void cut(Photo reel,int from,int to) {
        tracks.forEach((lane,track)->track.copy(reel.weather.track(lane),from,to,-from,reel));
        var track=reel.weather.tracks.get(lane(reel,reel.center));
        if (track==null) return;
        Sky first=sample(track.encode(0,0),0);
        if (first!=null) {
            reel.data.putLong("Day",Math.floorDiv(first.day,24000)+1);
            reel.data.putInt("DayTime",Math.floorMod(first.day,24000));
        }
    }

    // Sixteen two-bit surface samples per source chunk. Never query the studio's void biome.
    static int grid(LevelChunk chunk) {
        int bits=0;
        for (int z=0;z<4;z++) for (int x=0;x<4;x++) {
            int bx=chunk.getPos().getMinBlockX()+x*4+2,bz=chunk.getPos().getMinBlockZ()+z*4+2;
            int y=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING,bx&15,bz&15)+1;
            var at=new BlockPos(bx,y,bz);
            var biome=chunk.getNoiseBiome(bx>>2,y>>2,bz>>2).value();
            int type=switch (biome.getPrecipitationAt(at)) { case RAIN->1; case SNOW->2; default->0; };
            bits|=type<<((z*4+x)*2);
        }
        return bits;
    }
    static int type(int bits,int x,int z) { return (bits>>>(((z&12)+((x&15)>>2))*2))&3; }
    private static int lane(Photo f,BlockPos at) {
        var column=f.terrain.get(f.key(at));
        return column==null?0:column.getInt(LANE);
    }
    void window(Photo f,Vec3 eye,CompoundTag packet) {
        if (packet.getBoolean("Inside") && f.data.contains("DayTime"))
            packet.putLong("StillDay",Math.max(0,f.data.getLong("Day")-1)*24000L+f.data.getInt("DayTime"));
        if (tracks.isEmpty() || PhotoReel.gap(f,f.time)) return;
        boolean inside=packet.getBoolean("Inside");
        BlockPos here=inside?f.toSource(BlockPos.containing(eye)):f.center;
        var track=tracks.get(lane(f,here));
        if (track==null) return;
        int a=Math.max(-f.before(),f.time-8),b=Math.min(f.end,f.time+8);
        for (var raw:f.data.getList("Cuts",10)) {
            var gap=(CompoundTag)raw;
            if (gap.getInt("Out")<f.time) a=Math.max(a,gap.getInt("Out")+1);
            if (gap.getInt("In")>f.time) b=Math.min(b,gap.getInt("In")-1);
        }
        long[] keys=track.encode(a,b);
        if (keys.length==0) return;
        packet.putLongArray(KEY,compact(keys));
        if (!inside) {
            packet.putLong("PrintDay",f.data.getLong("PrintDay"));
            packet.putInt("PrintRain",f.data.getInt("PrintRain"));
            var c=f.terrain.get(f.key(here));
            if (c!=null) packet.putInt(GRID,type(c.getInt(GRID),here.getX(),here.getZ()));
            return;
        }
        int cx=here.getX()>>4,cz=here.getZ()>>4;
        int[] cells=new int[11];
        cells[0]=cx+(f.dx>>4); cells[1]=cz+(f.dz>>4);
        for (int dz=-1;dz<=1;dz++) for (int dx=-1;dx<=1;dx++) {
            var col=f.terrain.get(net.minecraft.world.level.ChunkPos.asLong(cx+dx,cz+dz));
            if (col!=null) cells[2+(dz+1)*3+dx+1]=col.getInt(GRID);
        }
        packet.putIntArray(GRID,cells);
    }
}
