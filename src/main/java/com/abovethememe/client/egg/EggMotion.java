package com.abovethememe.client.egg;

import com.abovethememe.core.egg.EggFrame;
import com.abovethememe.core.egg.EggFrame.Figure;
import java.util.ArrayList;

/** Smooth the server's world-only view locally. No client screenshot is needed for this path. */
final class EggMotion {
    private static final long PERIOD = 1_000_000_000L / 60;
    private EggFrame from, target, drawn;
    private long start, duration, next;
    private final Figure[] mates = new Figure[EggFrame.MAX_FIGURES];

    EggFrame sample(EggFrame frame, long now) {
        if (target != frame) {
            long gap = now-start;
            start = now;
            from = drawn;
            target = frame;
            if (from == null || from.vision()!=frame.vision() || gap > 350_000_000L
                    || distanceSquared(from.x()-frame.x(),from.y()-frame.y(),from.z()-frame.z()) > 64
                    || (from.yaw()==frame.yaw() && from.pitch()==frame.pitch() && from.x()==frame.x()
                    && from.y()==frame.y() && from.z()==frame.z() && from.figures().equals(frame.figures()))) {
                return drawn = frame;
            }
            duration = Math.max(50_000_000L,Math.min(200_000_000L,gap));
            match();
        }
        if (drawn == target || now < next) return drawn;
        next = next <= now-PERIOD ? now+PERIOD/2 : next+PERIOD;
        float t = (float)(now-start+PERIOD)/duration;
        if (t >= 1) return drawn = target;
        var figures = new ArrayList<Figure>(target.figures().size());
        for (int i=0;i<target.figures().size();i++) {
            Figure a = mates[i], b = target.figures().get(i);
            figures.add(a == null ? b : new Figure(b.type(),b.skin(),
                    mix(a.x(),b.x(),t),mix(a.y(),b.y(),t),mix(a.z(),b.z(),t),
                    angle(a.yaw(),b.yaw(),t),angle(a.head(),b.head(),t),mix(a.pitch(),b.pitch(),t),
                    b.baby(),b.crouch(),b.hurt(),b.moving()));
        }
        return drawn = new EggFrame(angle(from.yaw(),frame.yaw(),t),mix(from.pitch(),frame.pitch(),t),
                mix(from.x(),frame.x(),t),mix(from.y(),frame.y(),t),mix(from.z(),frame.z(),t),
                frame.sky(),frame.vision(),t < .5f ? from.cells() : frame.cells(),figures);
    }

    // Distance is measured in the shared local frame, not in a moving camera's frame.
    private void match() {
        int used = 0;
        for (int i=0;i<target.figures().size();i++) {
            Figure b = target.figures().get(i);
            int best = -1;
            float nearest = 16;
            for (int j=0;j<from.figures().size();j++) {
                Figure a = from.figures().get(j);
                if ((used & (1<<j)) != 0 || !a.type().equals(b.type()) || !a.skin().equals(b.skin())) continue;
                float d = distanceSquared(a.x()-b.x()+from.x()-target.x(),a.y()-b.y()+from.y()-target.y(),
                        a.z()-b.z()+from.z()-target.z());
                if (d < nearest) { nearest=d; best=j; }
            }
            mates[i] = best<0 ? null : from.figures().get(best);
            if (best>=0) used |= 1<<best;
        }
    }

    private static float distanceSquared(float x,float y,float z) { return x*x+y*y+z*z; }
    private static float mix(float a,float b,float t) { return a+(b-a)*t; }
    private static float angle(float a,float b,float t) { return a+(float)Math.IEEEremainder(b-a,360)*t; }
}
