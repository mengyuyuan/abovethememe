package com.abovethememe.core.authorbrush;

/** Project a blocked movement onto the wall shown to observers. Y is the floor. */
public record PrisonBounds(double x, double y, double z, double radius, double height) {
    public double limit(double width) {
        return Math.max(0, radius - width * .5 - .10);
    }

    public double top(double bodyHeight) {
        return Math.max(y, y + height - bodyHeight - .10);
    }

    public boolean fits(double px, double feet, double pz, double width, double bodyHeight) {
        return width + .2 <= 2 * radius && bodyHeight + .1 <= height
                && Math.abs(px - x) <= limit(width) && Math.abs(pz - z) <= limit(width)
                && feet >= y && feet <= top(bodyHeight);
    }

    public record Hit(double x, double y, double z) {}

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(value, max));
    }

    private static double time(double origin, double delta, double min, double max) {
        if (Math.abs(delta) < 1e-8) return Double.POSITIVE_INFINITY;
        return ((delta > 0 ? max : min) - origin) / delta;
    }

    // Sweep the centre of the body through the space available to it, then project to the real wall.
    // A post-move hook can see an already escaped body. Use its last valid position in that case.
    public Hit impact(double ox, double oy, double oz, double tx, double ty, double tz,
                      double width, double bodyHeight) {
        double h = Math.min(height, bodyHeight) * .5;
        double r = limit(width);
        double lo = y + h, hi = top(2 * h) + h;
        if (Math.abs(ox - x) > r || Math.abs(oz - z) > r || oy < lo || oy > hi) {
            ox = x;
            oy = clamp(ty, lo, hi);
            if (ty < lo || ty > hi) oy = (lo + hi) * .5;
            oz = z;
        }
        double dx = tx - ox, dy = ty - oy, dz = tz - oz;
        if (Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))) < 1e-8) {
            if (Math.abs(tx - x) >= Math.abs(tz - z)) dx = tx < x ? -1 : 1;
            else dz = tz < z ? -1 : 1;
        }
        double a = time(ox, dx, x - r, x + r);
        double b = time(oy, dy, lo, hi);
        double c = time(oz, dz, z - r, z + r);
        double t = Math.min(a, Math.min(b, c));
        double px = clamp(ox + dx * t, x - r, x + r);
        double py = clamp(oy + dy * t, lo, hi);
        double pz = clamp(oz + dz * t, z - r, z + r);
        if (t == a) return new Hit(x + Math.copySign(radius, dx), py, pz);
        if (t == b) return new Hit(px, dy > 0 ? y + height : y, pz);
        return new Hit(px, py, z + Math.copySign(radius, dz));
    }
}
