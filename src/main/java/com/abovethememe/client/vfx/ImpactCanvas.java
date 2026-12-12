package com.abovethememe.client.vfx;

import net.minecraft.world.phys.Vec3;

import static java.lang.Math.*;

/** World-space geometry shared by spell impacts. Everything is relative to the packet anchor.
 * The sink can also be a headless test collector. All shapes share one texture atlas. */
final class ImpactCanvas {
    interface Sink {
        void put(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, int alpha, int profile);
    }
    static final int FILL = 0, THREAD = 1, LIGHT = 2, HAZE = 3, WISP = 7;
    static final int PROFILES = 11, TILE = 128;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 X = new Vec3(1, 0, 0);
    private final Vec3 eye, view, right, up, dir;
    final Vec3 tip;
    private final double density;
    private final int limit;
    private final Sink sink;
    private int used;

    ImpactCanvas(Vec3 eye, Vec3 direction, Vec3 tip, double density, int limit, Sink sink) {
        this.eye = eye;
        this.view = eye.lengthSqr() > 1.e-6 ? eye.normalize() : X;
        this.right = view.cross(abs(view.y) < .98 ? UP : X).normalize();
        this.up = right.cross(view).normalize();
        this.dir = direction.lengthSqr() > 1.e-6 ? direction.normalize() : UP;
        this.tip = tip;
        this.density = density;
        this.limit = limit;
        this.sink = sink;
    }

    int used() { return used; }
    int count(int high) { return high <= 0 ? 0 : max(1, (int) round(high * density)); }
    Vec3 view() { return view; }
    Vec3 dir() { return dir; }
    Vec3 at(double x, double y, double z) { return new Vec3(x, y, z); }

    private void emit(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, double opacity, int profile) {
        if (used >= limit || !(opacity > .006)) return;
        int alpha = (int) round(min(1, opacity) * 255);
        if (alpha == 0) return;
        used++;
        sink.put(a, b, c, d, rgb, alpha, profile);
    }

    void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, double alpha) {
        emit(a, b, c, d, rgb, alpha, FILL);
    }

    void line(Vec3 a, Vec3 b, double width, int rgb, double alpha) {
        ribbon(a, b, width * 3.6, width * 3.6, rgb, alpha, THREAD);
    }

    void beam(Vec3 a, Vec3 b, double widthA, double widthB, int rgb, double alpha) {
        ribbon(a, b, widthA, widthB, rgb, alpha, FILL);
    }

    private void ribbon(Vec3 a, Vec3 b, double wa, double wb, int rgb, double alpha, int profile) {
        if (used >= limit || alpha <= .006 || max(wa,wb) <= 0) return;
        Vec3 axis = b.subtract(a);
        if (axis.lengthSqr() < 1.e-12) return;
        Vec3 side = axis.cross(eye.subtract(a));
        if (side.lengthSqr() < 1.e-12) side = axis.cross(abs(axis.normalize().y) > .98 ? X : UP);
        side = side.normalize();
        Vec3 sa = side.scale(max(0, wa)*.5), sb = side.scale(max(0, wb)*.5);
        emit(a.subtract(sa), a.add(sa), b.add(sb), b.subtract(sb), rgb, alpha, profile);
    }

    void puff(Vec3 center, double radiusX, double radiusY, double rotationRadians,
              int rgb, double alpha, int variant) {
        if (used >= limit || radiusX <= 0 || radiusY <= 0 || alpha <= .006) return;
        double co = cos(rotationRadians), si = sin(rotationRadians);
        Vec3 dx = right.scale(co).add(up.scale(si)).scale(radiusX);
        Vec3 dy = up.scale(co).subtract(right.scale(si)).scale(radiusY);
        emit(center.subtract(dx).subtract(dy), center.add(dx).subtract(dy),
                center.add(dx).add(dy), center.subtract(dx).add(dy), rgb, alpha, HAZE+(variant & 3));
    }

    void plume(Vec3 from, Vec3 to, double baseWidth, double endWidth, int rgb, double alpha, int variant) {
        ribbon(from, to, baseWidth, endWidth, rgb, alpha, WISP+(variant & 3));
    }

    void spark(Vec3 center, double size, int rgb, double alpha) {
        if (used >= limit || size <= 0 || alpha <= .006) return;
        Vec3 dx = right.scale(size*1.65), dy = up.scale(size*1.65);
        emit(center.subtract(dx).subtract(dy), center.add(dx).subtract(dy),
                center.add(dx).add(dy), center.subtract(dx).add(dy), rgb, alpha, LIGHT);
    }

    void ring(Vec3 center, Vec3 normal, double radius, double width, int rgb, double alpha, int segments) {
        if (used >= limit || alpha <= .006 || radius <= .0001 || normal.lengthSqr() < 1.e-8) return;
        Vec3 n = normal.normalize();
        Vec3 x = n.cross(abs(n.y) < .98 ? UP : X).normalize(), z = x.cross(n);
        int steps = min(160, max(8, segments));
        Vec3 last = center.add(x.scale(radius));
        for (int i=1; i<=steps && used < limit; i++) {
            double phi = 2 * PI * i / steps;
            Vec3 point = center.add(x.scale(radius*cos(phi))).add(z.scale(radius*sin(phi)));
            line(last, point, width, rgb, alpha);
            last = point;
        }
    }
}
