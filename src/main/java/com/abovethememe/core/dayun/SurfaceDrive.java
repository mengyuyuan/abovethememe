package com.abovethememe.core.dayun;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.dayun.SurfaceGrid.normal;

/** WASD selects a direction relative to the view, independently of the
 * vehicle's nose. Carry the controls and tyre velocity over each fold. */
public final class SurfaceDrive {
    private Vec3 forward=Vec3.ZERO,nose=Vec3.ZERO,velocity=Vec3.ZERO;
    private Direction plane;
    private float look,tilt;

    public void reset() {
        plane=null;
        velocity=nose=forward=Vec3.ZERO;
    }

    public Vec3 nose() { return nose; }
    public Vec3 forward() { return forward; }

    public float screenYaw() {
        return plane==null?180:180+(float)Math.toDegrees(Math.atan2(nose.dot(forward.cross(normal(plane))),nose.dot(forward)));
    }

    private static Vec3 horizontal(float yaw) {
        double angle=Math.toRadians(yaw);
        return new Vec3(-Math.sin(angle),0,Math.cos(angle));
    }

    public Vec3 steer(Direction face,float yaw,float pitch,float drive,float left,boolean boost) {
        var n=normal(face);
        boolean wall=face.getAxis().isHorizontal();
        if (plane!=face) {
            reset();
            look=yaw;
            tilt=pitch;
            plane=face;
            var aim=horizontal(yaw);
            forward=aim.subtract(n.scale(n.dot(aim)));
            if (forward.lengthSqr()<.00001) forward=FoldMap.vertical(face);
            nose=forward=forward.normalize();
        }
        // Turning the mouse changes the reference direction. Holding A/D
        // does not keep adding another turn every tick.
        double a=Math.toRadians(Mth.wrapDegrees(yaw-look)*(face==Direction.DOWN?-1:1));
        if (a!=0) {
            // After a series of perpendicular turns, moving the mouse back
            // on level ground re-aligns the controls with the vanilla camera.
            forward=face==Direction.UP?horizontal(yaw):
                    forward.scale(Math.cos(a)).add(forward.cross(n).scale(Math.sin(a))).normalize();
        }
        // A player already looking down at the road must still climb a wall.
        // Only an intentional new tilt on that wall selects up/down.
        if (wall && Math.abs(pitch)>=35 && (Math.abs(tilt)<35 || pitch*tilt<0))
            forward=new Vec3(0,pitch<0?1:-1,0);
        look=yaw;
        tilt=pitch;
        var input=forward.scale(drive).subtract(forward.cross(n).scale(left));
        if (boost && input.lengthSqr()<.0025) input=forward;
        if (input.lengthSqr()<.0025) {
            velocity=velocity.scale(.14);
        } else {
            var desired=input.normalize();
            nose=drive<-.05?desired.scale(-1):desired;
            double grip=velocity.dot(desired)<-.01?.86:boost?.4:.72;
            velocity=velocity.lerp(desired.scale(boost?.92:.48),grip);
        }
        if (velocity.lengthSqr()<.0005) velocity=Vec3.ZERO;
        return velocity;
    }

    public void arrive(SurfaceGrid.Result result) {
        Vec3 tangent=result.head();
        if (tangent==null || tangent.lengthSqr()<.5) { reset(); return; }
        var side=nose.cross(normal(plane));
        double rolling=velocity.dot(nose),slip=velocity.dot(side);
        double front=forward.dot(nose),lateral=forward.dot(side);
        plane=result.point().face();
        nose=tangent.normalize();
        var right=nose.cross(normal(plane));
        forward=nose.scale(front).add(right.scale(lateral)).normalize();
        velocity=result.blocked()?Vec3.ZERO:nose.scale(rolling).add(right.scale(slip));
    }

    public float yaw(float fallback) {
        return nose.horizontalDistanceSqr()<.0001?fallback:(float)Math.toDegrees(Math.atan2(-nose.x,nose.z));
    }

    public float pitch() {
        return (float)Math.toDegrees(Math.atan2(-nose.y,nose.horizontalDistance()));
    }
}
