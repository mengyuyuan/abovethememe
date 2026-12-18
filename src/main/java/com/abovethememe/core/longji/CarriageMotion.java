package com.abovethememe.core.longji;

import org.joml.Vector3f;

/** Tick the suspension once per vehicle, even off screen. All cameras interpolate the same
 * pose. The two wakes follow the actual path (including hops), never a rotated straight line. */
public final class CarriageMotion {
    private static final int HISTORY=24;
    private final Point[] track=new Point[HISTORY];
    private int last=-1,used;
    private double fall,leanVelocity;
    private Frame previous=Frame.REST, current=Frame.REST;

    private record Point(double x,double y,double z,double yaw) {
        Point between(Point b,double q) {
            return new Point(lerp(x,b.x,q),lerp(y,b.y,q),lerp(z,b.z,q),lerp(yaw,b.yaw,q));
        }
    }

    public record Frame(double pace,double turn,double lean,double surge,double lift,double land,double phase) {
        public static final Frame REST=new Frame(0,0,0,0,0,0,0);
        public Frame between(Frame b,double q) {
            return new Frame(lerp(pace,b.pace,q),lerp(turn,b.turn,q),lerp(lean,b.lean,q),
                    lerp(surge,b.surge,q),lerp(lift,b.lift,q),lerp(land,b.land,q),lerp(phase,b.phase,q));
        }
    }

    public void tick(double x,double y,double z,double yaw,double speed,double steering,double rise) {
        if(used>0) {
            Point p=track[last];
            double dx=x-p.x,dy=y-p.y,dz=z-p.z;
            if(dx*dx+dy*dy+dz*dz>64) {
                used=0;
                fall=leanVelocity=0;
                current=Frame.REST;
            } else yaw=p.yaw+Math.IEEEremainder(yaw-p.yaw,360);
        }
        last=(last+1)%HISTORY;
        track[last]=new Point(x,y,z,yaw);
        used=Math.min(used+1,HISTORY);
        previous=current;
        double pace=lerp(previous.pace,Math.min(1,speed),.31);
        double turn=lerp(previous.turn,clamp(steering),.39);
        leanVelocity=(leanVelocity+(turn-previous.lean)*.26)*.63;
        double lean=clamp(previous.lean+leanVelocity);
        double surge=lerp(previous.surge,clamp((pace-previous.pace)*9),.45);
        double lift=lerp(previous.lift,clamp(rise*2.45),.34);
        double touch=fall<-.095 && rise>fall*.59?Math.min(1,(rise-fall)*3.7):0;
        double land=Math.max(previous.land*.74,touch);
        fall=rise;
        // No speed-dependent multiplication of absolute world time. Braking never jumps a stride.
        current=new Frame(pace,turn,lean,surge,lift,land,previous.phase+.116+pace*.22);
    }

    public Frame frame(double partial) { return previous.between(current,partial); }
    public int length() { return Math.max(0,used-1); }

    /** Position of a point on the left/right skid N ticks ago, in current carriage axes. */
    public Vector3f wake(int back,double partial,double side,double height,double along) {
        if(used<2) return new Vector3f((float)side,(float)height,(float)along);
        Point now=sample(0,partial), p=sample(Math.min(back,used-2),partial);
        double h=Math.toRadians(now.yaw), da=Math.toRadians(now.yaw-p.yaw);
        double dx=p.x-now.x,dz=p.z-now.z;
        return new Vector3f((float)(Math.cos(h)*dx+Math.sin(h)*dz+Math.cos(da)*side+Math.sin(da)*along),
                (float)(p.y-now.y+height),
                (float)(Math.cos(h)*dz-Math.sin(h)*dx+Math.cos(da)*along-Math.sin(da)*side));
    }

    private Point sample(int back,double partial) {
        int i=(last+HISTORY-back)%HISTORY;
        return track[(i+HISTORY-1)%HISTORY].between(track[i],partial);
    }

    private static double clamp(double x) { return Math.max(-1,Math.min(1,x)); }
    private static double lerp(double a,double b,double f) { return a+(b-a)*f; }
}
