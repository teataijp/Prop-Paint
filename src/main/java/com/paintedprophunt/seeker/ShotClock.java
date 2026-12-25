package com.paintedprophunt.seeker;

/** One rifle's readiness in unpaused hunt ticks. A shot that arrives a moment early, because the network bunched up, waits for the exact tick instead of being lost. */
public final class ShotClock {
    /** Ticks from one shot to the next, the whole bolt cycle included. */
    public static final int CYCLE = 40;
    /** How much too early a request may be and still count, later. */
    public static final int EARLY = 3;
    public enum Answer { NOW, WAIT, NO }

    private long ready = Long.MIN_VALUE;
    private int lastSeq;

    public int left(long now) { return ready <= now ? 0 : (int) Math.min(CYCLE, ready - now); }

    /** Judges a request. Sequence numbers only ever grow, so a repeated or reordered packet does nothing. ammo -1 is infinite. */
    public Answer ask(int seq, long now, int ammo) {
        if (seq <= lastSeq) return Answer.NO;
        lastSeq = seq;
        if (ammo == 0) return Answer.NO;
        int left = left(now);
        return left == 0 ? Answer.NOW : left <= EARLY ? Answer.WAIT : Answer.NO;
    }

    /** A new connection may count from one again. */
    public void rejoined() { lastSeq = 0; }
    public void fired(long now) { ready = now + CYCLE; }
}
