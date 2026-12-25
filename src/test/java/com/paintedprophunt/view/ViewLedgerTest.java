package com.paintedprophunt.view;

import java.util.*;

/** Interval maths against the example of the specification and against counting every unit by hand. */
public final class ViewLedgerTest {
    static final int U = ViewLedger.UNIT;
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
    static void eq(long a, long b, String what) { if (a != b) throw new AssertionError(what + ": expected " + b + " but was " + a); }
    static long sec(double s) { return Math.round(s * 20 * U); }

    /** Reports [a, b] in windows of two ticks. */
    static void see(ViewLedger<String> l, String seeker, String hider, long a, long b) {
        for (long t = a; t < b; t += 32) { long e = Math.min(b, t + 32); l.report(seeker, t, e, List.of(new ViewLedger.Seen<>(hider, t, e, true, true)), e); }
    }
    /** Says that nobody is in view at the end of a window. */
    static void lost(ViewLedger<String> l, String seeker, long a) { l.report(seeker, a, a + 1, List.of(), a + 1); }

    public static void main(String[] args) {
        ViewLedger<String> l = new ViewLedger<>();
        see(l, "A", "h", sec(2), sec(5)); lost(l, "A", sec(5));
        see(l, "B", "h", sec(4), sec(7)); lost(l, "B", sec(7));
        see(l, "A", "h", sec(8), sec(8.2)); lost(l, "A", sec(8.2));
        eq(l.units("h", sec(20)), sec(5), "example of §10"); eq(l.units("h", sec(4.5)), sec(2.5), "asked in between"); eq(l.units("x", sec(20)), 0, "nobody saw this one");

        l = new ViewLedger<>(); see(l, "A", "h", 100, 179); lost(l, "A", 179); eq(l.units("h", 9999), 0, "one unit short of a quarter second");
        see(l, "A", "h", 200, 280); lost(l, "A", 280); eq(l.units("h", 9999), 80, "exactly a quarter second, counted from the start");
        // two short looks that touch at another seeker do not add up
        l = new ViewLedger<>(); see(l, "A", "h", 0, 60); lost(l, "A", 60); see(l, "B", "h", 60, 120); lost(l, "B", 120); eq(l.units("h", 999), 0, "pairs are separate");

        // running intervals
        l = new ViewLedger<>(); see(l, "A", "h", 0, 64); eq(l.units("h", 64), 0, "not yet"); eq(l.units("h", 80), 80, "goes on until told otherwise"); eq(l.units("h", 64 + 160), 224, "grace");
        eq(l.units("h", 64 + 161), 0, "silence: only what was reported"); see(l, "A", "h", 64, 320); eq(l.units("h", 320), 320, "the late reports count after all");
        l.freeze("h", 330); eq(l.units("h", 9999), 330, "final at the elimination"); see(l, "A", "h", 320, 640); eq(l.units("h", 9999), 330, "nothing after it");
        l = new ViewLedger<>(); see(l, "A", "h", 0, 320); l.drop("A"); eq(l.units("h", 330), 320, "disconnected: nothing assumed"); see(l, "A", "h", 320, 350); eq(l.units("h", 9999), 320, "and a new interval starts at zero");
        l = new ViewLedger<>(); see(l, "A", "h", 0, 320); l.end("h", 200); eq(l.units("h", 9999), 200, "role change"); see(l, "A", "h", 1000, 1100); eq(l.units("h", 9999), 300, "next life");
        l = new ViewLedger<>(); see(l, "A", "h", 0, 320); l.end("h", 400); eq(l.units("h", 9999), 400, "extended to the end of the life");

        // cheating and disorder
        l = new ViewLedger<>();
        check(!l.report("A", 0, 32, one("h", 0, 32, true), 32 - ViewLedger.EARLY - 1), "from the future"); check(!l.report("A", 0, 32, one("h", 0, 32, true), 33 + ViewLedger.LATE), "too old");
        check(!l.report("A", 0, ViewLedger.WINDOW + 1, one("h", 0, 32, true), 700), "too long"); check(!l.report("A", 40, 30, List.of(), 50) && !l.report("A", -5, 30, List.of(), 50), "backwards");
        see(l, "A", "h", 0, 320); check(!l.report("A", 0, 320, one("h", 0, 320, true), 320), "the same time twice"); eq(l.units("h", 320), 320, "counted once");
        l = new ViewLedger<>(); for (long t = 0; t < 20000; t += 32) l.report("A", t, t + 32, one("h", t, t + 32, false), t + 32); eq(l.units("h", 20000), 0, "never plausible, never counted");
        l = new ViewLedger<>(); for (long t = 0; t < 3200; t += 32) l.report("A", t, t + 32, one("h", t, t + 32, t < 320 || t >= 1600 && t < 1664), t + 32); lost(l, "A", 3200);
        long v = l.units("h", 9999); check(v >= 320 && v <= 320 + 64 + 2 * ViewLedger.TRUST, "doubt is believed for half a second at most: " + v);
        l = new ViewLedger<>(); for (long t = 0; t < 3200; t += 32) l.report("A", t, t + 32, one("h", t, t + 32, t % 160 != 0), t + 32); eq(l.units("h", 3200), 3200, "single doubts from lag do no harm");

        union(); for (int seed = 0; seed < 400; seed++) pipeline(seed);
    }
    static List<ViewLedger.Seen<String>> one(String h, long a, long b, boolean ok) { return List.of(new ViewLedger.Seen<>(h, a, b, true, ok)); }

    static void union() {
        Random r = new Random(5);
        for (int n = 0; n < 2000; n++) {
            boolean[] hit = new boolean[400]; List<long[]> l = new ArrayList<>();
            for (int i = r.nextInt(30); i >= 0; i--) { int a = r.nextInt(380), b = a + 1 + r.nextInt(19); ViewLedger.insert(l, a, b); Arrays.fill(hit, a, b, true); }
            long sum = 0, want = 0; for (long[] i : l) sum += i[1] - i[0]; for (boolean b : hit) if (b) want++;
            eq(sum, want, "union"); for (int i = 1; i < l.size(); i++) check(l.get(i)[0] > l.get(i - 1)[1], "sorted and apart");
        }
    }

    /** Random frames of several seekers through the real recorder and ledger; the truth is a table with one cell per unit. */
    static void pipeline(int seed) {
        Random r = new Random(seed); int seekers = 1 + r.nextInt(4), hiders = 1 + r.nextInt(5), end = 6000; UUID[] h = new UUID[hiders]; for (int i = 0; i < hiders; i++) h[i] = new UUID(1, i);
        ViewLedger<UUID> l = new ViewLedger<>(); boolean[][] truth = new boolean[hiders][end];
        record Sent(long at, UUID who, long from, long to, List<ViewLedger.Seen<UUID>> seen) {}
        List<Sent> sent = new ArrayList<>();
        for (int s = 0; s < seekers; s++) {
            UUID me = new UUID(2, s); long[] clock = {0}; int lag = r.nextInt(80);
            SightLog log = new SightLog((from, to, seen) -> sent.add(new Sent(to + lag, me, from, to, seen.stream().map(e -> new ViewLedger.Seen<>(e.glimpse().hider(), e.start(), e.end(), e.open(), true)).toList())));
            boolean[] on = new boolean[hiders]; long[] since = new long[hiders]; int step = 1 + r.nextInt(20), flip = 2 + r.nextInt(60);
            for (long t = r.nextInt(50); t < end; t += 1 + r.nextInt(step)) {
                List<SightLog.Glimpse> vis = new ArrayList<>(); boolean stop = r.nextInt(300) == 0;
                for (int i = 0; i < hiders; i++) {
                    boolean was = on[i], now = stop ? false : r.nextInt(flip) == 0 ? !was : was;
                    if (now && !was) since[i] = t;
                    if (was && !now && t - since[i] >= ViewLedger.MIN) Arrays.fill(truth[i], (int) since[i], (int) t, true);
                    on[i] = now; if (now) vis.add(new SightLog.Glimpse(h[i], 0, 0, 0, 0, 0, 0));
                }
                if (stop) log.stop(t); else log.frame(t, vis); clock[0] = t;
            }
            log.stop(end); for (int i = 0; i < hiders; i++) if (on[i] && end - since[i] >= ViewLedger.MIN) Arrays.fill(truth[i], (int) since[i], end, true);
        }
        sent.sort(Comparator.comparingLong(Sent::at));
        for (Sent s : sent) check(l.report(s.who, s.from, s.to, s.seen, s.at), "accepted");
        for (int i = 0; i < hiders; i++) { long want = 0; for (boolean b : truth[i]) if (b) want++; eq(l.units(h[i], end), want, "seed " + seed); l.freeze(h[i], end); eq(l.units(h[i], end + 999), want, "frozen, seed " + seed); }
    }
}
