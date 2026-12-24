package com.abovethememe.core.dayun;

import com.abovethememe.entity.DayunFlatEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.*;

/** The wild approach takes the same two-tile-wide turns as a ridden truck,
 * including convex roof edges, vertical walls and the underside of a bridge. */
final class DayunSurfacePath {
    private DayunSurfacePath() {}
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final Direction[] ALL=Direction.values();
    private static final int BUDGET = 480;
    private static final int MAX_STEPS = 36;

    record Tile(BlockPos air, Direction face) {
        BlockPos support() { return air.relative(face.getOpposite()); }
        boolean floor() { return face == Direction.UP; }
        Vec3 point() {
            return Vec3.atCenterOf(air).subtract(SurfaceGrid.normal(face).scale(.478));
        }
        Direction towards(Tile next) {
            if (face!=next.face) return support().equals(next.support())?next.face:next.face.getOpposite();
            return Direction.getNearest(next.air.getX()-air.getX(),next.air.getY()-air.getY(),next.air.getZ()-air.getZ());
        }
        Vec3 crease(Tile next) {
            return point().add(SurfaceGrid.normal(towards(next)).scale(support().equals(next.support())?.522:.478));
        }
        boolean valid(ServerLevel level) {
            BlockPos solid = support();
            if (!level.hasChunksAt(air,solid) || !level.getWorldBorder().isWithinBounds(air)
                    || !level.getWorldBorder().isWithinBounds(solid)) return false;
            return open(level,air) && sturdy(level,solid,face);
        }
        private static boolean open(ServerLevel level, BlockPos p) {
            var state = level.getBlockState(p);
            return state.getFluidState().isEmpty() && state.getCollisionShape(level,p).isEmpty();
        }
        private static boolean sturdy(ServerLevel level, BlockPos p, Direction side) {
            return level.getBlockState(p).isFaceSturdy(level,p,side);
        }
    }

    static Tile under(DayunFlatEntity flat) {
        Direction face = flat.getAttachedFace();
        return new Tile(flat.getSupportPos().relative(face),face);
    }

    // Look for a length of wall near the mouth of the road. On open ground use
    // an oblique streak crossing the player's view before it disappears behind them.
    static List<Tile> enter(ServerLevel level, LivingEntity target, Tile exit) {
        record Entry(Tile tile, double score) {}
        List<Entry> entries = new ArrayList<>();
        BlockPos origin = target.blockPosition().atY(exit.air.getY());
        Vec3 look = target.getLookAngle().multiply(1,0,1).normalize();
        for (int x=-6; x<=6; x++) for (int z=-6; z<=6; z++) {
            int r2=x*x+z*z;
            if (r2<9 || r2>40) continue;
            BlockPos p = origin.offset(x,0,z);
            if (p.distManhattan(exit.air)<6 || !level.isLoaded(p)) continue;
            double ahead = (x*look.x + z*look.z)/Math.sqrt(r2);
            double rank = 4*ahead - .07*Math.abs(r2-20) - .08*p.distManhattan(exit.air);
            Tile ground = new Tile(p,Direction.UP);
            if (!ground.valid(level)) continue;
            entries.add(new Entry(ground,rank));
            for (Direction side : SIDES) {
                Tile wall = new Tile(p,side);
                if (!wall.valid(level)) continue;
                Direction along = side.getClockWise();
                if (new Tile(p.relative(along),side).valid(level) || new Tile(p.relative(along.getOpposite()),side).valid(level))
                    entries.add(new Entry(wall,rank+7-6*Math.abs(look.x*side.getStepX()+look.z*side.getStepZ())));
            }
        }
        entries.sort(Comparator.comparingDouble(Entry::score).reversed());
        int attempts=0;
        for (Entry entry : entries) {
            if (!level.hasChunksAt(origin,entry.tile.air)
                    || level.clip(new ClipContext(target.getEyePosition(),entry.tile.point(),
                    ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,target)).getType()!=HitResult.Type.MISS) continue;
            List<Tile> path = route(level,entry.tile,exit,origin);
            if (!path.isEmpty()) return path;
            if (++attempts==3) break;
        }
        return List.of();
    }

    static boolean connected(ServerLevel level, Tile a, Tile b) {
        Direction out=a.towards(b);
        return SurfaceMotion.road(level,a.support(),a.face,out,b.support(),b.face);
    }

    private record Node(Tile tile, int distance, int estimate, Node previous) {}

    /** Bounded A* on the loaded faces only. Cheaper wall travel keeps the stripe
     * sliding along the facade until the corner instead of immediately dropping. */
    static List<Tile> route(ServerLevel level, Tile start, Tile end, BlockPos target) {
        if (start.air.distManhattan(end.air)>MAX_STEPS
                || !start.valid(level) || !end.valid(level)) return List.of();
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingInt(Node::estimate)
                .thenComparingInt(n -> -n.distance));
        Map<Tile,Integer> best = new HashMap<>();
        open.add(new Node(start,0,0,null));
        best.put(start,0);
        for (int budget=BUDGET; !open.isEmpty() && budget>0; budget--) {
            Node here = open.remove();
            Tile tile = here.tile;
            if (here.distance!=best.get(tile)) continue;
            if (tile.equals(end)) {
                LinkedList<Tile> path = new LinkedList<>();
                for (Node n=here; n!=null; n=n.previous) path.addFirst(n.tile);
                return path.size()<=MAX_STEPS+1 ? List.copyOf(path) : List.of();
            }
            for (var out:ALL) {
                if (out.getAxis()==tile.face.getAxis()) continue;
                var entry=SurfaceMotion.neighbor(level,new SurfaceGrid.Edge(tile.support(),tile.face,out));
                if (entry==null) continue;
                Tile to=new Tile(entry.block().relative(entry.face()),entry.face());
                int distance = here.distance + (tile.face!=to.face ? 6 : to.floor() ? 4 : 3);
                if (distance>=best.getOrDefault(to,Integer.MAX_VALUE) || to.air.distSqr(target)<4
                        || !to.valid(level) || !connected(level,tile,to)) continue;
                best.put(to,distance);
                open.add(new Node(to,distance,distance+3*to.air.distManhattan(end.air),here));
            }
        }
        return List.of();
    }
}
