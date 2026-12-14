package com.abovethememe.client.vfx;

import net.minecraft.world.phys.Vec3;

import static java.lang.Math.*;

/** Ground-bound pressure front with a short, broken afterimage and rising grit. */
final class ShockRing {
    private static final Vec3 UP=new Vec3(0,1,0);
    private ShockRing() {}

    static void draw(ImpactCanvas canvas,long seed,float time) {
        double fade=1-time;
        double radius=.18+3.15*(1-fade*fade*fade);
        double light=min(1,fade*1.8);
        Vec3 center=new Vec3(0,.018*fade,0);
        canvas.ring(center,UP,radius,.135*fade+.035,0xCC7438,.38*light,88);
        canvas.ring(center,UP,radius,.018+.012*fade,0xFFF3C0,.97*light,88);
        canvas.ring(center,UP,radius*.84,.024,0xFFC276,.52*fade,72);
        for (int i=0;i<42;i++) {
            double theta=seed%97+i*2.39996323;
            double variation=.5+.5*sin(i*17.4+seed%53);
            double distance=radius*(.52+.49*variation);
            double height=4*time*fade*(.08+.45*variation*variation);
            var outward=new Vec3(cos(theta),0,sin(theta));
            var point=outward.scale(distance).add(0,height,0);
            canvas.line(point,point.subtract(outward.scale(.19*fade)),.018,0xFFCD85,.76*fade);
            if (i%3==0) {
                canvas.spark(point,.055*fade,0xFFF4D4,.83*fade);
                canvas.puff(outward.scale(radius*.93).add(0,height*.35,0),.28,.11,theta,
                        0xD79759,.14*fade,i%4);
            }
        }
    }
}
