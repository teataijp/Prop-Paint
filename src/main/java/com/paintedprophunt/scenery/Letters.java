package com.paintedprophunt.scenery;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;

import java.util.ArrayList;
import java.util.List;

/**
 * Solid letters. Seen from the front: the letter itself, raised on a plate that follows it as a rim in the outline colour. Without an outline just
 * the letter with darker sides. Text space: x right, y up, z towards the reader, in blocks, the middle of the text at the origin.
 */
public final class Letters {
    /** Same layout as a mesh group plus one ARGB colour per quad. */
    public record Solid(float[] vertices, int[] colours, float width, float height) { public int quads() { return colours.length; } }

    private static final float RIM = .13f, SIDE = .72f, GAP = 1.55f;
    private final FloatArrayList v = new FloatArrayList();
    private final IntArrayList c = new IntArrayList();
    private Letters() {}

    /** The reader stands at +z, so x runs to their right. size = height of a capital letter, lines are separated by \n. */
    public static Solid build(TrueType font, String text, float size, float depth, int colour, int outline) {
        Letters o = new Letters(); String[] lines = text.split("\n"); float s = size / font.cap, rim = (outline >>> 24) == 0 ? 0 : RIM * size, widest = 0, y = size * GAP * (lines.length - 1) / 2 - size / 2;
        for (String line : lines) {
            int[] cs = line.codePoints().toArray(); float w = 0; List<TrueType.Glyph> gs = new ArrayList<>();
            for (int k : cs) { TrueType.Glyph g = font.glyph(k); gs.add(g); w += g.width() * s; }
            // the last letter's own gap to a next one is not part of the width; a rim needs a little more air between letters
            float air = rim * .9f, x = -(w + air * (cs.length - 1) - (gs.isEmpty() ? 0 : gap(gs.getLast(), s))) / 2; widest = Math.max(widest, -2 * x);
            for (TrueType.Glyph g : gs) { o.letter(g, font.cap, s, x, y, depth, rim, colour, outline); x += g.width() * s + air; }
            y -= size * GAP;
        }
        return new Solid(o.v.toFloatArray(), o.c.toIntArray(), widest + 2 * rim, size * (1 + GAP * (lines.length - 1)) + 2 * rim);
    }
    private static float gap(TrueType.Glyph g, float s) { float r = 0; for (float[] k : g.contours()) for (int i = 0; i < k.length; i += 2) r = Math.max(r, k[i]); return r == 0 ? 0 : (g.width() - r) * s; }

    private void letter(TrueType.Glyph g, float cap, float s, float x, float y, float depth, float rim, int colour, int outline) {
        float back = -depth / 2, front = depth / 2, step = rim > 0 ? front - Math.min(depth * .35f, rim * .8f) : back; List<float[]> all = new ArrayList<>();
        for (float[] full : g.contours()) { float[] k = simple(full, cap * .009f), p = new float[k.length]; for (int i = 0; i < k.length; i += 2) { p[i] = x + k[i] * s; p[i + 1] = y + k[i + 1] * s; } all.add(p); }
        // outer edges run against the clock, holes with it, seen from the front
        float turn = 0; for (float[] p : all) { float a = area(p); if (Math.abs(a) > Math.abs(turn)) turn = a; }
        if (turn < 0) all.replaceAll(Letters::reversed);
        List<float[]> faces = triangles(all);
        int side = dark(colour), plate = rim > 0 ? outline : colour;
        for (float[] t : faces) { flat(t, front, true, colour); flat(t, back, false, rim > 0 ? outline : side); }
        for (float[] p : all) {
            wall(p, step, front, side);
            if (rim <= 0) continue;
            float[] q = grown(p, rim);
            for (int i = 0, n = p.length; i < n; i += 2) { int j = (i + 2) % n; band(p, q, i, j, step, true, plate); band(p, q, i, j, back, false, plate); }
            wall(q, back, step, dark(outline));
        }
    }

    /** Fewer points on the round parts, never farther than this from the original line. */
    static float[] simple(float[] p, float tolerance) {
        int n = p.length / 2, a = 0, b = 0; for (int i = 1; i < n; i++) if (p[i * 2] + p[i * 2 + 1] < p[a * 2] + p[a * 2 + 1]) a = i;
        for (int i = 0; i < n; i++) if (Math.hypot(p[i * 2] - p[a * 2], p[i * 2 + 1] - p[a * 2 + 1]) > Math.hypot(p[b * 2] - p[a * 2], p[b * 2 + 1] - p[a * 2 + 1])) b = i;
        boolean[] keep = new boolean[n]; keep[a] = keep[b] = true; thin(p, a, b, tolerance, keep); thin(p, b, a, tolerance, keep);
        FloatArrayList r = new FloatArrayList(); for (int i = 0; i < n; i++) if (keep[i]) { r.add(p[i * 2]); r.add(p[i * 2 + 1]); }
        return r.size() < 6 ? p : r.toFloatArray();
    }
    private static void thin(float[] p, int a, int b, float tolerance, boolean[] keep) {
        int n = keep.length, far = -1; double most = tolerance, l = Math.max(1e-9, Math.hypot(p[b * 2] - p[a * 2], p[b * 2 + 1] - p[a * 2 + 1]));
        for (int i = (a + 1) % n; i != b; i = (i + 1) % n) { double d = Math.abs(cross(p[a * 2], p[a * 2 + 1], p[b * 2], p[b * 2 + 1], p[i * 2], p[i * 2 + 1])) / l; if (d > most) { most = d; far = i; } }
        if (far >= 0) { keep[far] = true; thin(p, a, far, tolerance, keep); thin(p, far, b, tolerance, keep); }
    }

    private static int dark(int c) { return c & 0xFF000000 | (int) ((c >> 16 & 255) * SIDE) << 16 | (int) ((c >> 8 & 255) * SIDE) << 8 | (int) ((c & 255) * SIDE); }
    static float area(float[] p) { float a = 0; for (int i = 0, j = p.length - 2; i < p.length; j = i, i += 2) a += p[j] * p[i + 1] - p[i] * p[j + 1]; return a / 2; }
    private static float[] reversed(float[] p) { float[] r = new float[p.length]; for (int i = 0; i < p.length; i += 2) { r[i] = p[p.length - 2 - i]; r[i + 1] = p[p.length - 1 - i]; } return r; }

    /** Every point moved outwards (to the right of the direction of travel) by d, corners kept sharp up to twice that. */
    private static float[] grown(float[] p, float d) {
        int n = p.length; float[] r = new float[n];
        for (int i = 0; i < n; i += 2) {
            int a = (i + n - 2) % n, b = (i + 2) % n; double ax = p[i] - p[a], ay = p[i + 1] - p[a + 1], bx = p[b] - p[i], by = p[b + 1] - p[i + 1], al = Math.max(1e-9, Math.hypot(ax, ay)), bl = Math.max(1e-9, Math.hypot(bx, by));
            double nx = ay / al + by / bl, ny = -ax / al - bx / bl, l = Math.hypot(nx, ny); if (l < 1e-6) { nx = ay / al; ny = -ax / al; l = 1; }
            double k = Math.min(2, 2 / Math.max(.2, l)); r[i] = (float) (p[i] + nx / l * d * k); r[i + 1] = (float) (p[i + 1] + ny / l * d * k);
        }
        return r;
    }

    private void vertex(float x, float y, float z, float nx, float ny, float nz) { v.add(x); v.add(y); v.add(z); v.add(.5f); v.add(.5f); v.add(nx); v.add(ny); v.add(nz); }
    private void flat(float[] t, float z, boolean front, int colour) {
        for (int i = 0; i < 4; i++) { int k = Math.min(i, 2), q = front ? k : 2 - k; vertex(t[q * 2], t[q * 2 + 1], z, 0, 0, front ? 1 : -1); }
        c.add(colour);
    }
    private void band(float[] p, float[] q, int i, int j, float z, boolean front, int colour) {
        float n = front ? 1 : -1; int a = front ? i : j, b = front ? j : i;
        vertex(q[a], q[a + 1], z, 0, 0, n); vertex(q[b], q[b + 1], z, 0, 0, n); vertex(p[b], p[b + 1], z, 0, 0, n); vertex(p[a], p[a + 1], z, 0, 0, n); c.add(colour);
    }
    private void wall(float[] p, float from, float to, int colour) {
        for (int i = 0, n = p.length; i < n; i += 2) {
            int j = (i + 2) % n; float dx = p[j] - p[i], dy = p[j + 1] - p[i + 1], l = (float) Math.hypot(dx, dy); if (l < 1e-7) continue;
            float nx = dy / l, ny = -dx / l; vertex(p[i], p[i + 1], from, nx, ny, 0); vertex(p[j], p[j + 1], from, nx, ny, 0); vertex(p[j], p[j + 1], to, nx, ny, 0); vertex(p[i], p[i + 1], to, nx, ny, 0); c.add(colour);
        }
    }

    // ---- polygons with holes into triangles, against the clock

    static List<float[]> triangles(List<float[]> contours) {
        List<float[]> out = new ArrayList<>(), holes = new ArrayList<>();
        for (float[] p : contours) if (area(p) < 0) holes.add(p);
        for (float[] p : contours) if (area(p) > 0) {
            List<float[]> mine = new ArrayList<>(); for (float[] h : holes) if (inside(p, h[0], h[1])) mine.add(h);
            mine.sort((a, b) -> Float.compare(right(b), right(a)));
            float[] whole = p; for (float[] h : mine) whole = bridge(whole, h);
            clip(whole, out);
        }
        return out;
    }
    private static float right(float[] p) { float r = -9e9f; for (int i = 0; i < p.length; i += 2) r = Math.max(r, p[i]); return r; }
    private static boolean inside(float[] p, float x, float y) {
        boolean in = false; for (int i = 0, j = p.length - 2; i < p.length; j = i, i += 2) if (p[i + 1] > y != p[j + 1] > y && x < (p[j] - p[i]) * (y - p[i + 1]) / (p[j + 1] - p[i + 1]) + p[i]) in = !in;
        return in;
    }

    /** Cuts the hole open towards the nearest corner of the outline it can see. */
    private static float[] bridge(float[] p, float[] h) {
        int s = 0; for (int i = 0; i < h.length; i += 2) if (h[i] > h[s]) s = i;
        int best = -1; double dist = 9e9;
        for (int i = 0; i < p.length; i += 2) { double d = Math.hypot(p[i] - h[s], p[i + 1] - h[s + 1]); if (d < dist && sees(p, i, h[s], h[s + 1]) && sees(h, s, p[i], p[i + 1])) { dist = d; best = i; } }
        if (best < 0) return p;
        FloatArrayList r = new FloatArrayList();
        for (int i = 0; i <= best; i += 2) { r.add(p[i]); r.add(p[i + 1]); }
        for (int i = 0; i <= h.length; i += 2) { int k = (s + i) % h.length; r.add(h[k]); r.add(h[k + 1]); }
        for (int i = best; i < p.length; i += 2) { r.add(p[i]); r.add(p[i + 1]); }
        return r.toFloatArray();
    }
    /** The line from corner i to a point crosses no edge that does not touch the corner. */
    private static boolean sees(float[] p, int i, float x, float y) {
        for (int a = 0, b = p.length - 2; a < p.length; b = a, a += 2) {
            if (p[a] == p[i] && p[a + 1] == p[i + 1] || p[b] == p[i] && p[b + 1] == p[i + 1]) continue;
            double d1 = cross(p[a], p[a + 1], p[b], p[b + 1], p[i], p[i + 1]), d2 = cross(p[a], p[a + 1], p[b], p[b + 1], x, y), d3 = cross(p[i], p[i + 1], x, y, p[a], p[a + 1]), d4 = cross(p[i], p[i + 1], x, y, p[b], p[b + 1]);
            if (d1 > 0 != d2 > 0 && d3 > 0 != d4 > 0) return false;
        }
        return true;
    }
    private static double cross(double ax, double ay, double bx, double by, double px, double py) { return (bx - ax) * (py - ay) - (by - ay) * (px - ax); }

    private static void clip(float[] p, List<float[]> out) {
        int n = p.length / 2; int[] next = new int[n], prev = new int[n]; for (int i = 0; i < n; i++) { next[i] = (i + 1) % n; prev[i] = (i + n - 1) % n; }
        int i = 0, left = n, idle = 0; double slack = 1e-9;
        while (left > 2) {
            int a = prev[i], b = next[i]; double turn = cross(p[a * 2], p[a * 2 + 1], p[i * 2], p[i * 2 + 1], p[b * 2], p[b * 2 + 1]); boolean flat = Math.abs(turn) < 1e-10, ear = flat || turn > 0;
            if (ear && !flat) for (int k = next[b]; k != a && ear; k = next[k]) {
                double x = p[k * 2], y = p[k * 2 + 1];
                if (same(p, k, a) || same(p, k, i) || same(p, k, b)) continue;
                ear = !(cross(p[a * 2], p[a * 2 + 1], p[i * 2], p[i * 2 + 1], x, y) >= -slack && cross(p[i * 2], p[i * 2 + 1], p[b * 2], p[b * 2 + 1], x, y) >= -slack && cross(p[b * 2], p[b * 2 + 1], p[a * 2], p[a * 2 + 1], x, y) >= -slack);
            }
            if (ear || idle > left * 2) {
                if (!flat && turn > 0) out.add(new float[]{p[a * 2], p[a * 2 + 1], p[i * 2], p[i * 2 + 1], p[b * 2], p[b * 2 + 1]});
                next[a] = b; prev[b] = a; left--; idle = 0; i = b;
            } else { i = b; idle++; }
        }
    }
    private static boolean same(float[] p, int a, int b) { return p[a * 2] == p[b * 2] && p[a * 2 + 1] == p[b * 2 + 1]; }
}
