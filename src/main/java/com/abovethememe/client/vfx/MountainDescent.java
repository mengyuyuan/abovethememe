package com.abovethememe.client.vfx;

/** Keep a landed shell until the server has settled and the client has the new terrain. */
final class MountainDescent {
    final long startMs, durationMs;
    private long landedMs = -1;

    MountainDescent(long now, int durationTicks) {
        startMs = now;
        durationMs = Math.max(350, durationTicks * 50L);
    }

    boolean land(long now) {
        if (landedMs >= 0) return false;
        landedMs = now;
        return true;
    }

    boolean landed() { return landedMs >= 0; }

    float progress(long now) {
        return landed() ? 1 : Math.min(1,Math.max(0,(now-startMs)/(float)durationMs));
    }

    static double drop(double t) {
        double u = Math.max(0, Math.min(1, (t-.085)/.915));
        return .12*u + .88*u*u*u;
    }

    double base(long now, double from, double bed) {
        return landed() ? bed-.035 : from + (bed-from)*drop(progress(now));
    }

    boolean expired(long now, boolean terrainReady) {
        if (!landed()) return now-startMs>durationMs+4500;
        return now-landedMs >= (terrainReady ? 320 : 1800);
    }
}
