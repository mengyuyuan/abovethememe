package com.abovethememe.photo;

import java.util.UUID;

/** One fractional time for all the elements in a view. Packet arrival is a clock correction,
 * never an animation frame. The server owns jumps, speed, limits and pause. */
final class PhotoPlayhead {
    private UUID photo;
    private long received;
    private int last,start,end,speed,seek;
    private double origin,rate;
    private boolean playing;
    double frame;

    static int cycle(boolean playing,int speed,boolean back) {
        if (back) return !playing || speed>=0?-4:switch(speed) {case -4 -> -8; case -8 -> -2; default -> -4;};
        return !playing || speed<=0?4:switch(speed) {case 4 -> 8; case 8 -> 16; case 16 -> 1; case 1 -> 2; default -> 4;};
    }

    static boolean allowed(int speed) {
        return switch(speed) {case -8,-4,-2,1,2,4,8,16 -> true; default -> false;};
    }
    static void write(Photo f,net.minecraft.nbt.CompoundTag packet) {
        packet.putInt("Before",f.before());
        packet.putInt("Seek",f.seekSerial);
        packet.putInt("Speed",f.speed);
        packet.putInt("Fraction",f.fraction);
        if (f.looping()) {
            packet.putInt("LoopA",f.loopA);
            packet.putInt("LoopB",f.loopB);
        }
    }

    void accept(net.minecraft.nbt.CompoundTag packet,long now) {
        boolean loop=packet.getInt("LoopA")<packet.getInt("LoopB");
        accept(packet.getUUID("Id"),packet.getInt("Time"),loop?packet.getInt("LoopB"):packet.getInt("End"),
                packet.getBoolean("Playing"),now,loop?packet.getInt("LoopA"):-packet.getInt("Before"),
                packet.getInt("Speed"),packet.getInt("Fraction"),packet.getInt("Seek"));
    }
    void accept(UUID id,int tick,int end,boolean moving,long now) {
        accept(id,tick,end,moving,now,Integer.MIN_VALUE,4,0,0);
    }
    void accept(UUID id,int tick,int end,boolean moving,long now,int start,int nextSpeed,int fraction,int serial) {
        if (!allowed(nextSpeed)) nextSpeed=4;
        double cursor=tick+(moving?fraction*.25:0);
        double predicted=time(now);
        double error=cursor-predicted;
        boolean follow=moving && playing && id.equals(photo) && speed==nextSpeed && seek==serial
                && Math.abs(tick-last)<=8 && Math.abs(error)<1.25 && (long)(tick-last)*speed>=0;
        origin=follow?predicted:cursor;
        speed=nextSpeed;
        seek=serial;
        rate=speed*.25*(follow?Math.max(.88,Math.min(1.12,1+Math.signum(speed)*error*.12)):1);
        playing=moving;
        photo=id;
        last=tick;
        this.start=start;
        this.end=end;
        received=now;
        frame=origin;
    }

    boolean playing() { return playing; }

    private double time(long now) {
        if (!playing) return origin;
        return Math.max(Math.max(start,last-8),Math.min(Math.min(end,last+8),origin+Math.max(0,now-received)*2e-8*rate));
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
