package com.paintedprophunt.core.paint;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The server's copy of one painting with everybody's undo history. Every pixel remembers which gesture wrote it last. Undo gives a pixel
 * back its earlier colour and earlier owner only while that gesture still owns it, so nobody can undo (or redo over) someone else's later work.
 * Histories keep 16x16 tiles of changed pixels only: at most MAX_ACTIONS gestures and MAX_BYTES per artist, oldest dropped first; the newest
 * gesture always stays. 50 drags over a whole noisy 64x64 face fit (about 1 MB), so the byte limit only bites on far larger faces.
 */
public final class PaintLedger {
    public static final int MAX_ACTIONS = 50, MAX_BYTES = 4 << 20;
    private static final int CELL = 16, SERIAL_BITS = 22, MAX_ARTISTS = 1 << 32 - SERIAL_BITS - 1;

    public final Painting painting = new Painting();
    private final Map<Integer, int[]> owners = new HashMap<>();
    private final Map<UUID, Artist> artists = new HashMap<>();

    private static final class Artist {
        final int index;
        int serial;
        long bytes;
        Entry open;
        final ArrayDeque<Entry> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
        Artist(int index) { this.index = index; }
    }

    private static final class Entry {
        final int gesture, id, surface;
        final Map<Integer, Cell> cells = new HashMap<>();
        boolean changed;
        long bytes;
        Entry(int gesture, int id, int surface) { this.gesture = gesture; this.id = id; this.surface = surface; }
        void measure() { bytes = 96; for (Cell c : cells.values()) bytes += c.pack(); }
    }

    /** Pixels and owners to put back. While undone it holds the painted pixels instead. */
    private static final class Cell {
        private int[] px = new int[CELL * CELL], owner = new int[CELL * CELL];
        private int onePx, oneOwner;
        final long[] mask = new long[CELL * CELL / 64];
        boolean has(int i) { return (mask[i >> 6] >>> i & 1) != 0; }
        void clear(int i) { mask[i >> 6] &= ~(1L << i); }
        int px(int i) { return px == null ? onePx : px[i]; }
        int owner(int i) { return owner == null ? oneOwner : owner[i]; }
        void put(int i, int p, int o) { px[i] = p; owner[i] = o; mask[i >> 6] |= 1L << i; }
        void unpack() {
            if (px == null) { px = new int[CELL * CELL]; Arrays.fill(px, onePx); }
            if (owner == null) { owner = new int[CELL * CELL]; Arrays.fill(owner, oneOwner); }
        }
        /** Uniform arrays shrink to one value. Returns the memory used. */
        int pack() {
            if (px != null) { Integer v = same(px); if (v != null) { onePx = v; px = null; } }
            if (owner != null) { Integer v = same(owner); if (v != null) { oneOwner = v; owner = null; } }
            return 160 + (px == null ? 0 : px.length * 4) + (owner == null ? 0 : owner.length * 4);
        }
        private Integer same(int[] a) {
            boolean any = false; int v = 0;
            for (int i = 0; i < a.length; i++) if (has(i)) { if (!any) { any = true; v = a[i]; } else if (a[i] != v) return null; }
            return v;
        }
    }

    /** Applies one op as part of an artist's gesture and counts the revision up. False when the face cannot take it (size differs from its first use, or limits). */
    public boolean apply(UUID who, int gesture, PaintOp op) {
        Artist a = artists.get(who);
        if (a == null) {
            if (artists.size() >= MAX_ARTISTS) return false;
            artists.put(who, a = new Artist(artists.size() + 1));
        }
        if (a.open != null && (a.open.gesture != gesture || a.open.surface != op.surface())) commit(a);
        Canvas c = painting.open(op.surface(), op.w(), op.h());
        if (c == null) return false;
        if (a.open == null) {
            a.serial = (a.serial + 1) & (1 << SERIAL_BITS) - 1;
            a.open = new Entry(gesture, a.index << SERIAL_BITS | a.serial, op.surface());
            dropRedo(a);
        }
        Entry e = a.open;
        int[] own = owners.computeIfAbsent(op.surface(), k -> new int[c.px.length]);
        int cols = (c.w + CELL - 1) / CELL, index = a.index;
        List<Entry> foreign = foreignRedo(a, op.surface());
        op.raster((y, x0, x1, argb) -> {
            Cell cell = null; int key = -1;
            for (int x = x0, i = y * c.w + x0; x < x1; x++, i++) {
                int old = c.px[i], o = own[i];
                int k = (y / CELL) * cols + x / CELL, at = (y % CELL) * CELL + x % CELL;
                if (o == e.id || old == argb && o >>> SERIAL_BITS == index) {
                    // this gesture's own pixel, or an identical one of the same artist: the owner stays, so a foreign redo has to be told
                    if (old != argb) { c.px[i] = argb; e.changed = true; }
                    for (Entry f : foreign) { Cell z = f.cells.get(k); if (z != null) z.clear(at); }
                    continue;
                }
                if (k != key) { key = k; cell = e.cells.computeIfAbsent(k, z -> new Cell()); }
                cell.put(at, old, o);
                own[i] = e.id;
                if (old != argb) { c.px[i] = argb; e.changed = true; }
            }
        });
        painting.revision++;
        return true;
    }

    private List<Entry> foreignRedo(Artist me, int surface) {
        List<Entry> out = List.of();
        if (artists.size() > 1) for (Artist o : artists.values()) if (o != me) for (Entry e : o.redo) if (e.surface == surface) { if (out.isEmpty()) out = new ArrayList<>(); out.add(e); }
        return out;
    }

    /** Ends the gesture: everything since its first op is one undo step. */
    public void commit(UUID who) { Artist a = artists.get(who); if (a != null) commit(a); }

    private void commit(Artist a) {
        Entry e = a.open;
        a.open = null;
        if (e == null || !e.changed) return;
        e.measure();
        a.undo.addLast(e); a.bytes += e.bytes;
        while (a.undo.size() > 1 && (a.undo.size() > MAX_ACTIONS || a.bytes > MAX_BYTES)) a.bytes -= a.undo.removeFirst().bytes;
    }

    private void dropRedo(Artist a) { for (Entry e : a.redo) a.bytes -= e.bytes; a.redo.clear(); }

    /** Takes back (or repeats) this artist's last gesture. Returns the exact pixels as ops for everybody, already applied and counted; empty when there was nothing to do. */
    public List<PaintOp> undo(UUID who, boolean redo) {
        Artist a = artists.get(who);
        if (a == null) return List.of();
        commit(a);
        ArrayDeque<Entry> from = redo ? a.redo : a.undo, to = redo ? a.undo : a.redo;
        while (!from.isEmpty()) {
            Entry e = from.removeLast();
            a.bytes -= e.bytes;
            Rect r = swap(e, redo);
            if (r == null) continue; // completely painted over by somebody else: nothing left of it, try the one before
            e.measure();
            to.addLast(e); a.bytes += e.bytes;
            Canvas c = painting.get(e.surface);
            List<PaintOp> out = new ArrayList<>();
            int t = PaintOp.TILE;
            for (int y = r.y(); y < r.y() + r.h(); y += t) for (int x = r.x(); x < r.x() + r.w(); x += t) {
                int bw = Math.min(t, r.x() + r.w() - x), bh = Math.min(t, r.y() + r.h() - y);
                out.add(new PaintOp.Region(e.surface, c.w, c.h, x, y, bw, bh, PaintCodec.read(c, x, y, bw, bh)));
            }
            painting.revision += out.size();
            return out;
        }
        return List.of();
    }

    private Rect swap(Entry e, boolean redo) {
        Canvas c = painting.get(e.surface);
        int[] own = owners.get(e.surface);
        int cols = (c.w + CELL - 1) / CELL;
        Rect.Builder r = new Rect.Builder();
        for (var it = e.cells.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            Cell cell = en.getValue();
            int ox = en.getKey() % cols * CELL, oy = en.getKey() / cols * CELL;
            cell.unpack();
            boolean any = false;
            for (int i = 0; i < CELL * CELL; i++) {
                if (!cell.has(i)) continue;
                int x = ox + i % CELL, y = oy + i / CELL, p = y * c.w + x, before = cell.owner(i);
                if (own[p] != (redo ? before : e.id)) { cell.clear(i); continue; }
                int now = c.px[p], then = cell.px(i);
                cell.px[i] = now;
                c.px[p] = then;
                own[p] = redo ? e.id : before;
                any = true;
                if (now != then) r.add(x, y);
            }
            if (!any) it.remove();
        }
        return r.build();
    }

    /** Steps available, an unfinished gesture included. */
    public int undoSteps(UUID who) { Artist a = artists.get(who); return a == null ? 0 : a.undo.size() + (a.open != null && a.open.changed ? 1 : 0); }
    public int redoSteps(UUID who) { Artist a = artists.get(who); return a == null ? 0 : a.redo.size(); }
    public long historyBytes(UUID who) { Artist a = artists.get(who); return a == null ? 0 : a.bytes; }
    /** Forgets the oldest undo step to save memory. The painting is untouched. False when there is none left. */
    public boolean forgetOldest(UUID who) {
        Artist a = artists.get(who);
        if (a == null || a.undo.isEmpty() && a.redo.isEmpty()) return false;
        a.bytes -= (a.undo.isEmpty() ? a.redo : a.undo).removeFirst().bytes;
        return true;
    }
}
