package com.abovethememe.client.egg;

import java.util.Arrays;

/** Render-thread pacing. Use the other player's receipt, not the local socket's write speed. */
final class EggFlow {
    private static final long MS = 1_000_000L, PERIOD = 1_000_000_000L / 60;
    private final long[] sent = new long[32];
    // Bytes per millisecond, not frames per tick. The slow profiles reduce pixels first.
    private static final int[] RATE = {5600, 3600, 2200, 1330, 930, 490};
    private final long[] delivered = new long[sent.length];
    private int serial, received, pressure, stable, samples;
    private long lateSince, probeAfter, lastRate;
    private int limitedAt;
    private long baseline = Long.MAX_VALUE, next, lastSend, lastDrop, wire, total, start, atStart;
    private final Scale game = new Scale(1280, 1024, 768, 544, 448, 368);
    private final Scale panel = new Scale(1920, 1280, 896, 704, 576, 480);

    // The two views have very different costs. Leave a slow machine more time per pixel
    // without throttling the frame clock or permanently shrinking a quiet inventory.
    private static final class Scale {
        final int[] widths;
        int tier, busy, easy;
        Scale(int... widths) { this.widths = widths; }
        void reset() { tier = busy = easy = 0; }
        void record(int width, long nanos, int bytes, int pressure) {
            if (pressure != 0 || width > widths[tier]) return;
            if (nanos > PERIOD - 2*MS || bytes > 91_000) {
                easy = 0;
                if (++busy >= 5 && tier < widths.length-1) {
                    tier++;
                    busy = 0;
                }
            } else {
                busy = Math.max(0,busy-1);
                if (tier > 0 && nanos < 8*MS && bytes < 43_000 && ++easy >= 150) {
                    tier--;
                    easy = 0;
                }
            }
        }
    }

    void reset() {
        received = serial;
        pressure = stable = samples = 0;
        total = start = atStart = lateSince = probeAfter = lastRate = 0;
        limitedAt = 0;
        wire = next = lastSend = lastDrop = 0;
        baseline = Long.MAX_VALUE;
        game.reset();
        panel.reset();
        Arrays.fill(sent,0);
    }

    private int profile() {
        // Until the first receipt, do not fill a potentially slow uplink with full-size images.
        return baseline == Long.MAX_VALUE && serial != received ? 3 : pressure;
    }

    int width(boolean menu) {
        Scale s = menu ? panel : game;
        return s.widths[Math.max(profile(),s.tier)];
    }

    void encoded(boolean menu, int width, long nanos, int bytes) {
        (menu ? panel : game).record(width,nanos,bytes,profile());
    }

    int targetBytes(boolean menu) {
        int p = profile();
        if (p == 0) return menu ? 82_000 : 68_000;
        return RATE[p]*(p == 5 ? 20 : 14);
    }

    boolean ready(long now) {
        if (now < next || now < wire) return false;
        // Allow propagation delay on a long link, but do not turn a stalled client into a queue.
        int window = baseline == Long.MAX_VALUE ? 6 : (int)Math.min(20,Math.max(8,4+baseline/PERIOD));
        if (serial - received >= window) {
            if (now - lastSend < 175*MS) return false;
            slow(now,0);
        }
        return true;
    }

    void sampled(long now) {
        long interval = pressure <= 4 ? PERIOD : 25*MS;
        // Preserve the fractional remainder at 60/90/144 Hz. Never replay missed captures.
        next = next <= now-interval ? now+interval/2 : next+interval;
    }

    int sent(long now, int length) {
        lastSend = now;
        int budget = RATE[profile()];
        sent[++serial & 31] = now;
        total += length;
        delivered[serial & 31] = total;
        wire = Math.max(wire,now - 24*MS) + (long)length*MS/budget;
        return serial;
    }

    private void slow(long now, long throughput) {
        stable = 0;
        if (lastDrop != 0 && now-lastDrop < 400*MS) return;
        // Do not spend seconds at low resolution after one expensive terrain tick.
        if (lateSince == 0) lateSince = now;
        if (baseline < 25*MS && now-lateSince < 220*MS) {
            // A batch of delayed receipts on a fast LAN is not a sustained bandwidth estimate.
            pressure = Math.max(pressure,1);
            lastDrop = now;
            return;
        }
        // An unanswered probe during the same stall carries even less information than
        // a late receipt. Both must see sustained pressure before entering the slow tiers.
        if (pressure >= 3 && now-lateSince < 525*MS) return;
        pressure = Math.min(RATE.length-1,pressure+1);
        if (throughput > 0 && pressure < 3) {
            while (pressure < 3 && RATE[pressure] > throughput*1.16) pressure++;
        }
        if (pressure >= 2) {
            limitedAt = pressure;
            probeAfter = now+9_000*MS;
        }
        lastDrop = now;
        wire = Math.min(wire,now+PERIOD);
    }

    void acknowledge(int id,long now) {
        if (id <= received || id > serial || serial-id >= sent.length) return;
        received = id;
        long elapsed = now-sent[id & 31];
        if (elapsed <= 0) return;
        if (baseline == Long.MAX_VALUE && elapsed > 65*MS) pressure = 3;
        baseline = Math.min(baseline,elapsed);
        long extra = elapsed-baseline;
        // Measure a window, not a single packet. Receipts for a whole tick can arrive together.
        long span = now-start;
        long rate = 0;
        if (start == 0 || span >= 165*MS) {
            if (start != 0 && samples >= 2 && span < 460*MS)
                lastRate = rate = (delivered[id & 31]-atStart)*MS/span;
            start = now;
            atStart = delivered[id & 31];
            samples = 0;
        } else samples++;
        if (extra > 48*MS) {
            if (lateSince == 0) lateSince = now;
            if (extra > 90*MS || (rate > 0 && rate < RATE[pressure]*.85)) slow(now,lastRate);
        } else {
            lateSince = 0;
            // A high, steady ping is not congestion. Probe quickly at startup, but do
            // not keep alternating between two sizes on an already measured uplink.
            if (pressure > 0 && ++stable >= 12 && (now >= probeAfter || pressure != limitedAt)) {
                pressure--;
                stable = 0;
            }
        }
    }
}
