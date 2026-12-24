package com.abovethememe.client.dayun;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.Map;
import java.util.WeakHashMap;

/** One continuous sheet: the two wing tips roll inward to become the gunwales,
 * the keel opens into a hull and the sail is raised last. Time is in ticks. */
final class PaperMotion {
    private PaperMotion() {}
    static final int FLAT=0, BOAT=1, PLANE=2;
    private static final Map<Player,Track> TRACKS=new WeakHashMap<>();
    static void clear(Player p) { TRACKS.remove(p); }
    static Blend sample(Player player,int goal,float partial) {
        return TRACKS.computeIfAbsent(player,p->new Track()).sample(goal,player.tickCount+(double)partial);
    }

    record Blend(double boat,double plane) {
        double folded() { return boat+plane; }
        double sheet() { return Math.max(0,1-folded()); }
        static Blend of(int form) { return new Blend(form==BOAT?1:0,form==PLANE?1:0); }
        Blend lerp(Blend to,double a) { return new Blend(boat+(to.boat-boat)*a,plane+(to.plane-plane)*a); }
        Vec3 point(Vec3 flat,Vec3 wing,Vec3 hull) {
            return flat.scale(sheet()).add(wing.scale(plane)).add(hull.scale(boat));
        }
    }

    static final class Track {
        private int goal=-1;
        private double start,last;
        private Blend from,to;
        private Blend at(double tick) {
            double t=Math.max(0,Math.min(1,(tick-start)/(goal==BOAT?5.5:6.5)));
            return from.lerp(to,t*t*(3-2*t));
        }
        Blend sample(int desired,double age) {
            if (goal<0 || age-last>16 || age<last-1) {
                from=to=Blend.of(desired); goal=desired; start=age;
            } else if (desired!=goal) {
                // A low bank can interrupt landing before the sail is up.
                // Continue from the visible pose, never restart from an endpoint.
                from=at(age); to=Blend.of(desired); start=age; goal=desired;
            }
            last=age;
            return at(age);
        }
    }

    @FunctionalInterface interface Sheet {
        void panel(Vec3 a,Vec3 b,Vec3 c,Vec3 d,int u0,int v0,int u1,int v1);
    }
    private static Vec3 v(double x,double y,double z) { return new Vec3(x,y,z); }

    static void figure(Sheet s) {
        part(s,-.235,.235,-.94,-.47,8,8,16,16);
        part(s,-.235,.235,-.47,.235,20,20,28,32);
        part(s,-.47,-.235,-.47,.235,44,20,48,32);
        part(s,.235,.47,-.47,.235,36,52,40,64);
        part(s,-.235,0,.235,.94,4,20,8,32);
        part(s,0,.235,.235,.94,20,52,24,64);
    }
    private static void part(Sheet s,double x0,double x1,double z0,double z1,int u,int v,int a,int b) {
        s.panel(v(x0,0,z0),v(x1,0,z0),v(x1,0,z1),v(x0,0,z1),u,v,a,b);
    }

    static void fold(Blend w,Sheet s) {
        double arch=Math.sin(Math.PI*w.folded())*.18+w.plane*w.boat*.73;
        Vec3 front=w.point(v(0,0,.235),v(0,-.025,-.91),v(0,-.10,-.5928));
        Vec3 rear=w.point(v(0,0,.94),v(0,-.24,.58),v(0,-.10,.5928));
        for (int sign:new int[]{1,-1}) {
            Vec3 a=v(.02*sign,.02,-.95),b=v(.055*sign,.024,-.92);
            Vec3 c=v(.14*sign,.04,.72),d=v(.72*sign,.11,.68);
            var nose=w.point(v(0,0,-.94),a,v(0,-.1,-.5928));
            var tip=w.point(v(.235*sign,0,-.94),b,v(0,.22,-.78));
            var root=w.point(v(0,0,-.47),a.lerp(c,.44),v(.24*sign,-.10,0));
            var outer=w.point(v(.235*sign,0,-.47),b.lerp(d,.44),v(.42*sign,.22,0)).add(0,arch,0);
            var tail=w.point(v(0,0,.235),c,v(0,-.10,.5928));
            var wing=w.point(v(.235*sign,0,.235),d,v(0,.22,.78)).add(0,arch,0);
            s.panel(nose,tip,outer,root,12,8,sign>0?8:16,16);
            s.panel(root,outer,wing,tail,24,20,sign>0?20:28,32);
            var heel=w.point(v(.235*sign,0,.94),c,v(0,-.10,.5928));
            var knee=w.point(v(.235*sign,0,.235),a,v(0,-.1,-.5928));
            var mid=w.point(v(.235*sign,0,.545),a.lerp(c,.44),v(.24*sign,-.10,0));
            var spine=front.lerp(rear,.44);
            s.panel(knee,front,spine,mid,4,20,8,25);
            s.panel(mid,spine,rear,heel,4,25,8,32);
            if (w.sheet()>.001) {
                // Sleeves close along the shoulder crease before the wings open.
                double angle=w.folded()*Math.PI;
                var arm=v(.235*sign*Math.cos(angle),.235*Math.sin(angle),0).scale(w.sheet());
                s.panel(outer,outer.add(arm),wing.add(arm),wing,44,20,48,32);
            }
        }
        if (w.boat>.001) {
            double rise=w.boat*w.boat;
            s.panel(v(0,.02,-.38*w.boat),v(.02,.02+.60*rise,-.02),v(.02,.02+.60*rise,.02),
                    v(0,.02,.38*w.boat),8,8,16,16);
        }
    }
}
