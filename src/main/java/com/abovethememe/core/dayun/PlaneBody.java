package com.abovethememe.core.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode;
import com.abovethememe.entity.DayunFlatEntity;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/** Ray versus a bounded plane. Only numerical equality has a tolerance. A projectile's
 * inflated pick box never gives thickness to the plane, even for grazing shots. */
public final class PlaneBody {
    private PlaneBody() {}
    private static final double EPS=1e-7;
    private static final Vec3 UP=new Vec3(0,1,0);
    private static final Rect[] HUMAN = {
            new Rect(-.245,.245,.46,.95),     // head
            new Rect(-.47,.47,-.24,.46),      // torso and arms
            new Rect(-.245,.245,-.94,-.24)    // legs
    };
    private static final Rect[] TRUCK={new Rect(-1.25,1.25,-.65,.65)};

    record Rect(double left,double right,double bottom,double top) {
        double halfWidth() { return (right-left)*.5; }
        double halfHeight() { return (top-bottom)*.5; }
        Vec3 offset(Vec3 across,Vec3 up) {
            return across.scale((left+right)*.5).add(up.scale((bottom+top)*.5));
        }
        boolean overlaps(Vec3 d,Vec3 x,Vec3 y,Rect b,Vec3 u,Vec3 v) {
            return Math.abs(d.dot(x))<=halfWidth()+b.halfWidth()*Math.abs(x.dot(u))+b.halfHeight()*Math.abs(x.dot(v))+EPS
                    && Math.abs(d.dot(y))<=halfHeight()+b.halfWidth()*Math.abs(y.dot(u))+b.halfHeight()*Math.abs(y.dot(v))+EPS;
        }
        boolean contains(double u,double v) {
            return u>=left-EPS && u<=right+EPS && v>=bottom-EPS && v<=top+EPS;
        }

        double along(double x,double y,double dx,double dy) {
            double lo=0, hi=1;
            if (Math.abs(dx)<EPS) {
                if (x<left-EPS || x>right+EPS) return Double.POSITIVE_INFINITY;
            } else {
                double a=(left-x)/dx, b=(right-x)/dx;
                lo=Math.max(lo,Math.min(a,b));
                hi=Math.min(hi,Math.max(a,b));
            }
            if (Math.abs(dy)<EPS) {
                if (y<bottom-EPS || y>top+EPS) return Double.POSITIVE_INFINITY;
            } else {
                double a=(bottom-y)/dy, b=(top-y)/dy;
                lo=Math.max(lo,Math.min(a,b));
                hi=Math.min(hi,Math.max(a,b));
            }
            return hi+EPS>=lo ? lo : Double.POSITIVE_INFINITY;
        }
    }

    /** A folded patch retains the original waist coordinate but is clipped to one square. */
    public record Patch(Body body,FoldMap.Tile tile) {
        private double enter(Vec3 from,Vec3 to) {
            Vec3 a=from.subtract(tile.world(0,0,.04)),d=to.subtract(from);
            return new Rect(tile.x()-tile.halfX(),tile.x()+tile.halfX(),tile.y()-tile.halfY(),tile.y()+tile.halfY())
                    .along(a.dot(tile.u()),a.dot(tile.v()),d.dot(tile.u()),d.dot(tile.v()));
        }
        Optional<Vec3> clip(Vec3 start,Vec3 end) {
            double lo=enter(start,end);
            if (!Double.isFinite(lo)) return Optional.empty();
            double hi=1-enter(end,start);
            if (lo>hi+EPS) return Optional.empty();
            return body.clip(start.lerp(end,lo),start.lerp(end,hi));
        }
        AABB bounds() {
            return new AABB(tile.world(tile.x()-tile.halfX(),tile.y()-tile.halfY(),.04),
                    tile.world(tile.x()+tile.halfX(),tile.y()+tile.halfY(),.04)).inflate(EPS);
        }
    }

    public record Body(Vec3 center,Vec3 normal,Vec3 up,Rect[] parts,List<Patch> patches) {
        Body(Vec3 center,Vec3 normal,Vec3 up,Rect[] parts) { this(center,normal,up,parts,List.of()); }
        double reach(Vec3 axis) {
            double x=axis.dot(up.cross(normal)),y=axis.dot(up),distance=0;
            for (Rect r:parts)
                distance=Math.max(distance,Math.max(x*r.left,x*r.right)+Math.max(y*r.bottom,y*r.top));
            return distance;
        }

        /** A point on a different face cannot be hit through a wall by a dash. */
        boolean touches(LivingEntity target) {
            Body other=of(target);
            if (other==null) return touches(target.getBoundingBox());
            return touches(other);
        }

        private boolean touches(Body other) {
            if (!patches.isEmpty()) {
                for (var patch:patches) {
                    if (other.patches.isEmpty()) {
                        if (other.touches(patch.bounds()) && patch.body.touches(other)) return true;
                    } else for (var b:other.patches) {
                        if (patch.tile.face()==b.tile.face() && patch.tile.block().equals(b.tile.block())
                                && patch.body.touches(b.body)) return true;
                    }
                }
                return false;
            }
            if (!other.patches.isEmpty()) return other.touches(this);
            if (normal.dot(other.normal)<1-EPS || Math.abs(center.subtract(other.center).dot(normal))>EPS)
                return false;
            Vec3 u=up.cross(normal),v=other.up.cross(normal);
            for (var a:parts) for (var b:other.parts) {
                Vec3 d=other.center.add(b.offset(v,other.up)).subtract(center.add(a.offset(u,up)));
                if (a.overlaps(d,u,up,b,v,other.up) && b.overlaps(d,v,other.up,a,u,up)) return true;
            }
            return false;
        }

        /** Test the two in-plane axes and all world axes, including the face normal. */
        boolean touches(AABB bounds) {
            if (!patches.isEmpty()) {
                for (var patch:patches) {
                    var area=patch.bounds();
                    if (area.intersects(bounds) && patch.body.touches(area.intersect(bounds))) return true;
                }
                return false;
            }
            Vec3 across=up.cross(normal), delta=bounds.getCenter().subtract(center);
            Vec3 half=new Vec3(bounds.getXsize(),bounds.getYsize(),bounds.getZsize()).scale(.5);
            if (Math.abs(delta.dot(normal))>extent(half,normal)+EPS) return false;
            for (var part:parts) {
                Vec3 d=delta.subtract(part.offset(across,up));
                double x=part.halfWidth(), y=part.halfHeight();
                if (Math.abs(d.dot(up))<=y+extent(half,up)+EPS
                        && Math.abs(d.dot(across))<=x+extent(half,across)+EPS
                        && Math.abs(d.x)<=half.x+y*Math.abs(up.x)+x*Math.abs(across.x)+EPS
                        && Math.abs(d.y)<=half.y+y*Math.abs(up.y)+x*Math.abs(across.y)+EPS
                        && Math.abs(d.z)<=half.z+y*Math.abs(up.z)+x*Math.abs(across.z)+EPS) return true;
            }
            return false;
        }

        public Optional<Vec3> clip(Vec3 start,Vec3 end) {
            if (!patches.isEmpty()) {
                Vec3 closest=null;
                for (var patch:patches) {
                    var hit=patch.clip(start,end).orElse(null);
                    if (hit!=null && (closest==null || start.distanceToSqr(hit)<start.distanceToSqr(closest))) closest=hit;
                }
                return Optional.ofNullable(closest);
            }
            Vec3 from=start.subtract(center), delta=end.subtract(start);
            double height=from.dot(normal), slope=delta.dot(normal);
            Vec3 across=up.cross(normal);
            double x=from.dot(across), y=from.dot(up), dx=delta.dot(across), dy=delta.dot(up);
            if (Math.abs(slope)<EPS) {
                if (Math.abs(height)>EPS) return Optional.empty();
                double first=Double.POSITIVE_INFINITY;
                for (Rect part:parts) first=Math.min(first,part.along(x,y,dx,dy));
                return Double.isFinite(first) ? Optional.of(start.add(delta.scale(first))) : Optional.empty();
            }
            double t=-height/slope;
            if (t < -EPS || t > 1+EPS) return Optional.empty();
            for (Rect part:parts)
                if (part.contains(x+t*dx,y+t*dy)) return Optional.of(start.add(delta.scale(t)));
            return Optional.empty();
        }
    }

    static Body player(Vec3 center,Direction face,float yaw) {
        return new Body(center,SurfaceGrid.normal(face),
                face.getAxis().isHorizontal()?UP:Vec3.directionFromRotation(0,yaw),HUMAN);
    }

    static Body folded(SurfaceGrid.Point p,FoldMap.Pose pose,boolean edgeOn,SurfaceGrid.Connections links) {
        return folded(p,pose,edgeOn,FoldMap.tiles(p,1.1,links));
    }

    private static Body folded(SurfaceGrid.Point p,FoldMap.Pose pose,boolean edgeOn,List<FoldMap.Tile> tiles) {
        var parts=HUMAN;
        if (edgeOn) {
            parts=new Rect[HUMAN.length];
            for (int i=0;i<parts.length;i++) {
                Rect r=HUMAN[i];
                parts[i]=new Rect(r.left*.24,r.right*.24,r.bottom,r.top);
            }
        }
        var patches=new java.util.ArrayList<Patch>();
        double sin=Math.sin(pose.angle()),cos=Math.cos(pose.angle());
        for (var tile:tiles) {
            Vec3 dir=tile.u().scale(sin).add(tile.v().scale(cos));
            var body=new Body(tile.world(0,0,.04),SurfaceGrid.normal(tile.face()),dir,parts);
            var patch=new Patch(body,tile);
            if (body.touches(patch.bounds())) patches.add(patch);
        }
        Vec3 n=SurfaceGrid.normal(p.face());
        return new Body(p.world().add(n.scale(.04)),n,pose.head(p.face()),parts,patches);
    }

    private static Body truck(DayunFlatEntity t) {
        Direction face=t.getAttachedFace();
        Vec3 n=SurfaceGrid.normal(face);
        Vec3 up;
        if (face.getAxis().isHorizontal()) {
            Vec3 raw=Vec3.directionFromRotation(t.getXRot(),t.getYRot());
            Vec3 axis=raw.subtract(n.scale(raw.dot(n)));
            up=t.isTamed() && axis.lengthSqr()>.001?n.cross(axis).normalize():UP;
        } else up=Vec3.directionFromRotation(0,t.getYRot()+90);
        return new Body(t.position().add(n.scale(.02)),n,up,TRUCK);
    }

    /** Null means that the vanilla hit test is still responsible for this entity. */
    public static Body of(Entity entity) {
        if (entity instanceof DayunFlatEntity t) return truck(t);
        if (!(entity instanceof LivingEntity living)) return null;
        var cap=Flat2dCapabilityProvider.existing(living);
        if (cap==null || !cap.is2d()) return null;
        if (living.getVehicle() instanceof DayunFlatEntity mount) {
            var cab=truck(mount);
            return new Body(cab.center,cab.normal,cab.up,new Rect[]{new Rect(-.36,.36,-.28,.28)});
        }
        if (cap.getSurfaceMode()!=SurfaceMode.SURFACE_CLING && cap.getSurfaceMode()!=SurfaceMode.WALL_SPLAT) return null;
        Direction face=cap.getAttachedFace();
        boolean wall=face.getAxis().isHorizontal();
        if (living instanceof Player && cap.getSurfaceMode()==SurfaceMode.SURFACE_CLING) {
            if (cap.inSection()) return player(living.position().add(0,.94,0),face,0);
            var pose=SurfaceMotion.pose(living,cap);
            var p=pose.point(cap.getAttachedBlockPos(),face);
            return folded(p,pose,living.isShiftKeyDown(),SurfaceGeometry.skin(living.level(),p,1.1,
                    edge->SurfaceMotion.adjacent(living.level(),edge,pose.around()),pose.around()));
        }
        Vec3 n=SurfaceGrid.normal(face);
        Vec3 anchor=SurfaceMotion.pose(living,cap).point(cap.getAttachedBlockPos(),face).world().add(n.scale(.04));
        Vec3 center=living.position().add(n.scale(anchor.subtract(living.position()).dot(n)));
        if (living instanceof Player)
            return player(wall ? center.add(0,.94,0) : center,face,living.getYRot());
        double w=Math.max(.12,living.getType().getWidth()*.56);
        double h=Math.max(.12,living.getType().getHeight()*.5);
        return new Body(wall ? center.add(0,h,0) : center,n,wall?UP:Vec3.directionFromRotation(0,living.getYRot()),
                new Rect[]{new Rect(-w,w,-h,h)});
    }

    private static double extent(Vec3 half,Vec3 axis) {
        return Math.abs(half.x*axis.x)+Math.abs(half.y*axis.y)+Math.abs(half.z*axis.z);
    }

    public static boolean touches(DayunFlatEntity t,LivingEntity target) {
        return truck(t).touches(target.getBoundingBox());
    }
}
