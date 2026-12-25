package com.paintedprophunt.taunt;

/**
 * The one schedule of forced taunts. They are due at every full interval of active hunt time since release, whatever anybody does by hand.
 * It reads the hunt clock instead of counting, so pauses need no care, and a clock that jumps fires at most once.
 */
public final class TauntClock {
    private long done;

    public void reset() { done = 0; }

    /** Call every active hunt tick. True when all living hiders taunt now. left: ticks until the hunt ends; nothing sounds on or after the end. */
    public boolean due(long hunt, int period, int left) {
        long k = hunt / period;
        if (k == done) return false;
        boolean forward = k > done;
        done = k;
        return forward && left > 0;
    }

    /** Ticks until the next forced taunt, or -1 when the hunt will be over by then. */
    public static long until(long hunt, int period, int left) {
        long t = period - hunt % period;
        return t < left ? t : -1;
    }
}
