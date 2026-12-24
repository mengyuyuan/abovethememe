package com.abovethememe.client.dayun;

import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.core.dayun.FoldMap;
import com.abovethememe.core.dayun.SurfaceGrid;
import com.abovethememe.core.dayun.SurfaceMotion;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.network.SyncFlat2dPacket;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;

import static com.abovethememe.core.dayun.SurfaceGrid.*;

/** Move the skin and camera along the unfolded path between server contacts.
 * A world-space lerp would put the waist temporarily inside a corner. */
public record FoldFrame(Point point,Vec3 head,boolean around) {
    private record Step(FoldFrame before,Vec3 travel,FoldFrame after) {}
    private static final Map<LivingEntity,Timeline<Step>> STEPS=new WeakHashMap<>();

    /** Render along the simulation clock. A packet received one frame early
     * does not discard the last frame of the preceding step. Keep one frame
     * of headroom for a late packet, and never predict past a stopped edge. */
    static final class Timeline<T> {
        private static final long TICK=50_000_000L, BUFFER=16_000_000L;
        private final ArrayDeque<T> queue=new ArrayDeque<>(3);
        private long start;
        private boolean initialized;

        T tail() { return queue.peekLast(); }

        void append(T step,long now) {
            // Two positions can arrive in the same frame after a render hitch.
            // If no frame has shown a stop, carry the elapsed part of that
            // tick forward instead of freezing the image for another buffer.
            boolean running=!queue.isEmpty();
            advance(now);
            if (!initialized || (queue.isEmpty() && now-start>=TICK) || queue.size()>=3) {
                // Bound the delay after a long stall or a packet burst.
                queue.clear();
                start=now+BUFFER;
                initialized=true;
            } else if (!running) {
                // The renderer has already displayed the last contact. Resume
                // right here without adding a second buffer or skipping a leg.
                start=now;
            }
            queue.addLast(step);
        }

        T advance(long now) {
            while (!queue.isEmpty() && now-start>=TICK) {
                queue.removeFirst();
                start+=TICK;
            }
            return queue.peekFirst();
        }

        double fraction(long now) {
            return Math.max(0,Math.min(1,(now-start)/(double)TICK));
        }
    }

    public static void receive(LivingEntity p,IFlat2dCapability cap,SyncFlat2dPacket packet) {
        if (packet.fold()==null || packet.fold().section() || cap.inSection()
                || cap.getSurfaceMode()!=IFlat2dCapability.SurfaceMode.SURFACE_CLING) {
            STEPS.remove(p);
            return;
        }
        // A newly landed player has a contact but no saved fold until the
        // first step. Derive its starting pose just as the renderer does.
        var pose=SurfaceMotion.pose(p,cap);
        var a=pose.point(cap.getAttachedBlockPos(),cap.getAttachedFace());
        var b=packet.fold().point(packet.attachedBlockPos(),packet.attachedFace());
        var previous=new FoldFrame(a,pose.head(a.face()),pose.around());
        var nextFrame=new FoldFrame(b,packet.fold().head(b.face()),packet.fold().around());
        if (previous.equals(nextFrame)) return;
        Vec3 delta=b.world().subtract(a.world());
        if (delta.lengthSqr()>.88 || pose.around()!=packet.fold().around()) {
            STEPS.remove(p);
            return;
        }
        if (packet.path()!=null) {
            delta=packet.path();
        } else if (turn(previous.head,a.face(),b.face()).dot(nextFrame.head)<.999) {
            // A double turn around a vertex has no single adjoining edge.
            STEPS.remove(p);
            return;
        }
        if (packet.path()==null && a.face()!=b.face()) {
            Edge via=null,back=null;
            for (var d:Direction.values()) {
                if (d.getAxis()==a.face().getAxis()) continue;
                Edge e=new Edge(a.block(),a.face(),d);
                Edge next=SurfaceMotion.adjacent(p.level(),e,packet.fold().around());
                if (next!=null && next.block().equals(b.block()) && next.face()==b.face()) {
                    via=e;
                    back=next;
                    break;
                }
            }
            if (via==null) { STEPS.remove(p); return; }
            Vec3 along=normal(via.along());
            double length=1-a.offset().dot(normal(via.out()))-b.offset().dot(normal(back.out()));
            delta=normal(via.out()).scale(length).add(along.scale(delta.dot(along)));
        }
        var path=STEPS.computeIfAbsent(p,key->new Timeline<>());
        if (path.tail()!=null && !previous.equals(path.tail().after)) {
            path=new Timeline<>();
            STEPS.put(p,path);
        }
        path.append(new Step(previous,delta,nextFrame),System.nanoTime());
    }

    public static FoldFrame sample(LivingEntity p,IFlat2dCapability cap) {
        var f=SurfaceMotion.pose(p,cap);
        var face=cap.getAttachedFace();
        var current=new FoldFrame(f.point(cap.getAttachedBlockPos(),face),f.head(face),f.around());
        var path=STEPS.get(p);
        if (path==null) return current;
        long now=System.nanoTime();
        var step=path.advance(now);
        // Wetness, heat and other state changes resend the same pose with a
        // new Java identity. Compare the complete contact, including its block.
        if (step==null) return current;
        if (!current.equals(path.tail().after)) {
            STEPS.remove(p);
            return current;
        }
        return interpolate(p.level(),step,path.fraction(now));
    }

    /** The local driver's window follows the contact, not the displaced
     * vanilla passenger seat. Use the walking clock even on a wall. */
    static final class Ride {
        private final DayunFlatEntity truck;
        private Timeline<Step> path=new Timeline<>();
        private FoldFrame last;

        Ride(DayunFlatEntity truck) { this.truck=truck; }

        FoldFrame sample() {
            var pose=truck.drivePose();
            var face=truck.getAttachedFace();
            var current=new FoldFrame(pose.point(truck.getSupportPos(),face),pose.head(face),false);
            long now=System.nanoTime();
            if (last!=null && !last.equals(current)) {
                var from=last.point.face();
                var delta=current.point.world().subtract(last.point.world());
                if (delta.lengthSqr()>2.25 || from==face.getOpposite()
                        || turn(last.head,from,face).dot(current.head)<.999)
                    path=new Timeline<>();
                else path.append(new Step(last,unfoldDelta(delta,from,face),current),now);
            }
            last=current;
            var step=path.advance(now);
            return step==null?current:interpolate(truck.level(),step,path.fraction(now));
        }
    }

    private static FoldFrame interpolate(Level level,Step step,double fraction) {
        var old=step.before;
        var travel=step.travel.scale(fraction);
        if (old.point.face()==step.after.point.face() && old.point.block().equals(step.after.point.block())
                && old.head.dot(step.after.head)>.99999 && old.point.offset().add(step.travel)
                .distanceToSqr(step.after.point.offset())<1e-9) {
            return new FoldFrame(new Point(old.point.block(),old.point.face(),old.point.offset().add(travel)),old.head,old.around);
        }
        var geometry=com.abovethememe.core.dayun.SurfaceGeometry.of(level,old.around?old.point.block():null);
        var result=geometry.walk(old.point,travel,edge->SurfaceMotion.adjacent(level,edge,old.around),old.head);
        return new FoldFrame(result.point(),result.head(),old.around);
    }

    public FoldMap.Pose pose() { return FoldMap.Pose.at(point,head).around(around); }

    /** The eye rolls with the skin. Project the same head and right axes onto
     * a sphere around the cube to keep the edges of adjacent charts continuous. */
    public Vec3 radial() {
        // A slab or the underside of a stair can pass through the block
        // centre. Use the tangent offsets so the view never collapses there.
        var n=normal(point.face());
        return n.scale(.5-point.offset().dot(n)).add(point.offset()).normalize();
    }
    public Vec3 up() {
        Vec3 r=radial();
        return head.subtract(r.scale(head.dot(r))).normalize();
    }
    public Vec3 view() {
        Vec3 r=radial(),v=up();
        return r.add(v.scale(.82)).add(v.cross(r).scale(.39)).normalize();
    }
    // JOML 1.10.5 and 1.10.9 lookAlong use opposite Z conventions. Construct
    // the three rows explicitly so the head, not the back face, faces the eye.
    public org.joml.Quaternionf rotation(Vec3 eye) {
        Vec3 u=up().cross(eye).normalize(), v=eye.cross(u);
        return new org.joml.Quaternionf().setFromNormalized(new org.joml.Matrix3f(
                (float)u.x,(float)v.x,(float)eye.x,
                (float)u.y,(float)v.y,(float)eye.y,
                (float)u.z,(float)v.z,(float)eye.z));
    }
}
