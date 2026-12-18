package com.abovethememe.core.longji;

/** One clock for the server, the passenger seat, the cut-in and the nine manifestations. */
public enum SpineForm {
    NINE(208), DRAGON(46), FUSE(34), STOMP(15), PUNCH(10);

    public static final int COUNT=9, FIRST=12, INTERVAL=14;
    public static final int ARRIVE=9, OPEN=119, RISE=FIRST+8*INTERVAL, GRASP=148, PULL=158, SLAM=173;
    public static final int RELEASE=19, IMPACT=31;
    public static final float BODY_SCALE=1.8f, EXTRA_REACH=1.5f;
    public static final double RANGE=26, RADIUS=12, AIM=12;
    public final int duration;
    SpineForm(int duration) { this.duration=duration; }

    public static SpineForm decode(int id) {
        return switch(id) {
            case 1 -> DRAGON;
            case 2 -> FUSE;
            case 3 -> STOMP;
            case 4 -> PUNCH;
            default -> NINE;
        };
    }

    /** Sequence indices start at zero. The black dragon is always last. */
    public static int reveal(int index) { return FIRST+index*INTERVAL; }

    public static int ranks(double t) {
        return t<FIRST || t>=NINE.duration ? 0 : Math.min(COUNT,1+(int)((t-FIRST)/INTERVAL));
    }

    public static double smooth(double t,double start,double end) {
        double q=Math.max(0,Math.min(1,(t-start)/(end-start)));
        return q*q*(3-2*q);
    }

    /** The bulge spreads over a few frames, while an emerging dragon is still taking shape. */
    public static double growth(double t,int index) {
        int start=reveal(index);
        return smooth(t,start,start+10);
    }

    public static double mass(double t) {
        double value=0;
        for(int i=0;i<COUNT;i++) value+=growth(t,i);
        return value/COUNT;
    }

    /** Vertical change of the rider's feet. Origin stays at the point of casting. */
    public static double lift(double t) {
        double rise=smooth(t,0,ARRIVE+1)*(1-smooth(t,190,207));
        return rise*(.83+.055*Math.sin(t*.145)+.085*mass(t)
                +.14*smooth(t,GRASP,PULL)-.22*Math.sin(Math.PI*smooth(t,SLAM-4,SLAM+8)));
    }

    /** Rope goes taut first. The heavy lid and the carrier catch up a few ticks later. */
    public static double advance(double t) {
        double recoil=Math.sin(Math.PI*smooth(t,SLAM,SLAM+9));
        return (smooth(t,PULL+2,SLAM+1)-.10*recoil)*(1-smooth(t,SLAM+8,206));
    }

    /** The front lip of the bronze lid is also the seated player's hip joint. */
    public static double hip(double t) { return .81+.19*mass(t); }

    public static double travel(double t) {
        double x=Math.max(0,Math.min(1,(t-RELEASE)/(IMPACT-RELEASE)));
        return x*x*(2-x);
    }
}
