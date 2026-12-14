package com.abovethememe.client.vfx;

import net.minecraft.world.phys.Vec3;

import static com.abovethememe.client.vfx.BanishRift.ease;

/** Two-sided incision with a recessed core, torn lips and a travelling suture of light. */
final class BanishSurface {
    @FunctionalInterface
    interface Sink {
        void emit(float x, float y, float z, int r, int g, int b, int a);
    }

    private record Slice(Vec3 line, Vec3 lip, Vec3 depth, Vec3 shine, float light) {}

    private final Slice[] slices;
    private final float fade;
    private final float pinch;
    private final float age;

    BanishSurface(BanishRift rift, long now, float density, double distance) {
        float p = rift.progress(now), close = rift.closure(now);
        age = (now - rift.startMs) * .001f;
        fade = ease(p/.035) * ease((1-close)/.34);
        pinch = ease(close/.67);
        int count = density < .6 || distance > 110 ? 48 : 96;
        slices = new Slice[count + 1];
        double edge = ease(p/.22);
        double retreat = .5 * ease((close-.22)/.78);
        double halo = .045 + Math.min(distance, 240) * .0026;
        for (int i = 0; i <= count; i++) {
            double u = i / (double) count;
            double t = retreat + edge * u * (1-2*retreat);
            double grain = hash(rift.seed, i * (96/count)) - .5;
            double swell = Math.sin(17*t + age*2.4);
            double wisp = Math.sin(61*t - age*3.1);
            double envelope = Math.pow(Math.max(0,Math.sin(Math.PI*u)), .64);
            double fissure = ease((p-t*.19)/.21) * envelope * (1-pinch);
            double ripple = (Math.abs(t-.5)*2) * (1-close);
            double notch = ripple * (.36*swell + .18*wisp + .59*grain);
            Vec3 spine = rift.spine(t).add(rift.local(.08*notch,notch,.38*notch));
            double width = fissure * (2.34 + .28*swell + .21*wisp + grain*.85);
            double trace = halo * (.4+.6*envelope) * (1 + .7*pinch);
            Vec3 lip = rift.up.scale(width + trace*.6);
            Vec3 depth = rift.normal.scale(.58*width + trace);
            Vec3 shine = rift.up.scale(trace);
            double front = 1 - ease(Math.abs(t-edge)/.13);
            float light = (float) Math.min(1, .27 + .4*pinch + front*.58 + .13*swell + .27*grain);
            slices[i] = new Slice(spine, lip, depth, shine, light);
        }
    }

    private static double hash(long seed, int i) {
        long h = seed ^ (0x9E3779B97F4A7C15L * i);
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        return ((h ^ h >>> 27) & 0xffff) / 65535.;
    }

    private static void point(Sink sink, Vec3 v, int rgb, double alpha) {
        sink.emit((float)v.x, (float)v.y, (float)v.z, rgb>>16, (rgb>>8)&255, rgb&255,
                (int)Math.round(255*Math.min(1,Math.max(0,alpha))));
    }

    private static void strip(Sink sink, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int inner, int outer,
                              double start, double end, double falloff) {
        point(sink,a,inner,start);
        point(sink,b,inner,end);
        point(sink,c,outer,end*falloff);
        point(sink,d,outer,start*falloff);
    }

    void draw(Sink sink, boolean light) {
        for (int i = 1; i < slices.length; i++) {
            Slice a = slices[i-1], b = slices[i];
            for (int side = -1; side <= 1; side += 2) {
                Vec3 aa = a.line.add(a.lip.scale(side)), bb = b.line.add(b.lip.scale(side));
                Vec3 fa = a.line.add(a.depth.scale(side)), fb = b.line.add(b.depth.scale(side));
                if (!light) {
                    double opacity = fade * (1-pinch);
                    int color = side > 0 ? 0x202739 : 0x171b27;
                    strip(sink,fa,fb,bb,aa,0x010207,color,opacity,opacity,1);
                    strip(sink,a.line.subtract(a.depth.scale(side)),b.line.subtract(b.depth.scale(side)),
                            bb,aa,0x010207,color,opacity,opacity,1);
                    strip(sink,aa,bb,bb.add(b.lip.scale(side*.64)),aa.add(a.lip.scale(side*.64)),
                            0x0e0c13,0x171c23,opacity*.86,opacity*.86,0);
                } else {
                    Vec3 da = a.shine.scale(side), db = b.shine.scale(side);
                    double wa = fade*a.light, wb = fade*b.light;
                    // Light gathers at the join. Keep a thin line at distance, even edge-on.
                    strip(sink,aa.subtract(da),bb.subtract(db),bb.add(db),aa.add(da),
                            0xffedd3,0xa9c1cc,wa,wb,.58);
                    strip(sink,aa,bb,bb.add(db.scale(6)),aa.add(da.scale(6)),
                            0xd49562,0x48343a,wa*.48,wb*.48,0);
                    strip(sink,a.line,b.line,fb,fa,0xe5eeff,0x1a3145,wa*pinch,wb*pinch,.25);
                }
            }
            if (light && i % 3 == 0) {
                double flow = .43+.57*Math.sin(age*3.6+i*1.78);
                Vec3 drift = a.line.add(a.lip.scale(flow*.79));
                Vec3 d = a.shine.scale(.83);
                Vec3 end = drift.lerp(b.line,.24);
                strip(sink,drift.subtract(d),end.subtract(d),end.add(d),drift.add(d),
                        0xcfdce6,0xceac91,fade*.46,fade*.24,0);
            }
        }
    }
}
