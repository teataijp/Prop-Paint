package com.paintedprophunt.seeker;

import static com.paintedprophunt.seeker.ShotClock.Answer.*;

public final class ShotClockTest {
    static void is(Object got, Object want, String what) { if (!got.equals(want)) throw new AssertionError(what + ": " + got + " instead of " + want); }

    public static void main(String[] a) {
        ShotClock c = new ShotClock();
        is(c.ask(1, 0, 3), NOW, "first shot"); c.fired(0);
        is(c.left(0), 40, "cooldown starts at 40");
        is(c.ask(2, 36, 2), NO, "four ticks early");
        is(c.ask(3, 37, 2), WAIT, "three ticks early waits");
        is(c.ask(3, 40, 2), NO, "a repeated packet");
        is(c.ask(2, 40, 2), NO, "an older packet");
        is(c.ask(4, 40, 2), NOW, "exactly 40 ticks later"); c.fired(40);
        is(c.ask(5, 80, 0), NO, "empty"); is(c.ask(6, 80, -1), NOW, "infinite");
        c.rejoined(); is(c.ask(1, 80, 1), NOW, "a new connection counts from one"); c.fired(80); is(c.ask(2, 100, 1), NO, "reconnecting does not cock the rifle");
        // Holding fire down as fast as packets go: 600 seconds give exactly one shot every two.
        ShotClock f = new ShotClock(); int shots = 0; long last = -40;
        for (int t = 0, s = 0; t < 12000; t++) if (f.ask(++s, t, -1) == NOW) { f.fired(t); shots++; is(t - last >= 40, true, "distance"); last = t; }
        is(shots, 300, "shots in ten minutes");
        // The moving parts fit into the cycle and are home at its end.
        for (float t : new float[]{0, 38, 39, 40, 60}) is(Motion.back(t) == 0 && Motion.turn(t) == 0 && Motion.hand(t) == 0 && (t == 0 || Motion.lean(t) == 0) && !Motion.spent(t) && !Motion.fresh(t), true, "at rest at " + t);
        for (float t = 0; t < 40; t += 0.1f) {
            is(Motion.back(t) == 0 || Motion.turn(t) > 0.99f, true, "the bolt only slides while its handle is up, " + t);
            is(Motion.turn(t) == 0 || Motion.hand(t) > 0.97f, true, "nothing moves without the hand, " + t);
            is(Math.abs(Motion.back(t + 0.1f) - Motion.back(t)) < 0.06f, true, "no jump, " + t);
        }
        // Posture.
        is(Prone.next(false, true, () -> false), true, "down needs no room"); is(Prone.next(true, false, () -> false), true, "stays down without room");
        is(Prone.next(true, false, () -> true), false, "stands up with room"); is(Prone.next(false, false, () -> false), false, "a standing body under a new roof is not pressed down");
        is(Prone.SPEED, 0.4, "speed");
    }
}
