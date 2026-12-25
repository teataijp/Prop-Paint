package com.paintedprophunt.taunt;

import java.util.ArrayList;
import java.util.List;

/** Schedule of forced taunts against a hunt clock. */
public final class TauntClockTest {
    static void eq(Object a, Object b, String what) { if (!a.equals(b)) throw new AssertionError(what + ": " + a + " instead of " + b); }

    public static void main(String[] x) {
        // 600 s hunt, 60 s interval: nothing at release, nothing at the very end. A manual taunt at 55 s has no way to reach the clock at all.
        TauntClock c = new TauntClock();
        List<Long> fired = new ArrayList<>();
        for (long t = 1; t <= 12000; t++) if (c.due(t, 1200, (int) (12000 - t))) fired.add(t);
        eq(fired, List.of(1200L, 2400L, 3600L, 4800L, 6000L, 7200L, 8400L, 9600L, 10800L), "regular hunt");
        eq(TauntClock.until(1100, 1200, 10900), 100L, "warning at 55 s");
        eq(TauntClock.until(1200, 1200, 10800), 1200L, "a full interval after a taunt");
        eq(TauntClock.until(11900, 1200, 100), -1L, "no warning for a taunt after the end");
        eq(TauntClock.until(11900, 1200, 101), 100L, "time was added");

        // a pause repeats the same tick, which must not fire again
        c.reset();
        eq(c.due(1200, 1200, 5000), true, "due"); eq(c.due(1200, 1200, 5000), false, "same tick again"); eq(c.due(1201, 1200, 4999), false, "next tick");
        // jumps: once, not once per missed interval; back: silent, then regular
        eq(c.due(6100, 1200, 4000), true, "jump"); eq(c.due(6101, 1200, 4000), false, "after a jump"); eq(c.due(7200, 1200, 4000), true, "next after a jump");
        eq(c.due(10, 1200, 4000), false, "new round without reset"); eq(c.due(1200, 1200, 4000), true, "regular again");
        // the host shortened the hunt
        c.reset(); eq(TauntClock.until(1000, 1200, 150), -1L, "shortened below the next taunt");
        c.due(1199, 1200, 1); eq(c.due(1200, 1200, 0), false, "end of the hunt wins");
    }
}
