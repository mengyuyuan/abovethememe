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

    public record Body(Vec3 center,Vec3 normal,Vec3 up,Rect[] parts) {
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

    private static Body truck(DayunFlatEntity t) {
        Direction face=t.getAttachedFace();
        Vec3 n=SurfaceGrid.normal(face);
        Vec3 up;
        if (face.getAxis().isHorizontal()) {
            up=t.isTamed() && t.getFirstPassenger() instanceof Player driver && Math.abs(driver.getXRot())>=35
                    ? UP.cross(n) : UP;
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
        Vec3 n=SurfaceGrid.normal(face);
        Vec3 anchor=Vec3.atCenterOf(cap.getAttachedBlockPos()).add(n.scale(.54));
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
