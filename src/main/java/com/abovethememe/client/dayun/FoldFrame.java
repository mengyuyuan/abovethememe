package com.abovethememe.client.dayun;

import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.core.dayun.FoldMap;
import com.abovethememe.core.dayun.SurfaceGrid;
import com.abovethememe.core.dayun.SurfaceMotion;
import com.abovethememe.network.SyncFlat2dPacket;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

import static com.abovethememe.core.dayun.SurfaceGrid.*;

/** Move the skin and camera along the unfolded path between server contacts.
 * A world-space lerp would put the waist temporarily inside a corner. */
public record FoldFrame(Point point,Vec3 head,boolean around) {
    private record Step(FoldFrame before,Vec3 travel,long start,FoldMap.Pose end) {}
    private static final Map<LivingEntity,Step> STEPS=new WeakHashMap<>();

    public static void receive(LivingEntity p,IFlat2dCapability cap,SyncFlat2dPacket packet) {
        if (packet.fold()==null || packet.fold().section() || cap.getFold()==null || cap.inSection()) {
            STEPS.remove(p);
            return;
        }
        var a=cap.getFold().point(cap.getAttachedBlockPos(),cap.getAttachedFace());
        var b=packet.fold().point(packet.attachedBlockPos(),packet.attachedFace());
        if (a.equals(b)) return;
        Vec3 delta=b.world().subtract(a.world());
        if (delta.lengthSqr()>.88 || cap.getFold().around()!=packet.fold().around()) {
            STEPS.remove(p);
            return;
        }
        if (turn(cap.getFold().head(a.face()),a.face(),b.face()).dot(packet.fold().head(b.face()))<.999) {
            // A double turn around a vertex has no single adjoining edge.
            STEPS.remove(p);
            return;
        }
        if (a.face()!=b.face()) {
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
        var previous=new FoldFrame(a,cap.getFold().head(a.face()),packet.fold().around());
        STEPS.put(p,new Step(previous,delta,System.nanoTime(),packet.fold()));
    }

    public static FoldFrame sample(LivingEntity p,IFlat2dCapability cap) {
        var step=STEPS.get(p);
        if (step!=null && cap.getFold()==step.end) {
            double t=(System.nanoTime()-step.start)/50_000_000.0;
            if (t<1) {
                var old=step.before;
                var at=walk(old.point,step.travel.scale(Math.max(0,t)),
                        edge->SurfaceMotion.adjacent(p.level(),edge,old.around)).point();
                return new FoldFrame(at,turn(old.head,old.point.face(),at.face()),old.around);
            }
            STEPS.remove(p);
        }
        var f=SurfaceMotion.pose(p,cap);
        return new FoldFrame(f.point(cap.getAttachedBlockPos(),cap.getAttachedFace()),f.head(cap.getAttachedFace()),f.around());
    }

    public FoldMap.Pose pose() { return FoldMap.Pose.at(point,head).around(around); }

    /** The eye rolls with the skin. Project the same head and right axes onto
     * a sphere around the cube to keep the edges of adjacent charts continuous. */
    public Vec3 radial() { return normal(point.face()).scale(.5).add(point.offset()).normalize(); }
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
