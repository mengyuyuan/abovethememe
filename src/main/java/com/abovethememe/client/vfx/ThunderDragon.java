package com.abovethememe.client.vfx;

import net.minecraft.world.phys.Vec3;

import static java.lang.Math.*;

/** A lightning discharge with a dragon silhouette. No surface between the channels. */
final class ThunderDragon {
    @FunctionalInterface interface Arc {
        void emit(Vec3 from, Vec3 to, float width0, float width1, int tint, float intensity);
    }

    private static final int WHITE = 0x389aff, BLUE = 0x244eff, VIOLET = 0x6841ff, CYAN = 0x22caff;
    private final Vec3 head, forward, right, up;
    private final double time, phase, spread;
    private final long seed;
    private final Arc sink;
    private int channel;

    private ThunderDragon(Vec3 head, Vec3 forward, double phase, long seed, Arc sink) {
        this.head = head;
        this.forward = forward;
        // The same seed and dive phase drive the side branches on both clients.
        this.phase = phase;
        this.time = phase * 3.4;
        this.seed = seed;
        this.sink = sink;
        Vec3 side = new Vec3(-.79, 0, -.61);
        side = side.subtract(forward.scale(side.dot(forward)));
        if (side.lengthSqr() < .03) side = forward.cross(new Vec3(0, 1, 0));
        double roll = .19 * sin(phase * 11);
        right = side.normalize().scale(cos(roll)).add(side.normalize().cross(forward).scale(sin(roll)));
        up = right.cross(forward).normalize();
        // After contact the branching outline collapses into a single return stroke.
        spread = 1 - ramp(.52, .66, phase);
    }

    static void draw(Vec3[] spine, double phase, long seed, boolean low, Arc sink) {
        int n = spine.length - 1;
        Vec3 axis = spine[n].subtract(spine[n - 1]);
        if (axis.lengthSqr() < 1.e-8) return;
        ThunderDragon dragon = new ThunderDragon(spine[n], axis.normalize(), phase, seed, sink);
        dragon.body(spine, low);
        dragon.crown(low);
    }

    private static double ramp(double a, double b, double x) {
        double t = max(0, min(1, (x - a) / (b - a)));
        return t*t*(3 - 2*t);
    }

    private Vec3 at(double x, double y, double z) {
        return head.add(right.scale(x * spread)).add(up.scale(y * spread)).add(forward.scale(z));
    }

    private double noise(int key) {
        long h = seed + key * 0x9e3779b97f4a7c15L;
        h = (h ^ (h >>> 30)) * 0xbf58476d1ce4e5b9L;
        h = (h ^ (h >>> 27)) * 0x94d049bb133111ebL;
        return ((h ^ (h >>> 31)) >>> 11) * 0x1.0p-52 - 1;
    }

    // Keep every junction attached. Only the steps between junctions re-ionize.
    private void arc(int tint, double power, double width, double end, double roughness, Vec3... path) {
        if (power < .018) return;
        int id = ++channel * 373;
        double beat = time * 13;
        int tick = (int) floor(beat);
        double mix = ramp(.52, 1, beat - tick);
        double flicker = .91 + .09 * cos(time*38 + id);
        Vec3 prev = path[0];
        double w = width;
        for (int k = 1; k < path.length; k++) {
            Vec3 a = path[k-1], b = path[k];
            double length = a.distanceTo(b);
            int steps = max(1, min(24, (int) ceil(length * 3.7)));
            for (int i = 1; i <= steps; i++) {
                double u = (double)i / steps;
                double t = (k-1+u) / (path.length-1);
                int key = id + k*29 + i;
                Vec3 p = b;
                if (i != steps) {
                    double amp = min(length*.22, roughness) * (.48 + .52*sin(PI*u));
                    int j = key + 11939*tick;
                    double x = noise(key)*.54 + .46*((1-mix)*noise(j) + mix*noise(j+11939));
                    double y = noise(key+71)*.54 + .46*((1-mix)*noise(j+71) + mix*noise(j+12010));
                    p = a.lerp(b, u).add(right.scale(amp*x)).add(up.scale(amp*y))
                            .add(forward.scale(amp*.55*noise(key+137)));
                }
                double next = (width + (end-width)*t) * (i == steps ? 1 : 1+.23*noise(key+211));
                sink.emit(prev, p, (float)w, (float)next, tint, (float)(power*flicker));
                prev = p;
                w = next;
            }
        }
    }

    private void body(Vec3[] spine, boolean low) {
        int n = spine.length - 1;
        int count = low ? 6 : 11;
        Vec3[] previous = new Vec3[count];
        Vec3 side = right;
        Vec3 last = null;
        double lastWidth = 0;
        // Transport a local frame from the head back to the cloud. No closed rings or caps.
        for (int i = n; i >= 0; i--) {
            Vec3 axis = spine[min(i+1,n)].subtract(spine[max(i-1,0)]).normalize();
            Vec3 lateral = side.subtract(axis.scale(axis.dot(side)));
            if (lateral.lengthSqr() > 1.e-7) side = lateral.normalize();
            Vec3 normal = side.cross(axis).normalize();
            double u = (double)i / n;
            double envelope = ramp(0, .33, u) * (.24+.76*ramp(.04,.28,phase));
            double radius = (1.56 + .23*sin(u*26-time*6)) * envelope * spread;
            double flash = exp(-pow((u - phase*2.08)*7, 2)) + 1.25*(1-spread);
            double width = (.45 + .52*envelope + .44*flash) * (1+.23*noise(i));
            Vec3 center = spine[i].add(side.scale(noise(i+51)*radius*.22))
                    .add(normal.scale(noise(i+111)*radius*.24));
            if (i == n || i == 0) center = spine[i];
            if (last != null) arc(WHITE, 1, lastWidth, width, .17, last, center);
            last = center;
            lastWidth = width;
            if (spread < .05) continue;
            for (int j = 0; j < count; j++) {
                double angle = j*2*PI/count + 2.8*u + .51*sin(j+9*u-time*4) + .23*noise(i+j*61);
                Vec3 radial = side.scale(cos(angle)).add(normal.scale(sin(angle)));
                Vec3 p = spine[i].add(radial.scale(radius*(.92+.22*noise(i+91*j))));
                int tint = j%3 == 0 ? CYAN : j%3 == 1 ? VIOLET : BLUE;
                // A pair of heavy leaders weave inside the outer branches.
                boolean leader = j == 0 || j == count/2;
                if (leader) p = center.lerp(p, .57);
                double surge = .5 + .5*sin(14*u - time*11 + j*7);
                double power = spread * min(1, (leader ? .65 : .31) + .40*surge + .18*flash);
                double gauge = leader ? .55 : .27 + .08*surge;
                if (i < n) arc(tint, power, gauge, gauge*.92, .16, previous[j], p);
                previous[j] = p;
                if ((i + j*5)%13 == 3 && i > 3 && i < n-1) {
                    Vec3 fork = p.add(radial.scale(.7*radius)).subtract(axis.scale(.65));
                    Vec3 tip = fork.subtract(axis.scale(1.2 + radius)).add(radial.scale(.85*radius));
                    arc(tint, .78*spread, .31, .046, .24, center, p, fork, tip);
                    if (!low) arc(BLUE, .67*spread, .19, .024, .17, fork, tip.add(side.scale(.91)));
                }
            }
        }
    }

    private void crown(boolean low) {
        double gap = .52 + 1.13*ramp(.22,.45,phase);
        Vec3 tip = at(0,.12,4.06);
        arc(WHITE, 1, .67, .41+(1-spread)*1.02, .11, head, at(0,1.18,.9), at(0,.57,2.48), tip);
        if (spread < .05) return;
        for (int s : new int[]{-1,1}) {
            Vec3 temple = at(s*1.31,.79,.52);
            Vec3 bridge = at(s*.84,.38,1.95);
            Vec3 nose = at(s*.83,.43,3.69);
            Vec3 corner = at(s*1.28,-.35,.61);
            // Upper and lower forks leave a wedge of sky visible between them.
            arc(CYAN, .97*spread, .44,.35,.092, head, temple, bridge, nose, tip);
            arc(WHITE, .96*spread, .32,.38,.085, corner, at(s*.72,-.13,2.53), at(s*.74,-.11,3.96), nose);
            arc(BLUE, .88*spread, .41,.30,.12, temple, corner, at(s*.95,-.54-gap*.64,1.96),
                    at(s*.64,-.55-gap,3.56), at(0,-.36-gap,3.89));
            arc(WHITE, spread, .09,.035,.045, at(s*1.58,.57,.76), at(s*1.37,.45,1.2), bridge);
            arc(CYAN, spread, .46,.055,.13, bridge, temple, at(s*2.55,1.43,-.77));
            arc(VIOLET, .83*spread, .31,.035,.1, at(s*.64,-.55-gap,3.56),
                    at(s*.82,-1.54-gap,2.06), at(s*1.16,-1.91-gap,-.49));

            // Two long antler discharges, each splitting into three crooked leaders.
            Vec3 h1 = at(s*1.62,2.28,-1.53), h2 = at(s*2.34,2.91,-3.75);
            arc(WHITE, spread, .76,.115,.18, temple, h1, h2, at(s*2.75,4.06,-5.12), at(s*2.54,4.98,-6.48));
            arc(CYAN, .96*spread, .49,.068,.16, h1, at(s*1.75,3.35,-1.48), at(s*1.24,4.62,-2.47));
            arc(CYAN, .94*spread, .43,.066,.18, h2, at(s*3.37,3.01,-4.04), at(s*4.1,3.96,-5.38));
            arc(VIOLET, .7*spread, .35,.052,.16, h1, at(s*2.7,2.41,-2.28), at(s*3.9,2.21,-2.65));

            for (int i = 0; i < (low ? 5 : 9); i++) {
                double theta = i*(low ? .56 : .28)-1.19;
                double x = s*cos(theta), y = sin(theta);
                double length = 4.25 + 1.45*cos(i*2.4) + .48*sin(i*3+time*5);
                Vec3 joint = at(x*2.14,y*1.86+.30,-1.15);
                Vec3 end = at(x*(3.16+.61*cos(i))+s*.43*sin(time*6+i),y*2.83+.7+.58*cos(time*5+i),-length);
                arc(i%2 == 0 ? BLUE : VIOLET, .76*spread, .32,.059,.23, i%2 == 0 ? temple : corner, joint, end);
                if (!low && i%2 == 0) arc(CYAN, .65*spread, .21,.027,.18, joint, end.add(right.scale(x)));
            }

            Vec3[] whisker = new Vec3[17];
            whisker[0] = nose;
            for (int i = 1; i < whisker.length; i++) {
                double u = i/16.0, wave = u*9-time*6+s*.48;
                whisker[i] = at(s*(.83+5.35*sin(u*2.18)+.4*u*cos(wave)),.43+.93*sin(6*u)+u*sin(wave),
                        3.69+1.15*sin(5*u)-8.75*u*u);
            }
            arc(CYAN, spread, .48,.081,.116, whisker);
            arc(VIOLET, .81*spread, .26,.042,.21, whisker[6], whisker[9].add(up.scale(.72)), whisker[13]);
        }
    }
}
