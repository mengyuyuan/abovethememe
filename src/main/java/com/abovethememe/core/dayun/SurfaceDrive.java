package com.abovethememe.core.dayun;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.dayun.SurfaceGrid.normal;

/** The steering wheel and the tyre velocity are separate. Transport both
 * across an edge so that holding W climbs a wall and continues under a roof. */
public final class SurfaceDrive {
    private Vec3 nose=Vec3.ZERO,velocity=Vec3.ZERO;
    private Direction plane;
    private float look;
    private double steering;
    private boolean pitched;

    public void reset() {
        plane=null;
        velocity=nose=Vec3.ZERO;
        steering=0;
        pitched=false;
    }

    public Vec3 nose() { return nose; }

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
            plane=face;
            var aim=horizontal(yaw);
            nose=aim.subtract(n.scale(n.dot(aim)));
            if (nose.lengthSqr()<.00001) nose=FoldMap.vertical(face);
            nose=nose.normalize();
        }
        // Delta yaw, not absolute yaw: after two folds even a horizontal
        // camera can be looking backwards relative to the new tangent.
        double turn=Mth.wrapDegrees(yaw-look)*(face==Direction.DOWN?-1:1);
        look=yaw;
        steering+=((drive<-.05?1:-1)*Mth.clamp(left,-1,1)*(boost?13:10)-steering)*.55;
        double a=Math.toRadians(turn+steering);
        nose=nose.scale(Math.cos(a)).add(nose.cross(n).scale(Math.sin(a))).normalize();
        if (wall && Math.abs(pitch)>=35 && Math.abs(left)<.05) {
            nose=new Vec3(0,pitch<0?1:-1,0);
            pitched=true;
        } else if (wall && pitched && Math.abs(pitch)<28) {
            var aim=horizontal(yaw);
            var side=aim.subtract(n.scale(n.dot(aim)));
            if (side.lengthSqr()>.08) nose=side.normalize();
            pitched=false;
        } else if (!wall) pitched=false;
        double throttle=drive<-.05?-1:drive>.05 || boost?1:0;
        double top=boost?.92:.48;
        if (throttle==0) velocity=velocity.scale(.5);
        else {
            double grip=velocity.dot(nose)*throttle<0?.68:boost?.26:.47;
            velocity=velocity.lerp(nose.scale(throttle*top),grip);
        }
        if (velocity.lengthSqr()<.0005) velocity=Vec3.ZERO;
        return velocity;
    }

    public void arrive(SurfaceGrid.Result result) {
        Vec3 tangent=result.head();
        if (tangent==null || tangent.lengthSqr()<.5) { reset(); return; }
        var side=nose.cross(normal(plane));
        double forward=velocity.dot(nose),slip=velocity.dot(side);
        plane=result.point().face();
        nose=tangent.normalize();
        velocity=result.blocked()?Vec3.ZERO:nose.scale(forward).add(nose.cross(normal(plane)).scale(slip));
    }

    public float yaw(float fallback) {
        return nose.horizontalDistanceSqr()<.0001?fallback:(float)Math.toDegrees(Math.atan2(-nose.x,nose.z));
    }

    public float pitch() {
        return (float)Math.toDegrees(Math.atan2(-nose.y,nose.horizontalDistance()));
    }
}
