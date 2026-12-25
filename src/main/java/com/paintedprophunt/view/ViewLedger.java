package com.paintedprophunt.view;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Time in seekers' view (§10). Knows intervals, not cameras. All times are hunt time in units of 1/16 tick, so results are exact.
 * One track per seeker and hider holds the running interval; when it ends it either joins the hider's union or, too short, disappears.
 */
public final class ViewLedger<K> {
    public static final int UNIT = 16;
    /** A quarter of a second counts, anything shorter does not. */
    public static final long MIN = 5 * UNIT;
    /** How long a running interval is assumed to go on past the last report: the way of a report plus its batching. */
    public static final long GAP = 10 * UNIT;
    /** How long reports are believed without passing the server's own check (movement lags behind on the way here). */
    public static final long TRUST = 10 * UNIT;
    /** Longest window one report may cover, oldest and most advanced report accepted. */
    public static final long WINDOW = 40 * UNIT, LATE = 200 * UNIT, EARLY = 20 * UNIT;

    /** hider was on the screen from start to end; open: and still is. plausible is the server's verdict. */
    public record Seen<K>(K hider, long start, long end, boolean open, boolean plausible) {}
    private static final class Track { long start, end, sure = -1; }
    private static final class Seeker<K> { long until; final Map<K, Track> tracks = new HashMap<>(); }

    private final Map<K, Seeker<K>> seekers = new HashMap<>();
    /** Union of finished intervals per hider: sorted, disjoint. */
    private final Map<K, List<long[]>> unions = new HashMap<>();
    private final Map<K, Long> frozen = new HashMap<>();

    /**
     * One report: during [from, to] this seeker saw exactly these. Windows of one seeker never overlap, so no client can claim more time
     * than has passed. Returns false when the window itself is impossible.
     */
    public boolean report(K seeker, long from, long to, List<Seen<K>> seen, long now) {
        if (from < 0 || to < from || to - from > WINDOW || to > now + EARLY || to < now - LATE) return false;
        Seeker<K> s = seekers.computeIfAbsent(seeker, k -> new Seeker<>());
        if (to <= s.until) return false;
        boolean joined = from == s.until; from = Math.max(from, s.until);
        if (!joined) finish(s);
        Set<K> open = new HashSet<>();
        for (Seen<K> v : seen) {
            long a = Math.max(from, v.start), b = Math.min(to, v.end);
            if (b < a || frozen.containsKey(v.hider)) continue;
            Track t = s.tracks.get(v.hider);
            if (t != null && t.end != a) {
                if (a < t.end) continue; // out of order inside one report
                close(v.hider, t); t = null;
            }
            if (t != null && !v.plausible && a - Math.max(t.sure, t.start) >= TRUST) { close(v.hider, t); t = null; }
            if (t == null) { s.tracks.put(v.hider, t = new Track()); t.start = a; }
            t.end = b;
            if (v.plausible) t.sure = b;
            if (v.open && b == to) open.add(v.hider); else open.remove(v.hider);
        }
        s.until = to;
        s.tracks.entrySet().removeIf(e -> { if (open.contains(e.getKey())) return false; close(e.getKey(), e.getValue()); return true; });
        return true;
    }

    /** The seeker is gone, has another role or stopped looking. What was reported so far stands. */
    public void drop(K seeker) { Seeker<K> s = seekers.get(seeker); if (s != null) finish(s); }
    /** The hider's body stops being one: running intervals end now. A later life starts new ones. */
    public void end(K hider, long now) {
        for (Seeker<K> s : seekers.values()) { Track t = s.tracks.remove(hider); if (t != null) { t.end = until(t, now); if (t.sure >= 0) t.sure = t.end; close(hider, t); } }
    }
    /** Final value; nothing reported afterwards changes it. */
    public void freeze(K hider, long now) { if (!frozen.containsKey(hider)) { long v = units(hider, now); end(hider, now); frozen.put(hider, v); } }
    public void clear() { seekers.clear(); unions.clear(); frozen.clear(); }

    /** Units in view as of now, running intervals included if they already count. */
    public long units(K hider, long now) {
        Long f = frozen.get(hider);
        if (f != null) return f;
        List<long[]> all = new ArrayList<>();
        for (long[] i : unions.getOrDefault(hider, List.of())) if (i[0] < now) all.add(new long[]{i[0], Math.min(i[1], now)});
        for (Seeker<K> s : seekers.values()) {
            Track t = s.tracks.get(hider);
            if (t == null || t.sure < 0 || t.start >= now) continue;
            long e = until(t, now);
            if (e - t.start >= MIN) insert(all, t.start, e);
        }
        long sum = 0;
        for (long[] i : all) sum += i[1] - i[0];
        return sum;
    }

    private static long until(Track t, long now) { return now < t.end ? Math.max(t.start, now) : t.end - Math.max(t.sure, t.start) >= TRUST ? t.sure < 0 ? t.start : t.sure : now - t.end <= GAP ? now : t.end; }
    private void finish(Seeker<K> s) { s.tracks.forEach(this::close); s.tracks.clear(); }
    private void close(K hider, Track t) {
        long e = t.end - t.sure >= TRUST ? t.sure : t.end;
        if (t.sure >= 0 && e - t.start >= MIN) insert(unions.computeIfAbsent(hider, k -> new ArrayList<>()), t.start, e);
    }

    /** Adds an interval to a sorted list of disjoint ones. New ones are nearly always at the end. */
    static void insert(List<long[]> l, long a, long b) {
        int i = l.size();
        while (i > 0 && l.get(i - 1)[1] >= a) i--;
        int j = i;
        while (j < l.size() && l.get(j)[0] <= b) { a = Math.min(a, l.get(j)[0]); b = Math.max(b, l.get(j)[1]); j++; }
        l.subList(i, j).clear();
        l.add(i, new long[]{a, b});
    }
}
