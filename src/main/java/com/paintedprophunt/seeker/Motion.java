package com.paintedprophunt.seeker;

/** The rifle's moving parts as pure functions of time, so first and third person can never disagree. Times are unpaused ticks since the shot. */
public final class Motion {
    private Motion() {}
    /** Moments that make a sound or throw something. */
    public static final int OPEN = 10, EJECT = 16, CHAMBER = 21, CLOSE = 23;
    /** The hand is back at the grip and the next shot may come. */
    public static final int DONE = ShotClock.CYCLE;
    public static final float BOLT_TRAVEL = 2.7f, BOLT_TURN = 68;
    public static final int EQUIP = 13, LIE = 6;

    public static float smooth(float t, float from, float to) { float x = Math.clamp((t - from) / (to - from), 0, 1); return x * x * (3 - 2 * x); }
    private static float window(float t, float a, float b, float c, float d) { return smooth(t, a, b) * (1 - smooth(t, c, d)); }

    /** 0 resting, 1 at the peak: a hard blow that settles with a small overshoot. */
    public static float recoil(float t) {
        if (t < 0 || t > 11) return 0;
        float fade = 1 - smooth(t, 7, 11);
        return t < 0.7f ? t / 0.7f : (float) (Math.exp(-(t - 0.7f) * 0.52f) * Math.cos((t - 0.7f) * 0.42f)) * fade;
    }
    /** 0: right hand on the grip, 1: on the bolt handle. */
    public static float hand(float t) { return window(t, 5.5f, OPEN - 0.5f, 32, 37.5f); }
    /** Handle: 0 down and locked, 1 lifted. */
    public static float turn(float t) { return window(t, OPEN, 13, 28, 31); }
    /** Bolt: 0 closed, 1 all the way back. */
    public static float back(float t) { return window(t, 13, EJECT + 0.5f, CLOSE, 28); }
    /** The rifle leans towards the working hand and its muzzle dips. */
    public static float lean(float t) { return window(t, 6, 12, 29, 36); }
    /** The spent crayon rides back on the bolt until it is thrown. */
    public static boolean spent(float t) { return t >= 13 && t < EJECT; }
    /** The next one rises out of the tin, then goes ahead of the closing bolt. */
    public static boolean fresh(float t) { return t >= 18 && t < 28.5f; }
    /** 0 down in the tin, 1 in line with the barrel. */
    public static float rise(float t) { return smooth(t, 18, CHAMBER + 0.5f); }

    /** Raising the rifle: 1 out of view, 0 ready. t: ticks since it was handed over. */
    public static float lowered(float t) { return t < 0 ? 0 : 1 - smooth(t, 0, EQUIP); }
    public static float breath(float age) { return (float) (Math.sin(age * 0.07) + 0.3 * Math.sin(age * 0.031 + 1)); }
}
