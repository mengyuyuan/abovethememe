package com.abovethememe.core.dayun;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** A point has exactly two degrees of freedom. Its offset is measured from a face centre.
 * Walking consumes distance up to each edge, then rotates only the unspent component.
 * Neither the camera nor the entity's vanilla collision box chooses the next face. */
public final class SurfaceGrid {
    private SurfaceGrid() {}
    private static final double EPS = 1e-7;
    private static final Direction[] SIDES = Direction.values();

    public record Edge(BlockPos block, Direction face, Direction out) {
        public Edge straight() { return new Edge(block.relative(out), face, out.getOpposite()); }
        public Edge inside() { return new Edge(block.relative(out).relative(face), out.getOpposite(), face.getOpposite()); }
        public Edge outside() { return new Edge(block, out, face); }
        public Edge shift(Direction along) { return new Edge(block.relative(along), face, out); }
        public Direction along() {
            Vec3 axis = normal(face).cross(normal(out));
            return Direction.getNearest(axis.x, axis.y, axis.z);
        }
    }

    public record Point(BlockPos block, Direction face, Vec3 offset) {
        public Vec3 world() {
            return Vec3.atCenterOf(block).add(normal(face).scale(.5)).add(offset);
        }
        public static Point project(BlockPos block, Direction face, Vec3 world) {
            Vec3 d = tangent(world.subtract(Vec3.atCenterOf(block)), face);
            return new Point(block, face, new Vec3(limit(d.x), limit(d.y), limit(d.z)));
        }
    }

    public record Result(Point point, boolean blocked, Edge portal, Vec3 head) {}

    /** Return the entrance on the adjoining face, null for a cut, or the same edge for a seam. */
    @FunctionalInterface public interface Connections { Edge through(Edge edge); }

    public static Vec3 normal(Direction face) { return Vec3.atLowerCornerOf(face.getNormal()); }

    /** Parallel transport between two perpendicular faces, including an outside drop. */
    public static Vec3 turn(Vec3 tangent, Direction from, Direction to) {
        if (from.getAxis()==to.getAxis()) return tangent;
        Vec3 n=normal(to);
        return tangent.subtract(normal(from).add(n).scale(tangent.dot(n)));
    }

    /** Express a displacement across one crease in the starting face. */
    public static Vec3 unfoldDelta(Vec3 delta,Direction from,Direction to) {
        Vec3 along=tangent(delta,from);
        return from==to?along:along.subtract(normal(to).scale(delta.dot(normal(from))));
    }

    private static double limit(double d) { return Math.max(-.5, Math.min(.5, d)); }
    private static Vec3 tangent(Vec3 v, Direction face) {
        Vec3 n = normal(face);
        return v.subtract(n.scale(v.dot(n)));
    }

    public static Result walk(Point start, Vec3 motion, Connections connections) {
        return walk(start,motion,connections,null);
    }

    /** Carry a second tangent (the player's head) through every crossed edge.
     * A diagonal can cross two edges at a vertex within the same tick. */
    public static Result walk(Point start, Vec3 motion, Connections connections, Vec3 head) {
        Point at = start;
        Vec3 rest = tangent(motion, at.face);
        if (!Double.isFinite(rest.lengthSqr())) return new Result(start, true, null,head);
        boolean blocked = false;
        // A knockback can span several blocks. Never skip unvisited edges on a very long impulse.
        for (int i=0; i<64 && rest.lengthSqr()>EPS*EPS; i++) {
            double first = 1 + EPS;
            Direction out = null;
            for (Direction side : SIDES) {
                if (side.getAxis() == at.face.getAxis()) continue;
                Vec3 axis = normal(side);
                double speed = rest.dot(axis);
                if (speed <= EPS) continue;
                double time = (.5 - at.offset.dot(axis)) / speed;
                if (time < first) {
                    first = Math.max(0, time);
                    out = side;
                }
            }
            if (out == null) return new Result(new Point(at.block, at.face, at.offset.add(rest)), blocked, null,head);
            Edge from = new Edge(at.block, at.face, out);
            Edge back = connections.through(from);
            Vec3 edgeOffset = tangent(at.offset.add(rest.scale(Math.min(1, first))), out);
            rest = rest.scale(Math.max(0, 1-first));
            if (back == null || back.equals(from)) {
                at = new Point(at.block, at.face, edgeOffset.add(normal(out).scale(.5-EPS)));
                if (back != null) return new Result(at, blocked, from,head);
                blocked = true;
                rest = tangent(rest, out); // a diagonal input may still slide along the cut
                continue;
            }
            at = new Point(back.block, back.face, edgeOffset.add(normal(back.out).scale(.5)));
            rest = turn(rest, from.face, back.face);
            if (head!=null) head=turn(head,from.face,back.face);
        }
        return new Result(at, blocked || rest.lengthSqr()>EPS*EPS, null,head);
    }
}
