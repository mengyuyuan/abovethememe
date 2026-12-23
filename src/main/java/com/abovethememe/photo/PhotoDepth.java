package com.abovethememe.photo;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** Depth of the shutter print. The RGB exposure never moves in time, so neither should
 * its depth. Read only Base, not a visitor's working copy or a live Minecraft chunk. */
final class PhotoDepth {
    static final int W=64,H=36;
    private static final int FAR=40;
    private static final BitSet EMPTY=new BitSet();
    private final Map<Long,BitSet> solids=new HashMap<>();
    private final Photo film;
    final byte[] grid=new byte[(W+1)*(H+1)];
    private final Map<Long,Integer> front=new HashMap<>();
    private final int[] next=new int[grid.length];
    private final BitSet missing=new BitSet(grid.length);
    private int cursor;
    private long hit;

    private PhotoDepth(Photo film) { this.film=film; }

    private BitSet decode(long key) {
        var column=film.terrain.get(key);
        if (column==null) return EMPTY;
        var data=column.getCompound("Base");
        var palette=data.getList("Palette",10);
        var mask=new boolean[palette.size()];
        for (int i=0;i<mask.length;i++) {
            String name=palette.getCompound(i).getString("Name");
            mask[i]=!name.isEmpty() && !name.equals("minecraft:air") && !name.endsWith("_air")
                    && !name.endsWith(":light") && !name.endsWith("glass") && !name.endsWith("glass_pane");
        }
        var out=new BitSet();
        int[] runs=data.getIntArray("Runs");
        for (int i=0,start=0;i+1<runs.length;i+=2) {
            int end=start+runs[i+1];
            if (end<start || end>Scene.CELLS) break;
            if (runs[i]>=0 && runs[i]<mask.length && mask[runs[i]]) out.set(start,end);
            start=end;
        }
        return out;
    }

    // Voxel DDA in optical depth, not Euclidean distance. No per-voxel allocations.
    private int trace(Vec3 origin,Vec3 ray) {
        int x=(int)Math.floor(origin.x),y=(int)Math.floor(origin.y),z=(int)Math.floor(origin.z);
        int sx=ray.x<0?-1:1,sy=ray.y<0?-1:1,sz=ray.z<0?-1:1;
        double dx=1/Math.max(1e-9,Math.abs(ray.x)),dy=1/Math.max(1e-9,Math.abs(ray.y)),dz=1/Math.max(1e-9,Math.abs(ray.z));
        double tx=(sx>0?x+1-origin.x:origin.x-x)*dx;
        double ty=(sy>0?y+1-origin.y:origin.y-y)*dy;
        double tz=(sz>0?z+1-origin.z:origin.z-z)*dz;
        BitSet bits=null;
        long key=0;
        for (int step=0;step<260;step++) {
            double t;
            if (tx<ty && tx<tz) { t=tx; tx+=dx; x+=sx; }
            else if (ty<tz) { t=ty; ty+=dy; y+=sy; }
            else { t=tz; tz+=dz; z+=sz; }
            if (t>FAR || y<Scene.LOW || y>=Scene.HIGH) break;
            long next=ChunkPos.asLong(x>>4,z>>4);
            if (bits==null || next!=key) {
                key=next;
                bits=solids.computeIfAbsent(key,this::decode);
            }
            if (bits.get(((y-Scene.LOW)<<8)|((z&15)<<4)|(x&15))) {
                hit=BlockPos.asLong(x,y,z);
                return (int)Math.max(2,Math.round(t*6));
            }
        }
        return 0;
    }

    static PhotoDepth bake(Photo f) {
        var lens=PhotoLens.from(f);
        var at=lens.eye().add(-f.dx,0,-f.dz);
        var aim=lens.forward();
        var right=Vec3.directionFromRotation(0,lens.yaw()+90);
        var up=right.cross(aim);
        var sampler=new PhotoDepth(f);
        for (int y=0;y<=H;y++) for (int x=0;x<=W;x++) {
            var ray=aim.add(right.scale((x*2.0/W-1)*lens.tangent()*lens.aspect())).add(up.scale((1-y*2.0/H)*lens.tangent()));
            int index=y*(W+1)+x;
            sampler.grid[index]=(byte)sampler.trace(at,ray);
            if (sampler.grid[index]!=0) {
                var prev=sampler.front.put(sampler.hit,index);
                sampler.next[index]=prev==null?-1:prev;
            }
        }
        sampler.solids.clear();
        return sampler;
    }

    // The film records terrain edits separately from the shutter exposure. Reveal
    // the live world through a surface that no longer existed at the selected time.
    byte[] holes() {
        int target=film.time;
        if (target!=cursor) {
            boolean forward=target>cursor;
            var rows=film.changes.subMap(Math.min(cursor,target),false,Math.max(cursor,target),true);
            for (var group:(forward?rows:rows.descendingMap()).values()) {
                for (int i=0;i<group.size();i++) {
                    var change=group.get(forward?i:group.size()-1-i);
                    if (!change.contains("From")) continue;
                    var index=front.get(change.getLong("Pos"));
                    if (index==null) continue;
                    String block=change.getCompound(forward?"To":"From").getString("Name");
                    boolean air=block.equals("minecraft:air") || block.endsWith("_air");
                    for (int k=index;k>=0;k=next[k]) missing.set(k,air);
                }
            }
            cursor=target;
        }
        return missing.toByteArray();
    }

    static boolean samePlace(Photos m,Photo f,net.minecraft.server.level.ServerPlayer player) {
        return f.data.hasUUID("Origin") && m.origin.equals(f.data.getUUID("Origin"))
                && PhotoAtlas.name(player.serverLevel()).equals(f.data.getString("World"));
    }

    static void send(Photos m,Photo f,net.minecraft.server.level.ServerPlayer viewer,CompoundTag request,CompoundTag packet) {
        if (f.flat() || f.suppressed>m.now()) return;
        if (f.surface.depth==null) f.surface.depth=bake(f);
        if (samePlace(m,f,viewer)) {
            packet.putInt("OffsetX",f.dx);
            packet.putInt("OffsetZ",f.dz);
            if (request.getBoolean("Raised")) {
                var holes=f.surface.depth.holes();
                if (holes.length!=0) packet.putByteArray("Gone",holes);
            }
        }
        if (!request.getBoolean("Develop")) return;
        packet.putByteArray("Depth",f.surface.depth.grid);
        if (f.data.getByteArray("Print").length==PhotoCatalog.BYTES*4) packet.put("Print",f.data.get("Print"));
    }
}
