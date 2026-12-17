package com.abovethememe.core.longji;

/** Authoritative tick boundaries shared by motion, contact and sound. */
public enum SpineForm {
    NINE(118), DRAGON(37), FROG(37);

    public static final int ARRIVE=24, OPEN=30, RISE=38, GRASP=68, PULL=76, SLAM=89;
    public static final int RELEASE=13, IMPACT=23;
    public static final double RANGE=26, RADIUS=12;
    public final int duration;
    SpineForm(int duration) { this.duration=duration; }

    public static SpineForm choose(boolean offhand,boolean crouching) {
        return offhand ? FROG : crouching ? DRAGON : NINE;
    }
    public static SpineForm decode(int id) {
        return id==1 ? DRAGON : id==2 ? FROG : NINE;
    }

    public static double travel(double t) {
        double x=Math.max(0,Math.min(1,(t-RELEASE)/(IMPACT-RELEASE)));
        return x*x*(2-x);
    }
}
