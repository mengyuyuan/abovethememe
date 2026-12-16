package com.abovethememe.photo;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** The grey print is a surface, not a new column in the recording. */
public final class PhotoMargin {
    static final int LIMIT=32;
    private static final Set<Long> visible=new HashSet<>();
    private static CompoundTag view;

    static double depth(Photo f,double x,double z) {
        return distance(f.terrain.keySet(),x-f.dx,z-f.dz);
    }
    // Distance to the union of full 16 x 16 squares. Walking parallel to an edge
    // does not take the visitor deeper, including along the inside of a corner.
    private static double distance(Set<Long> cells,double x,double z) {
        int cx=Mth.floor(x)>>4,cz=Mth.floor(z)>>4;
        if (cells.contains(ChunkPos.asLong(cx,cz))) return 0;
        double d=LIMIT+1;
        for (int i=cx-3;i<=cx+3;i++) for (int j=cz-3;j<=cz+3;j++) {
            if (!cells.contains(ChunkPos.asLong(i,j))) continue;
            double u=Math.max(0,Math.abs(x-(i*16.+8))-8);
            double v=Math.max(0,Math.abs(z-(j*16.+8))-8);
            d=Math.min(d,Math.hypot(u,v));
        }
        return d;
    }
    static void write(Photo f,List<ServerPlayer> players,ServerPlayer viewer,CompoundTag out) {
        if (players.size()<2) return;
        var fades=new it.unimi.dsi.fastutil.ints.IntArrayList();
        for (var other:players) {
            if (other==viewer || other.distanceToSqr(viewer)>128*128) continue;
            var data=other.getPersistentData();
            if (!data.hasUUID(Photos.IN) || !f.id.equals(data.getUUID(Photos.IN))) continue;
            double d=data.getBoolean(Photos.LOST)?LIMIT:depth(f,other.getX(),other.getZ());
            if (d>0) { fades.add(other.getId()); fades.add((int)Math.round(d*256)); }
        }
        if (!fades.isEmpty()) out.putIntArray("Fading",fades.toIntArray());
    }
    static void update(CompoundTag n) {
        view=n!=null && n.getBoolean("Inside") && n.contains("Area") && !n.contains("Focus")?n:null;
        visible.clear();
        if (view!=null) for (long key:view.getLongArray("Area")) visible.add(key);
    }
    static double depth(double x,double z) {
        return view==null || visible.isEmpty()?0:distance(visible,x,z);
    }
    static float height(int sample) {
        int gap=sample>>>12;
        return PhotoRelief.top(sample)-(gap>=3?gap:0)-((sample&7)==PhotoRelief.WATER?1/9f:0);
    }

    public static Vec3 support(Entity entity,Vec3 delta) {
        if (entity.level().dimension()!=Photos.STUDIO || delta.y>0 || entity.noPhysics) return delta;
        if (!(entity instanceof Player) && !(entity.getControllingPassenger() instanceof Player)) return delta;
        int x=Mth.floor(entity.getX()+delta.x),z=Mth.floor(entity.getZ()+delta.z);
        long key=ChunkPos.asLong(x>>4,z>>4);
        int[] cells;
        int fallback;
        if (entity.level().isClientSide) {
            if (view==null || visible.isEmpty() || visible.contains(key) || view.getBoolean("Lost")) return delta;
            cells=view.getCompound("Rim").getIntArray(Long.toString(key));
            fallback=view.getInt("Horizon");
        } else {
            if (Photos.current==null) return delta;
            var who=entity instanceof ServerPlayer p?p:entity.getControllingPassenger();
            if (!(who instanceof ServerPlayer visitor)) return delta;
            var f=Photos.current.inside(visitor);
            if (f==null || visitor.getPersistentData().getBoolean(Photos.LOST)) return delta;
            key=ChunkPos.asLong((x-f.dx)>>4,(z-f.dz)>>4);
            if (f.terrain.containsKey(key)) return delta;
            cells=f.data.getCompound("Rim").getIntArray(Long.toString(key));
            fallback=f.center.getY();
        }
        double top=PhotoRelief.valid(cells)?height(PhotoRelief.sample(cells,x&15,z&15)):fallback;
        // Keep real jump arcs. The unrecorded part has no block entities or material to mine.
        double rise=top-entity.getY();
        if (rise<delta.y) return delta;
        entity.fallDistance=0;
        return new Vec3(delta.x,Math.min(.6,rise),delta.z);
    }
}
