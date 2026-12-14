package com.abovethememe.client.vfx;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;

/** One discharge shared by the bright and haze passes. No client-side game actions. */
final class GroundCurrent {
    record Segment(Vec3 from, Vec3 to, double begin, double end, boolean fork) {}
    record Trail(List<Segment> segments, double delay, double speed) {}
    record Tile(int x, double y, int z) {}
    interface Shapes {
        // World-space collision boxes, or null for an unloaded block.
        List<AABB> at(int x, int y, int z);
    }

    final List<Trail> trails = new ArrayList<>();
    final List<Tile> soot = new ArrayList<>();
    private long nextUpdate;
    private final Shapes shapes;

    GroundCurrent() { this((x,y,z) -> null); }
    GroundCurrent(Shapes shapes) { this.shapes = shapes; }

    void update(Level level, long now, double x, double y, double z, float radius, long seed, int count) {
        if (now < nextUpdate) return;
        nextUpdate = now + 200;
        // Block updates from the impact can arrive one frame after the effect packet.
        Map<BlockPos, List<AABB>> cache = new HashMap<>();
        GroundCurrent surface = new GroundCurrent((bx, by, bz) -> {
            BlockPos p = new BlockPos(bx, by, bz);
            if (!level.isLoaded(p)) return null;
            return cache.computeIfAbsent(p, key -> {
                var state = level.getBlockState(key);
                if (state.isAir()) return List.of();
                var boxes = new ArrayList<AABB>();
                state.getCollisionShape(level, key).forAllBoxes((x0,y0,z0,x1,y1,z1) ->
                        boxes.add(new AABB(bx+x0,by+y0,bz+z0,bx+x1,by+y1,bz+z1)));
                return boxes;
            });
        });
        surface.build(x,y,z,radius,seed,count);
        trails.clear();
        trails.addAll(surface.trails);
        soot.clear();
        soot.addAll(surface.soot);
    }

    // First exposed supporting face below the actual hit, never a roof from a heightmap.
    double floor(double x, double y, double z, int depth) {
        for (int j = Mth.floor(y); j >= Mth.floor(y)-depth; j--) {
            var boxes = shapes.at(Mth.floor(x), j, Mth.floor(z));
            if (boxes == null) break;
            double top = Double.NEGATIVE_INFINITY;
            for (var b : boxes) if (covers(b,x,z) && b.minY <= y) top = Math.max(top,b.maxY);
            if (Double.isFinite(top)) return top;
        }
        return Double.NaN;
    }

    private static boolean covers(AABB b, double x, double z) {
        return x >= b.minX && x < b.maxX && z >= b.minZ && z < b.maxZ;
    }

    private static void cut(TreeSet<Double> cuts, double t) {
        if (t > 0 && t < 1) cuts.add(t);
    }

    // Split at every collision-box edge, including slabs, stair treads and thin panes.
    // Return null to terminate the branch at an obstruction or unsupported gap.
    Vec3 follow(List<Segment> out, Vec3 from, double dx, double dz, double begin, double end, boolean fork) {
        var cuts = new TreeSet<Double>();
        cuts.add(1d);
        var boxes = new ArrayList<AABB>();
        int base = Mth.floor(from.y);
        for (int x=Mth.floor(from.x+Math.min(0,dx)); x<=Mth.floor(from.x+Math.max(0,dx)); x++) {
            for (int z=Mth.floor(from.z+Math.min(0,dz)); z<=Mth.floor(from.z+Math.max(0,dz)); z++) {
                for (int y=base-2; y<=base+2; y++) {
                    var cell = shapes.at(x,y,z);
                    if (cell == null) return null;
                    for (var b : cell) {
                        boxes.add(b);
                        if (dx != 0) {
                            cut(cuts,(b.minX-from.x)/dx);
                            cut(cuts,(b.maxX-from.x)/dx);
                        }
                        if (dz != 0) {
                            cut(cuts,(b.minZ-from.z)/dz);
                            cut(cuts,(b.maxZ-from.z)/dz);
                        }
                    }
                }
            }
        }
        double start = 0;
        Vec3 previous = from;
        for (double stop : cuts) {
            double mid = (start+stop)*.5;
            double h = Double.NEGATIVE_INFINITY;
            for (var box : boxes) {
                if (!covers(box,from.x+mid*dx,from.z+mid*dz)) continue;
                // Ignore suspended ceilings, but do not climb a stack from inside it.
                if (box.minY <= previous.y+.001) h = Math.max(h, box.maxY);
            }
            if (!Double.isFinite(h) || Math.abs(h-previous.y)>1.001) return null;
            for (var box : boxes) {
                if (covers(box,from.x+mid*dx,from.z+mid*dz) && box.minY < h+.09 && box.maxY > h+.001)
                    return null;
            }
            double a = begin + start*(end-begin), b = begin + stop*(end-begin);
            Vec3 corner = new Vec3(previous.x,h,previous.z);
            if (Math.abs(h-previous.y)>.001) {
                // Follow the vertical face at the step instead of drawing a diagonal through it.
                double bend = a+(b-a)*.4;
                out.add(new Segment(previous,corner,a,bend,fork));
                a = bend;
            }
            Vec3 next = new Vec3(from.x+stop*dx,h,from.z+stop*dz);
            if (next.distanceToSqr(corner)>1e-10) out.add(new Segment(corner,next,a,b,fork));
            previous = next;
            start = stop;
        }
        return previous;
    }

    void build(double x, double y, double z, double radius, long seed, int count) {
        double ground = floor(x,y,z,12);
        if (!Double.isFinite(ground)) return;
        Vec3 start = new Vec3(x,ground,z);
        // Decal only on supported tiles near the actual crater. Never bridge a pit.
        for (int i=-4; i<=4; i++) for (int j=-4; j<=4; j++) {
            int bx=Mth.floor(x)+i, bz=Mth.floor(z)+j;
            double h=floor(bx+.5,y,bz+.5,12);
            if (Math.abs(h-ground)<=2.01) soot.add(new Tile(bx,h,bz));
        }
        for (int i=0; i<count; i++) {
            var random = new Random(seed ^ (i+1L)*0x9e3779b97f4a7c15L);
            var path = new ArrayList<Segment>();
            double bearing = (i+random.nextDouble()*.56)*2*Math.PI/count;
            double delay = random.nextDouble()*.077, speed = .98+random.nextDouble()*.32;
            double heading = bearing;
            Vec3 at = start;
            for (int k=0; k<32; k++) {
                heading += (bearing-heading)*.26 + random.nextGaussian()*.39;
                double len = radius/32 * (.82 + .52*random.nextDouble());
                at = follow(path,at,Math.cos(heading)*len,Math.sin(heading)*len,k,k+1,false);
                if (at == null) break;
                if (k % 5 != 2) continue;
                Vec3 child = at;
                double side = heading+(random.nextBoolean()?1:-1)*1.03;
                for (int j=0; j<5; j++) {
                    side += random.nextGaussian()*.44;
                    child = follow(path,child,Math.cos(side)*.45,Math.sin(side)*.45,k+1+j,k+2+j,true);
                    if (child == null) break;
                }
            }
            if (!path.isEmpty()) trails.add(new Trail(path,delay,speed));
        }
    }
}
