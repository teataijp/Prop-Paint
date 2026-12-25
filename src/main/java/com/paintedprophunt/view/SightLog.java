package com.paintedprophunt.view;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Turns per-frame observations into reports. A picture stays on the screen until the next one replaces it, so what a frame shows lasts to the
 * following frame. Consecutive reports cover adjoining windows; stretches without anybody in view are not reported at all.
 */
public final class SightLog {
    /** What was seen, from where. */
    public record Glimpse(UUID hider, float ex, float ey, float ez, float px, float py, float pz) {}
    /** open: still on the screen when the window closed. */
    public record Entry(Glimpse glimpse, long start, long end, boolean open) {}
    public interface Out { void report(long from, long to, List<Entry> seen); }

    static final long BATCH = 2 * ViewLedger.UNIT, STALL = 10 * ViewLedger.UNIT;
    private static final class Run { long start; Glimpse g; }

    private final Out out;
    private final Map<UUID, Run> running = new HashMap<>();
    private final List<Entry> done = new ArrayList<>();
    private long from = -1, last = -1;

    public SightLog(Out out) { this.out = out; }
    public boolean idle() { return from < 0; }
    public long last() { return last; }

    /** Hunt time in ViewLedger units, never going back. */
    public void frame(long now, List<Glimpse> visible) {
        if (from >= 0 && now - last > STALL) stop(last + STALL);
        if (from < 0) { if (visible.isEmpty()) return; from = now; }
        now = Math.max(now, last); last = now;
        long at = now;
        running.entrySet().removeIf(e -> {
            for (Glimpse g : visible) if (g.hider.equals(e.getKey())) return false;
            done.add(new Entry(e.getValue().g, e.getValue().start, at, false)); return true;
        });
        for (Glimpse g : visible) { Run r = running.get(g.hider); if (r == null) { running.put(g.hider, r = new Run()); r.start = now; } r.g = g; }
        if (now - from >= BATCH) flush(now);
    }

    /** Nothing more to see: the camera was taken away. */
    public void stop(long now) {
        if (from < 0) return;
        now = Math.max(now, last);
        for (Run r : running.values()) done.add(new Entry(r.g, r.start, now, false));
        running.clear();
        if (now > from) flush(now);
        from = last = -1; done.clear();
    }

    /** Forget everything without a word: another match. */
    public void clear() { running.clear(); done.clear(); from = last = -1; }

    private void flush(long now) {
        List<Entry> l = new ArrayList<>(done);
        for (Run r : running.values()) { l.add(new Entry(r.g, r.start, now, true)); r.start = now; }
        done.clear();
        l.sort(java.util.Comparator.comparingLong(Entry::start));
        if (!l.isEmpty()) out.report(from, now, Collections.unmodifiableList(l));
        from = running.isEmpty() ? -1 : now;
        if (from < 0) last = -1;
    }
}
