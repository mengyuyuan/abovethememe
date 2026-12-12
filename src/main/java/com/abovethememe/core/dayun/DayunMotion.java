package com.abovethememe.core.dayun;

/** Shared, side-independent timing. Tick 13 is both fist contact and the single server hit. */
public final class DayunMotion {
    public static final int TRANSFORM_TICKS = 24;
    public static final int LIFT_END = 9;
    public static final int IMPACT = 13;
    public static final int HOLD_END = 16;
    public static final int END = 21;
    public static final int FOLD_TICKS = 10;
    public static final float STEP = 1.92f;
    public static final float FIST_OFFSET = .66f;
    public static final float MIN_REACH = 1.35f;
    public static final float MAX_REACH = 2.65f;
    public static final float SPEED = .38f;
    public static final float FIST_RADIUS = .96f;

    private DayunMotion() {}

    /** All four parameters are cumulative. Hold starts at contact and ends at the first lift-off. */
    public record Pose(float lift, float swing, float hold, float recover) {}

    public static Pose pose(float tick) {
        float down = clamp((tick-LIFT_END)/(IMPACT-LIFT_END));
        return new Pose(smooth(tick/LIFT_END),down*down,
                smooth((tick-IMPACT)/(HOLD_END-IMPACT)),smooth((tick-HOLD_END)/(END-HOLD_END)));
    }

    public static float smooth(float t) {
        float x = clamp(t);
        return x*x*(3-2*x);
    }

    private static float clamp(float t) { return Math.max(0,Math.min(1,t)); }

    /** Radians accumulated from actual travel. Stops at walls and while planting both feet. */
    public static float advance(float phase, double distance) {
        return phase + (float)(Math.max(0,distance) * Math.PI / STEP);
    }

    /** Brake before the planting distance. A heavy chassis must turn before it accelerates. */
    public static double speed(double previous, double range, double yawError) {
        double alignment = Math.max(0, Math.cos(Math.toRadians(yawError)));
        double approach = Math.max(0,Math.min(1,(range-1.65)/2.8));
        double target = SPEED * approach * alignment * alignment;
        return Math.max(0,Math.min(SPEED, previous + Math.max(-.082,Math.min(.047,target-previous))));
    }
}
