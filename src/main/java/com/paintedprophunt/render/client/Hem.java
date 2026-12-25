package com.paintedprophunt.render.client;

import com.paintedprophunt.core.paint.Canvas;
import com.paintedprophunt.core.paint.Painting;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/**
 * The thin sides of a body in a picture carry the front around the edge: a side pixel nobody has painted shows the nearest pixel of the front it belongs
 * to, or of the part that stands before it. Only which pixel that is stands here, so it follows every stroke; it depends on the form and the side it shows, not on its place in the picture.
 */
final class Hem {
    /** A side face, the front face some of its pixels look at, and the part of that front they look at. */
    private record Seam(int side, int front, int x0, int y0, int x1, int y1) {}
    /** Per side face and pixel: front face * SPAN + its pixel, or -1. Null for all other faces. */
    private final int[][] from; private final List<Seam> seams = new ArrayList<>();
    private static final int SPAN = Canvas.MAX_SIDE * Canvas.MAX_SIDE;
    /** Faces that turn less than this towards the room (before pressing) are sides. */
    static final float SIDE = .35f;

    /** p: the pose before it is pressed; flat: the same afterwards. */
    static Hem of(Shape s, float[] normals, Shape.Pose flat, Direction facing) {
        BitSet sides = new BitSet(), fronts = new BitSet(), backs = new BitSet(); int fx = facing.getStepX(), fz = facing.getStepZ();
        for (int f = flat.on.nextSetBit(0); f >= 0; f = flat.on.nextSetBit(f + 1)) {
            float out = normals[f * 3] * fx + normals[f * 3 + 2] * fz; if (s.faces.get(f).twoSided && out < 0) { out = -out; if (out >= SIDE) backs.set(f); }
            if (out >= SIDE) fronts.set(f); else if (out > -1e-3f) sides.set(f);
        }
        sides.or(backs);
        return sides.isEmpty() || fronts.isEmpty() ? null : new Hem(s, flat.p, sides, fronts, backs, facing);
    }

    private Hem(Shape s, float[] p, BitSet sides, BitSet fronts, BitSet backs, Direction facing) {
        from = new int[s.faces.size()][]; Direction r = facing.getCounterClockWise();
        int rx = r.getStepX(), rz = r.getStepZ(), fx = facing.getStepX(), fz = facing.getStepZ(), n = 0;
        // every front as a parallelogram: corner a, along the canvas' width, along its height, each as right, up, out
        double[][] q = new double[fronts.cardinality()][]; int[] id = new int[q.length];
        for (int f = fronts.nextSetBit(0); f >= 0; f = fronts.nextSetBit(f + 1)) { id[n] = f; q[n++] = plane(p, f, rx, rz, fx, fz); }
        for (int f = sides.nextSetBit(0); f >= 0; f = sides.nextSetBit(f + 1)) {
            Shape.Face face = s.faces.get(f); double[] a = plane(p, f, rx, rz, fx, fz); int[] map = from[f] = new int[face.w * face.h]; int[][] used = new int[n][]; boolean back = backs.get(f);
            // The front it is joined to ends where the side begins, at the side's edge nearest to the room.
            double edge = a[2] + Math.max(0, a[5]) + Math.max(0, a[8]);
            for (int y = 0; y < face.h; y++) for (int x = 0; x < face.w; x++) {
                double u = (x + .5) / face.w, v = (y + .5) / face.h, px = a[0] + a[3] * u + a[6] * v, py = a[1] + a[4] * u + a[7] * v, best = 9e9, top = -9e9; int hit = -1, hu = 0, hv = 0;
                // One way along a side leads straight into the picture and changes nothing.
                if (x > 0 && Math.abs(a[3]) + Math.abs(a[4]) < 1e-9) { map[y * face.w + x] = map[y * face.w + x - 1]; continue; }
                if (y > 0 && Math.abs(a[6]) + Math.abs(a[7]) < 1e-9) { map[y * face.w + x] = map[(y - 1) * face.w + x]; continue; }
                for (int i = 0; i < n; i++) {
                    double[] b = q[i]; double wx = px - b[0], wy = py - b[1], uu = b[3] * b[3] + b[4] * b[4], vv = b[6] * b[6] + b[7] * b[7], uv = b[3] * b[6] + b[4] * b[7], wu = wx * b[3] + wy * b[4], wv = wx * b[6] + wy * b[7], det = uu * vv - uv * uv;
                    if (det < 1e-12) continue;
                    double g = Math.clamp((wu * vv - wv * uv) / det, 0, 1), h = Math.clamp((wv * uu - wu * uv) / det, 0, 1), dx = wx - b[3] * g - b[6] * h, dy = wy - b[4] * g - b[7] * h, dz = b[2] + b[5] * g + b[8] * h - edge, cost = dx * dx + dy * dy + dz * dz;
                    // Paint is less than a pixel deep, so the sides of a part behind another one shine through its edge: there the part in front is what
                    // is seen, and the hidden one may be blank because nobody can paint it. Its own front is the same case, with nothing between.
                    // The back of a part with two sides is drawn too and is blank for the same reason; a single plane has nothing before it and stays a front.
                    Shape.Face o = s.faces.get(id[i]); int ox = Math.min(o.w - 1, (int) (g * o.w)), oy = Math.min(o.h - 1, (int) (h * o.h));
                    boolean covers = dx * dx + dy * dy < 1e-10 && dz > (back ? 1e-5 : -1e-5) && (o.opaque() || o.mask.get(oy * o.w + ox));
                    if (back && !covers) continue;
                    if (covers ? dz <= top + 1e-7 : top > -1 || cost >= best - 1e-12) continue;
                    int[] at = opaque(o, ox, oy);
                    if (at == null) continue;
                    if (covers) top = dz; best = cost; hit = i; hu = at[0]; hv = at[1];
                }
                map[y * face.w + x] = hit < 0 ? -1 : id[hit] * SPAN + hv * s.faces.get(id[hit]).w + hu;
                if (hit < 0) continue;
                int[] b = used[hit];
                if (b == null) used[hit] = new int[]{hu, hv, hu + 1, hv + 1}; else { b[0] = Math.min(b[0], hu); b[1] = Math.min(b[1], hv); b[2] = Math.max(b[2], hu + 1); b[3] = Math.max(b[3], hv + 1); }
            }
            for (int i = 0; i < n; i++) if (used[i] != null) seams.add(new Seam(f, id[i], used[i][0], used[i][1], used[i][2], used[i][3]));
        }
    }

    private static double[] plane(float[] p, int f, int rx, int rz, int fx, int fz) {
        double[] o = new double[9]; int k = f * 12;
        for (int c = 0; c < 3; c++) {
            int i = k + (c == 0 ? 0 : c == 1 ? 9 : 3); // a, d, b
            o[c * 3] = p[i] * rx + p[i + 2] * rz; o[c * 3 + 1] = p[i + 1]; o[c * 3 + 2] = p[i] * fx + p[i + 2] * fz;
            if (c > 0) for (int j = 0; j < 3; j++) o[c * 3 + j] -= o[j];
        }
        return o;
    }

    /** This pixel, or the next one on the way to the middle of the face that is no hole. */
    private static int[] opaque(Shape.Face f, int x, int y) {
        if (f.opaque() || f.mask.get(y * f.w + x)) return new int[]{x, y};
        int steps = Math.max(f.w, f.h) / 2;
        for (int i = 1; i <= steps; i++) { int a = x + (f.w / 2 - x) * i / steps, b = y + (f.h / 2 - y) * i / steps; if (f.mask.get(b * f.w + a)) return new int[]{a, b}; }
        return null;
    }

    /** What an unpainted pixel of this face shows instead of white, 0xRRGGBB, or -1: nothing special. */
    int colour(Shape s, Painting p, int face, int pixel) {
        int[] map = face < from.length ? from[face] : null;
        if (map == null || map[pixel] < 0 || p == null) return -1;
        Shape.Face f = s.faces.get(map[pixel] / SPAN); Canvas c = p.get(f.id); int v = c == null || c.w != f.w || c.h != f.h ? 0 : c.px[map[pixel] % SPAN];
        return v == 0 ? -1 : v & 0xFFFFFF;
    }

    /** Side faces that change with this rectangle of a front. */
    void follow(int front, int[] r, BitSet out) { for (Seam m : seams) if (m.front == front && r[0] < m.x1 && m.x0 < r[2] && r[1] < m.y1 && m.y0 < r[3]) out.set(m.side); }
}
