package com.abovethememe.client.vfx;

import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import static java.lang.Math.*;

/** An asymmetric travelling swell, sampled from the actual water line before terrain is written. */
final class MountainBreakers {
    private MountainBreakers() {}

    @FunctionalInterface interface Water {
        boolean open(double x, double z);
    }
    private record Section(Vec3 back, Vec3 face, Vec3 curl, Vec3 foam, Vec3 toe, double strength) {}

    static void draw(ImpactCanvas c, AuthorCalligraphyVfxPacket p, double t, Level level) {
        double surface = p.lookY() - .08;
        int y = (int)floor(p.y()+surface-.01);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        draw(c, p.seed(), p.lookZ(), surface, t, (x,z)-> {
            if (level == null) return true;
            cursor.set((int) floor(p.x()+x), y, (int) floor(p.z()+z));
            return level.hasChunkAt(cursor) && level.getFluidState(cursor).is(FluidTags.WATER)
                    && level.getBlockState(cursor.above()).getCollisionShape(level, cursor.above()).isEmpty();
        });
    }

    static double distance(double angle, double heading, double t) {
        return 17.5 + (1-pow(1-t,2.25)) * (21 + 9*cos(angle-heading));
    }

    private static Section slice(double a, double direction, double y, double t, double phase, Water water) {
        double x = cos(a), z = sin(a);
        double pressure = .56+.44*cos(a-direction);
        double r = distance(a,direction,t) + .88*sin(5*a+phase)+.56*sin(13*a-phase+6*t);
        double swell = sin(17*a+phase-6*t)+.57*sin(31*a-4*t);
        double strength = min(1,t*12)*(1-t)*(.6+.4*pressure);
        double h = strength*(2.1 + 5.1*pressure + 1.17*swell);
        double w = 2.6+h*.46;
        if (!water.open(x*r,z*r) || !water.open(x*(r+1.4),z*(r+1.4))) return null;
        double head = water.open(x*(r+w),z*(r+w)) ? r+w : r+1.3;
        double tail = water.open(x*(r-w),z*(r-w)) ? r-w : r;
        double curl = r+.21*h;
        return new Section(new Vec3(x*tail,y+.03,z*tail),
                new Vec3(x*r,y+h*.80,z*r),
                new Vec3(x*curl,y+h,z*curl),
                new Vec3(x*(curl+.6),y+h*.83,z*(curl+.6)),
                new Vec3(x*head,y+.05,z*head),strength);
    }

    static void draw(ImpactCanvas c, long seed, double direction, double y, double t, Water water) {
        if (t<=0 || t>=1) return;
        int segments = max(44,min(104,c.count(104)));
        double phase = (seed & 65535) * .000096;
        double fade = min(1,(1-t)*3);
        Section prev = slice(0,direction,y,t,phase,water);
        for (int i=1; i<=segments; i++) {
            double a = 2*PI*i/segments;
            Section b = slice(a,direction,y,t,phase,water);
            Section l = prev;
            prev = b;
            if (b == null || l == null || !water.open((b.face.x+l.face.x)*.5,(b.face.z+l.face.z)*.5)) continue;
            c.quad(l.back,b.back,b.face,l.face,0x143e57,.81*fade);
            c.quad(l.face,b.face,b.curl,l.curl,0x62b1c3,.91*fade);
            c.quad(l.curl,b.curl,b.foam,l.foam,0xddeff0,.97*fade);
            c.quad(l.foam,b.foam,b.toe,l.toe,0x296d89,.78*fade);
            double broken = .59+.28*cos(a*41+phase)+.12*cos(a*27-phase);
            c.line(l.curl,b.curl,.12+.4*b.strength,0xf1ffff,broken*fade);
            c.line(l.back,b.back,.25,0xc0e6ef,broken*fade*.67);
            if ((i&1)==0) {
                double u = (t*3.3 + i*.618 + phase) % 1;
                var v = new Vec3(cos(a),0,sin(a));
                var spray = b.curl.add(v.scale(3.4*u)).add(0,(3.4-4.2*u)*u*b.strength*3,0);
                double mist = fade*broken*sin(PI*u);
                c.plume(b.foam,spray,1.3,2.4,0xb5dbe6,mist,i&3);
                c.puff(spray,1.5,.84,u,0xe5f7ff,mist*.81,(i>>1)&3);
                c.spark(spray.add(v),.19,0xf7ffff,mist);
            }
        }
    }
}
