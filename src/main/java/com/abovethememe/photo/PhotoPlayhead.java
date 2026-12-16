package com.abovethememe.photo;

import java.util.UUID;

/** One fractional time for all the elements in a view. Packet arrival is a clock correction,
 * never an animation frame. The server owns jumps, speed, limits and pause. */
final class PhotoPlayhead {
    private UUID photo;
    private long received;
    private int last,end;
    private double origin,rate;
    private boolean playing;
    double frame;

    void accept(UUID id,int tick,int limit,boolean moving,long now) {
        double predicted=time(now);
        double error=tick-predicted;
        boolean follow=moving && playing && id.equals(photo) && tick>last && tick-last<=8 && Math.abs(error)<1.25;
        origin=follow?predicted:tick;
        rate=follow?Math.max(.88,Math.min(1.12,1+error*.12)):1;
        playing=moving;
        photo=id;
        last=tick;
        end=limit;
        received=now;
        frame=origin;
    }

    boolean playing() { return playing; }

    private double time(long now) {
        if (!playing) return origin;
        return Math.min(Math.min(end,last+8),origin+Math.max(0,now-received)*2e-8*rate);
    }

    double sample(long now,boolean frozen) {
        if (!frozen) frame=time(now);
        else { origin=frame; received=now; }
        return frame;
    }

    // A bit represents the recorded lid target during one tick, from -12 to +8.
    // Reconstruct the ramp at any fractional time, including a cold seek into an opening.
    static float openness(int bits,double offset) {
        double stop=Math.max(0,Math.min(21,12+offset));
        double lift=0;
        for (int i=0;i<stop;i++) {
            double dt=Math.min(1,stop-i)/8;
            lift=Math.max(0,Math.min(1,lift+((bits&(1<<i))==0?-dt:dt)));
        }
        return (float)lift;
    }

    static float swing(float from,float to,float part) {
        // A swing ends at one and the next one starts at zero.
        if (to<from) to+=1;
        float progress=from+(to-from)*part;
        return progress>=1?progress-1:progress;
    }
}
