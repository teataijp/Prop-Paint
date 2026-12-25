package com.paintedprophunt.paint;

import com.paintedprophunt.core.paint.*;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import java.util.*;

/** Ops, codec and undo history. */
public final class PaintCoreTest {
    static final int RED = 0xFFFF0000, BLUE = 0xFF0000FF, GREEN = 0xFF00FF00, BLACK = 0xFF000000;
    static final UUID A = new UUID(1, 1), B = new UUID(2, 2);
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
    static PaintOp.Stroke stroke(int argb, int size, int... p) { return new PaintOp.Stroke(7, 64, 64, argb, size, p); }

    public static void main(String[] x) {
        strokes(); clipping(); pasteRules(); problems(); codec(); wholePainting(); undoBasics(); collaborators(); collaboratorsFuzz(); budget(); speed();
    }

    static void strokes() {
        Random r = new Random(1);
        for (int n = 0; n < 400; n++) {
            int size = 1 + r.nextInt(32), w = 1 + r.nextInt(100), h = 1 + r.nextInt(100), k = 1 + r.nextInt(5);
            int[] p = new int[k * 2];
            for (int i = 0; i < p.length; i++) p[i] = r.nextInt(((i & 1) == 0 ? w : h) + 20) - 10;
            PaintOp.Stroke s = new PaintOp.Stroke(1, w, h, RED, size, p);
            check(s.problem() == null, "valid");
            Canvas c = new Canvas(w, h), again = new Canvas(w, h), pieces = new Canvas(w, h);
            s.apply(c); s.apply(again);
            check(s.apply(again) == null, "a repeated op changes nothing");
            check(c.equals(again), "deterministic");
            for (int i = 0; i < p.length; i += 2) new PaintOp.Stroke(1, w, h, RED, size, i == 0 ? new int[]{p[0], p[1]} : new int[]{p[i - 2], p[i - 1], p[i], p[i + 1]}).apply(pieces);
            check(c.equals(pieces), "split at samples = whole");
            // every sample is stamped completely, and between samples the square moves by at most one pixel: compare with stamping each step
            Canvas slow = new Canvas(w, h);
            for (int i = 0; i < p.length; i += 2) {
                int x0 = i == 0 ? p[0] : p[i - 2], y0 = i == 0 ? p[1] : p[i - 1], dx = Math.abs(p[i] - x0), dy = -Math.abs(p[i + 1] - y0), e = dx + dy;
                while (true) {
                    for (int a = 0; a < size; a++) for (int b = 0; b < size; b++) { int px = x0 - size / 2 + a, py = y0 - size / 2 + b; if (px >= 0 && py >= 0 && px < w && py < h) slow.set(px, py, RED); }
                    if (x0 == p[i] && y0 == p[i + 1]) break;
                    int e2 = 2 * e;
                    if (e2 >= dy) { e += dy; x0 += x0 < p[i] ? 1 : -1; }
                    if (e2 <= dx) { e += dx; y0 += y0 < p[i + 1] ? 1 : -1; }
                }
            }
            check(c.equals(slow), "leading edges = full stamps");
        }
        // one pixel brush: connected from end to end
        for (int n = 0; n < 200; n++) {
            int[] p = {r.nextInt(64), r.nextInt(64), r.nextInt(64), r.nextInt(64), r.nextInt(64), r.nextInt(64)};
            Canvas c = new Canvas(64, 64); stroke(RED, 1, p).apply(c);
            ArrayDeque<int[]> q = new ArrayDeque<>(); q.add(new int[]{p[0], p[1]}); c.set(p[0], p[1], 0);
            while (!q.isEmpty()) { int[] a = q.poll(); for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) { int u = a[0] + dx, v = a[1] + dy; if (u >= 0 && v >= 0 && u < 64 && v < 64 && c.get(u, v) != 0) { c.set(u, v, 0); q.add(new int[]{u, v}); } } }
            check(c.blank(), "no gap");
        }
        Canvas one = new Canvas(64, 64); stroke(RED, 4, 10, 10).apply(one);
        check(one.get(8, 8) == RED && one.get(11, 11) == RED && one.get(12, 12) == 0 && one.get(7, 8) == 0 && PaintOp.brushMin(10, 4) == 8, "brush placement");
    }

    static void clipping() {
        Canvas c = new Canvas(10, 5);
        Rect r = new PaintOp.Stroke(1, 10, 5, RED, 32, new int[]{0, 0}).apply(c);
        check(r.equals(new Rect(0, 0, 10, 5)), "whole small face " + r);
        new PaintOp.Stroke(1, 10, 5, 0, 1, new int[]{3, 2}).apply(c);
        check(c.get(3, 2) == 0 && c.get(4, 2) == RED, "erase is unpainted, not white");
        check(new PaintOp.Fill(1, 10, 5, BLUE).apply(c).equals(new Rect(0, 0, 10, 5)) && c.get(9, 4) == BLUE, "fill");
    }

    static void pasteRules() {
        Canvas c = new Canvas(8, 8);
        new PaintOp.Fill(1, 8, 8, BLUE).apply(c);
        Rect r = new PaintOp.Paste(1, 8, 8, 6, 6, 3, 3, new int[]{RED, 0, RED, 0, RED, 0, RED, 0, RED}).apply(c);
        check(c.get(6, 6) == RED && c.get(7, 6) == BLUE && c.get(7, 7) == RED && r.equals(new Rect(6, 6, 2, 2)), "paste skips blanks and clips");
        new PaintOp.Region(1, 8, 8, -1, -1, 2, 2, new int[]{RED, RED, RED, 0}).apply(c);
        check(c.get(0, 0) == 0, "region writes blanks");
    }

    static void problems() {
        check(new PaintOp.Stroke(0, 64, 64, RED, 1, new int[]{0, 0}).problem() != null, "no surface");
        check(new PaintOp.Stroke(1, 513, 64, RED, 1, new int[]{0, 0}).problem() != null, "face too large");
        check(new PaintOp.Stroke(1, Integer.MAX_VALUE, Integer.MAX_VALUE, RED, 1, new int[]{0, 0}).problem() != null, "face absurd");
        check(stroke(RED, 0, 0, 0).problem() != null && stroke(RED, 33, 0, 0).problem() != null, "brush");
        check(stroke(0x80FF0000, 1, 0, 0).problem() != null, "half transparent");
        check(stroke(RED, 1, 96, 0).problem() != null && stroke(RED, 1, -33, 0).problem() != null, "far point");
        check(stroke(RED, 1).problem() != null && stroke(RED, 1, 1).problem() != null && stroke(RED, 1, new int[514]).problem() != null, "point count");
        int[] zigzag = new int[512]; for (int i = 0; i < 512; i += 4) { zigzag[i] = 63; zigzag[i + 1] = 63; }
        check(stroke(RED, 32, zigzag).problem() != null, "endless path");
        check(new PaintOp.Paste(1, 64, 64, 0, 0, 65, 1, new int[65]).problem() != null, "wide paste");
        check(new PaintOp.Paste(1, 64, 64, 0, 0, 2, 2, new int[3]).problem() != null, "paste length");
        check(new PaintOp.Paste(1, 64, 64, 64, 0, 1, 1, new int[1]).problem() != null, "paste outside");
    }

    static PaintOp trip(PaintOp op) {
        ByteBuf b = Unpooled.buffer(); PaintCodec.writeOp(b, op);
        int n = b.readableBytes();
        check(n <= new PaintAction.Draw(1, op).bytes(), "size estimate of " + op.getClass().getSimpleName() + " " + n);
        PaintOp o = PaintCodec.readOp(b); check(!b.isReadable(), "all read"); return o;
    }

    static void codec() {
        Random r = new Random(3);
        PaintOp.Stroke s = (PaintOp.Stroke) trip(stroke(RED, 32, 5, 6, 60, 1, -32, 95));
        check(s.argb() == RED && s.size() == 32 && Arrays.equals(s.points(), new int[]{5, 6, 60, 1, -32, 95}), "stroke");
        check(((PaintOp.Stroke) trip(stroke(0, 1, 0, 0))).argb() == 0 && ((PaintOp.Stroke) trip(stroke(BLACK, 1, 0, 0))).argb() == BLACK, "black is not blank");
        check(trip(new PaintOp.Fill(-5, 512, 1, 0)).equals(new PaintOp.Fill(-5, 512, 1, 0)), "fill");
        for (int colours : new int[]{1, 2, 3, 4, 5, 16, 17, 255, 256, 257, 5000}) for (int n : new int[]{1, 7, 100, 4096}) for (int noisy = 0; noisy < 2; noisy++) {
            int[] pal = new int[colours], px = new int[n];
            for (int i = 0; i < colours; i++) pal[i] = i == 1 ? 0 : 0xFF000000 | r.nextInt(1 << 24);
            for (int i = 0; i < n; i++) px[i] = pal[noisy == 1 ? r.nextInt(colours) : i / 50 % colours];
            ByteBuf b = Unpooled.buffer(); PaintCodec.writePixels(b, px);
            check(b.readableBytes() <= PaintCodec.MAX_TILE_BYTES, "tile limit " + b.readableBytes());
            check(Arrays.equals(px, PaintCodec.readPixels(b, n)) && !b.isReadable(), "pixels " + colours + "/" + n);
        }
        // garbage never escapes as anything but an exception, and never allocates past the limits
        for (int i = 0; i < 20000; i++) {
            byte[] junk = new byte[r.nextInt(60)]; r.nextBytes(junk); if (junk.length > 0) junk[0] = (byte) r.nextInt(6);
            try { PaintOp op = PaintCodec.readOp(Unpooled.wrappedBuffer(junk)); if (op.problem() == null) op.apply(new Canvas(op.w(), op.h())); } catch (RuntimeException ok) {}
        }
    }

    static void wholePainting() {
        Random r = new Random(4);
        PaintLedger l = new PaintLedger();
        int[][] faces = {{1, 64, 64}, {2, 512, 512}, {3, 1, 1}, {4, 65, 130}, {5, 200, 3}};
        for (int i = 0; i < 300; i++) { int[] f = faces[r.nextInt(5)]; l.apply(A, i, new PaintOp.Stroke(f[0], f[1], f[2], i % 7 == 0 ? 0 : 0xFF000000 | r.nextInt(1 << 24), 1 + r.nextInt(32), new int[]{r.nextInt(f[1]), r.nextInt(f[2]), r.nextInt(f[1]), r.nextInt(f[2])})); }
        l.apply(A, 999, new PaintOp.Fill(6, 100, 100, 0)); // blank face keeps its size
        Painting back = PaintCodec.decode(PaintCodec.encode(l.painting));
        check(back.faces().equals(l.painting.faces()) && back.revision == l.painting.revision && back.revision == 301, "whole painting");
        check(l.painting.open(2, 64, 64) == null && !l.apply(A, 1000, new PaintOp.Fill(2, 64, 64, RED)), "size is fixed at first use");
        Painting p = new Painting();
        for (int i = 1; i <= 16; i++) check(p.open(i, 512, 512) != null, "within the pixel limit");
        check(p.open(17, 1, 1) == null, "pixel limit");
    }

    static void undoBasics() {
        PaintLedger l = new PaintLedger();
        check(l.undo(A, false).isEmpty(), "nothing to undo");
        List<Painting> states = new ArrayList<>(List.of(l.painting.copy()));
        Random r = new Random(5);
        for (int g = 1; g <= 20; g++) {
            for (int k = 0; k < 4; k++) check(l.apply(A, g, g % 5 == 0 ? new PaintOp.Fill(7, 64, 64, 0xFF000000 | g) : stroke(g % 3 == 0 ? 0 : 0xFF000000 | g, 9, r.nextInt(64), r.nextInt(64), r.nextInt(64), r.nextInt(64))), "applied");
            l.commit(A); states.add(l.painting.copy());
        }
        Canvas follower = states.get(20).get(7).copy();
        int steps = l.undoSteps(A), at = 20;
        check(steps > 15, "one step per gesture " + steps);
        while (l.undoSteps(A) > 0) {
            for (PaintOp op : l.undo(A, false)) { check(op.problem() == null, "undo op valid"); op.apply(follower); }
            check(follower.equals(l.painting.get(7)), "the ops describe the undo exactly");
            do at--; while (at > 0 && states.get(at).get(7).equals(states.get(at + 1).get(7)));
            check(at == 0 ? l.painting.get(7).blank() : l.painting.get(7).equals(states.get(at).get(7)), "undo to " + at);
        }
        check(l.redoSteps(A) == steps, "all can be repeated");
        while (l.redoSteps(A) > 0) l.undo(A, true).forEach(o -> o.apply(follower));
        check(l.painting.get(7).equals(states.get(20).get(7)) && follower.equals(l.painting.get(7)), "redo to the end");
        l.undo(A, false); l.undo(A, false);
        l.apply(A, 99, stroke(RED, 3, 5, 5));
        check(l.redoSteps(A) == 0 && l.undo(A, true).isEmpty(), "a fresh edit clears redo");
        // repainting the same pixels in the same colour is no step and does not break the one before
        PaintLedger m = new PaintLedger();
        m.apply(A, 1, stroke(RED, 5, 9, 9)); m.apply(A, 2, stroke(RED, 5, 9, 9)); m.commit(A);
        check(m.undoSteps(A) == 1, "no empty step"); m.undo(A, false);
        check(m.painting.get(7).blank(), "undone in spite of the repeat");
    }

    static void collaborators() {
        PaintLedger l = new PaintLedger();
        l.apply(A, 1, stroke(RED, 10, 10, 10)); l.apply(B, 1, stroke(BLUE, 4, 10, 10)); l.commit(A); l.commit(B);
        l.undo(A, false);
        Canvas c = l.painting.get(7);
        check(c.get(6, 6) == 0 && c.get(10, 10) == BLUE, "A's undo leaves B's later work");
        l.undo(A, true);
        check(c.get(6, 6) == RED && c.get(10, 10) == BLUE, "A's redo too");
        l.undo(B, false);
        check(c.get(10, 10) == RED, "B gives back what was there");
        // same colour on top is still later work
        PaintLedger m = new PaintLedger();
        m.apply(A, 1, stroke(RED, 10, 10, 10)); m.commit(A); m.apply(B, 1, stroke(RED, 4, 10, 10)); m.commit(B);
        m.undo(A, false);
        check(m.painting.get(7).get(10, 10) == RED && m.painting.get(7).get(6, 6) == 0, "B's red stays");
        // B paints over and takes it back: A's undo works on it again
        PaintLedger n = new PaintLedger();
        n.apply(A, 1, stroke(RED, 10, 10, 10)); n.commit(A); n.apply(B, 1, stroke(BLUE, 4, 10, 10)); n.undo(B, false);
        check(n.painting.get(7).get(10, 10) == RED, "back to A's red"); n.undo(A, false);
        check(n.painting.get(7).blank(), "all undone");
        // B paints into A's running drag
        PaintLedger o = new PaintLedger();
        o.apply(A, 1, stroke(RED, 1, 0, 5, 20, 5)); o.apply(B, 1, stroke(BLUE, 1, 10, 0, 10, 20)); o.commit(B); o.apply(A, 1, stroke(RED, 1, 20, 5, 0, 5));
        o.undo(A, false);
        check(o.painting.get(7).get(10, 5) == BLUE && o.painting.get(7).get(5, 5) == 0, "undo returns to B's blue");
    }

    /** Model: while A undoes, no pixel last written by B may change, and the other way round. */
    static void collaboratorsFuzz() {
        Random r = new Random(6);
        for (int run = 0; run < 60; run++) {
            PaintLedger l = new PaintLedger();
            Canvas follower = new Canvas(64, 64);
            UUID[] last = new UUID[4096];
            int[] g = new int[2];
            for (int i = 0; i < 120; i++) {
                int me = r.nextInt(2); UUID who = me == 0 ? A : B;
                if (r.nextInt(3) > 0) {
                    PaintOp op = stroke(r.nextInt(5) == 0 ? 0 : r.nextBoolean() ? RED : GREEN, 1 + r.nextInt(20), r.nextInt(64), r.nextInt(64), r.nextInt(64), r.nextInt(64));
                    if (r.nextInt(3) > 0) g[me]++;
                    l.apply(who, g[me], op); op.apply(follower);
                    op.raster((y, x0, x1, c) -> { for (int x = x0; x < x1; x++) last[y * 64 + x] = who; });
                } else {
                    int[] before = follower.px.clone();
                    g[me]++;
                    l.undo(who, r.nextInt(3) == 0).forEach(o -> o.apply(follower));
                    for (int k = 0; k < 4096; k++) if (before[k] != follower.px[k]) check(last[k] == who || last[k] == null, "undo touched the other painter's later work");
                    // ownership of the undone pixels goes back in time; the model only knows that it is no longer certain
                    for (int k = 0; k < 4096; k++) if (last[k] == who || before[k] != follower.px[k]) last[k] = null;
                }
                if (l.painting.get(7) != null) check(l.painting.get(7).equals(follower), "follower equals server");
            }
        }
    }

    static int[] noise(Random r, int n) { int[] p = new int[n]; for (int i = 0; i < n; i++) p[i] = 0xFF000000 | r.nextInt(1 << 24); return p; }

    static void budget() {
        Random r = new Random(8);
        PaintLedger l = new PaintLedger();
        for (int g = 1; g <= 80; g++) l.apply(A, g, new PaintOp.Paste(7, 64, 64, 0, 0, 64, 64, noise(r, 4096)));
        l.commit(A);
        check(l.undoSteps(A) == 50, "50 whole noisy faces fit: " + l.undoSteps(A));
        System.out.println("history of 50 noisy 64x64 faces: " + l.historyBytes(A) / 1024 + " KiB");
        PaintLedger s = new PaintLedger();
        for (int g = 1; g <= 50; g++) { int x = r.nextInt(64), y = r.nextInt(64); s.apply(A, g, stroke(0xFF000000 | g, 4, x, y, 63 - x, 63 - y)); }
        s.commit(A);
        System.out.println("history of 50 ordinary drags: " + s.historyBytes(A) / 1024 + " KiB");
        PaintLedger big = new PaintLedger();
        for (int g = 1; g <= 12; g++) for (int t = 0; t < 64; t++) big.apply(A, g, new PaintOp.Paste(7, 512, 512, t % 8 * 64, t / 8 * 64, 64, 64, noise(r, 4096)));
        big.commit(A);
        check(big.historyBytes(A) <= PaintLedger.MAX_BYTES && big.undoSteps(A) >= 1, "byte limit " + big.historyBytes(A) + " with " + big.undoSteps(A));
        Canvas now = big.painting.get(7).copy();
        while (big.forgetOldest(A)) {}
        check(big.historyBytes(A) == 0 && big.undo(A, false).isEmpty() && big.painting.get(7).equals(now), "forgetting never touches the painting");
    }

    static void speed() {
        Random r = new Random(9);
        PaintLedger l = new PaintLedger();
        for (int warm = 0; warm < 3; warm++) {
            long t = System.nanoTime();
            for (int i = 0; i < 2000; i++) { int[] p = new int[14]; for (int k = 0; k < 14; k++) p[k] = r.nextInt(64); l.apply(A, i / 20, stroke(0xFF000000 | i, 8, p)); }
            if (warm == 2) System.out.println("server cost per tick of dragging: " + (System.nanoTime() - t) / 2000 / 1000.0 + " us");
        }
        PaintLedger big = new PaintLedger();
        for (int i = 0; i < 40; i++) { long t = System.nanoTime(); big.apply(A, i, new PaintOp.Fill(7, 512, 512, 0xFF000000 | i)); if (i == 39) System.out.println("largest fill 512x512: " + (System.nanoTime() - t) / 1000 + " us"); }
        long t = System.nanoTime(); byte[] z = PaintCodec.encode(l.painting);
        System.out.println("encode one busy 64x64 face: " + (System.nanoTime() - t) / 1000 + " us, " + z.length + " bytes");
    }
}
