package com.abovethememe.client.egg;

import java.util.Arrays;

/** Render-thread pacing. Use the other player's receipt, not the local socket's write speed. */
final class EggFlow {
    private static final long MS = 1_000_000L;
    private final long[] sent = new long[16];
    private int serial, received, pressure, stable;
    private long baseline = Long.MAX_VALUE, next, lastSend, lastDrop, wire;

    void reset() {
        received = serial;
        pressure = stable = 0;
        wire = next = lastSend = lastDrop = 0;
        baseline = Long.MAX_VALUE;
        Arrays.fill(sent,0);
    }

    int width(boolean menu) {
        if (menu) return pressure == 0 ? 1920 : pressure == 1 ? 1440 : 1152;
        return pressure == 0 ? 1280 : pressure == 1 ? 960 : 768;
    }

    boolean ready(long now) {
        if (now < next || now < wire) return false;
        int pending = serial - received;
        if (pending >= 6) {
            // If all outstanding frames were dropped, allow a periodic new independent frame.
            if (now - lastSend < 350*MS) return false;
            slow(now);
        }
        return true;
    }

    void sampled(long now) {
        long interval = (pressure == 0 ? 33 : pressure == 1 ? 42 : 60)*MS;
        next = Math.max(now - interval/3, next) + interval;
    }

    int sent(long now, int length) {
        lastSend = now;
        sent[++serial & 15] = now;
        // Space large images out instead of building a queue behind movement packets.
        int budget = pressure == 0 ? 5600 : pressure == 1 ? 1400 : 600; // bytes/ms
        // Account for the network cost on its own timeline, including time spent encoding.
        wire = Math.max(wire,now - 65*MS) + (long)length*MS/budget;
        return serial;
    }

    private void slow(long now) {
        stable = 0;
        if (now-lastDrop > 450*MS) {
            pressure = Math.min(2,pressure+1);
            lastDrop = now;
        }
    }

    void acknowledge(int id,long now) {
        if (id <= received || id > serial || serial-id >= sent.length) return;
        received = id;
        long elapsed = now-sent[id & 15];
        if (elapsed <= 0) return;
        baseline = Math.min(baseline,elapsed);
        long extra = elapsed-baseline;
        if (extra > 95*MS || elapsed > 290*MS) slow(now);
        else if (extra < 70*MS && ++stable >= 48) {
            pressure = Math.max(0,pressure-1);
            stable = 0;
        }
    }
}
