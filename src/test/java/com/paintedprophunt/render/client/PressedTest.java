package com.paintedprophunt.render.client;

import com.paintedprophunt.api.Press;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

import java.util.Random;

/** Flattened geometry as it is drawn, and the board of a painting. */
public final class PressedTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    public static void main(String[] args) {
        hem(); covered();
        Random r = new Random(4);
        for (Direction f : Direction.Plane.HORIZONTAL) for (int round = 0; round < 200; round++) {
            Shape.Pose p = new Shape.Pose(); int n = 1 + r.nextInt(40); p.size(n); float[] before = new float[n * 12];
            for (int i = 0; i < n; i++) {
                for (int k = 0; k < 4; k++) p.set(i, k, r.nextFloat() * 4 - 2, r.nextFloat() * 3, r.nextFloat() * 4 - 2);
                Vector3f v = new Vector3f(r.nextFloat() - .5f, r.nextFloat() - .5f, r.nextFloat() - .5f).normalize(); p.normal(i, v.x, v.y, v.z);
            }
            System.arraycopy(p.p, 0, before, 0, n * 12); float[] normals = p.n.clone();
            Pressed.flatten(p, f);
            int fx = f.getStepX(), fz = f.getStepZ();
            for (int i = 0; i < n * 12; i += 3) {
                float d = p.p[i] * fx + p.p[i + 2] * fz;
                check(d > Press.LOW - 1e-6 && d < Press.HIGH + 1e-6, "less than a pixel: " + d * 16);
                check(before[i + 1] == p.p[i + 1] && Math.abs(before[i] * fz + before[i + 2] * fx - p.p[i] * fz - p.p[i + 2] * fx) < 1e-6, "the silhouette stays");
                int j = r.nextInt(n * 4) * 3; float a = before[i] * fx + before[i + 2] * fz, b = before[j] * fx + before[j + 2] * fz, e = p.p[j] * fx + p.p[j + 2] * fz;
                check(a - b < 1e-3 || d > e, "order is kept");
            }
            for (int i = 0; i < n * 3; i += 3) {
                float a = normals[i] * fx + normals[i + 2] * fz, b = p.n[i] * fx + p.n[i + 2] * fz;
                check(Math.abs(p.n[i] * p.n[i] + p.n[i + 1] * p.n[i + 1] + p.n[i + 2] * p.n[i + 2] - 1) < 1e-4 && a * b >= 0 && Math.abs(b) >= Math.abs(a) - 1e-5, "normals turn towards the room");
            }
        }
        // cutting loses nothing
        for (int round = 0; round < 500; round++) {
            double[] q = new double[16 * 5]; double cx = r.nextDouble(), cy = r.nextDouble(), t = r.nextDouble() * 6;
            for (int k = 0; k < 4; k++) { q[k * 5] = cx + Math.cos(t + k * Math.PI / 2); q[k * 5 + 1] = cy + Math.sin(t + k * Math.PI / 2); q[k * 5 + 3] = q[k * 5] * 2; q[k * 5 + 4] = 1 - q[k * 5 + 1]; }
            double[] o = q.clone(); double a = r.nextInt(3) - 1, b = a == 0 ? 1 : r.nextInt(3) - 1, e = r.nextDouble() * 2 - 1; int m = Pressed.cut(q, 4, a, b, e), n = Pressed.cut(o, 4, -a, -b, -e);
            check(Math.abs(area(q, m) + area(o, n) - 2) < 1e-6, "area " + area(q, m) + " + " + area(o, n));
            for (int k = 0; k < m; k++) check(Math.abs(q[k * 5 + 3] - q[k * 5] * 2) < 1e-9 && Math.abs(q[k * 5 + 4] - 1 + q[k * 5 + 1]) < 1e-9 && a * q[k * 5] + b * q[k * 5 + 1] > e - 1e-6, "texture goes along");
        }
        for (int[] s : new int[][]{{1, 1}, {2, 1}, {4, 3}, {4, 4}}) {
            PictureForm p = new PictureForm(s[0], s[1]);
            check(p.shape.faces.size() == 6 && p.shape.collisions() == 0 && p.shape.faces.getFirst().w == s[0] * 64 && p.shape.faces.getFirst().h == s[1] * 64, "front of 64 pixels a block");
            for (var f : p.shape.mesh().surfaces) {
                Vector3f right = new Vector3f(f.d()).sub(f.a()), down = new Vector3f(f.b()).sub(f.a()); Vector3f out = new Vector3f(down).cross(right).normalize(), mid = new Vector3f(f.a()).add(f.c()).mul(.5f).sub(0, s[1] / 2f, 0);
                check(out.dot(f.normal()) > .999f && mid.dot(out) > 0, f.name() + " looks outwards");
                check(Math.abs(right.length() * 64 - f.w()) < .01 && Math.abs(down.length() * 64 - f.h()) < .01, f.name() + " has square pixels");
            }
        }
    }
    /** Unpainted sides carry the front around the edge, painted ones win, and strokes along the edge are followed. */
    static void hem() {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            PictureForm f = new PictureForm(1, 1); Shape.Pose p = new Shape.Pose(); Form.Motion m = new Form.Motion(); m.yaw = side.toYRot(); f.pose(p, m);
            float[] n = p.n.clone(); Pressed.flatten(p, side); Hem h = Hem.of(f.shape, n, p, side);
            var art = new com.paintedprophunt.core.paint.Painting(); int[] px = new int[4096]; for (int i = 0; i < 4096; i++) px[i] = 0xFF000000 | i; px[5 * 64] = 0;
            art.faces().put(f.shape.faces.getFirst().id, new com.paintedprophunt.core.paint.Canvas(64, 64, px));
            for (int i = 0; i < 64; i++) for (int d = 0; d < 4; d++) {
                check(h.colour(f.shape, art, 2, i * 4 + d) == (i == 5 ? -1 : i * 64), "left side, row " + i + ": " + h.colour(f.shape, art, 2, i * 4 + d)); check(h.colour(f.shape, art, 3, i * 4 + d) == i * 64 + 63, "right side");
                check(h.colour(f.shape, art, 4, d * 64 + i) == i, "top"); check(h.colour(f.shape, art, 5, d * 64 + i) == 63 * 64 + 63 - i, "bottom, seen from below it runs the other way");
            }
            check(h.colour(f.shape, art, 0, 70) == -1 && h.colour(f.shape, null, 2, 0) == -1, "a front is only itself, a blank body is white");
            java.util.BitSet s = new java.util.BitSet(); h.follow(0, new int[]{10, 10, 20, 20}, s); check(s.isEmpty(), "the middle touches no side"); h.follow(0, new int[]{0, 30, 4, 34}, s); check(s.cardinality() == 1 && s.get(2), "the left edge its side");
        }
    }

    /** The hind legs and the udder of a cow from the side, x and y in pixels: the far leg stands behind the udder, whose faces have two sides. What is seen there is the udder. */
    static void covered() {
        for (boolean udderFirst : new boolean[]{true, false}) {
            Shape s = new Shape(1); Shape.Pose p = new Shape.Pose(); p.size(8);
            if (udderFirst) udder(s, p);
            for (float z : new float[]{.1f, .6334f}) { String leg = z < .2f ? "far" : "near"; face(s, p, leg + " side", 4, 12, false, -1, 0, 31, 24, z, 31, 12, z, 31, 24, z + .2666f); face(s, p, leg + " front", 4, 12, false, 0, 1, 31, 24, z + .2666f, 31, 12, z + .2666f, 35, 24, z + .2666f); }
            if (!udderFirst) udder(s, p);
            Hem h = Hem.of(s, p.n.clone(), p, Direction.SOUTH); var art = new com.paintedprophunt.core.paint.Painting();
            for (String seen : new String[]{"udder front", "near front"}) { Shape.Face f = s.faces.get(s.byName.get(seen)); int[] px = new int[f.w * f.h]; for (int i = 0; i < px.length; i++) px[i] = 0xFF000000 | (seen.startsWith("u") ? 0x100 : 0x200) + i; art.faces().put(f.id, new com.paintedprophunt.core.paint.Canvas(f.w, f.h, px)); }
            for (int y = 0; y < 12; y++) for (int x = 0; x < 4; x++) {
                int far = h.colour(s, art, s.byName.get("far side"), y * 4 + x), near = h.colour(s, art, s.byName.get("near side"), y * 4 + x);
                check(near == 0x200 + y * 4, "the near leg carries its own front, row " + y + ": " + near); check(far == 0x200 + y * 4, "the far leg lies behind the near one, row " + y + ": " + far);
            }
            for (int x = 0; x < 6; x++) check(h.colour(s, art, s.byName.get("udder back"), x) == (x == 0 || x == 5 ? 0x105 - x : 0x200 + 4 - x), "the back of the udder, drawn as well, is what stands before it, column " + x + ": " + Integer.toHexString(h.colour(s, art, s.byName.get("udder back"), x)));
            // a plane with two sides and nothing before it is a front itself, also with its back to the room
            Shape one = new Shape(1); Shape.Pose q = new Shape.Pose(); q.size(8); face(one, q, "plane", 4, 4, true, 0, -1, 4, 4, .5f, 4, 0, .5f, 0, 4, .5f); face(one, q, "rim", 4, 4, false, 1, 0, 4, 4, .5f, 4, 0, .5f, 4, 4, .3f);
            var red = new com.paintedprophunt.core.paint.Painting(); int[] all = new int[16]; java.util.Arrays.fill(all, 0xFFFF0000); red.faces().put(one.faces.getFirst().id, new com.paintedprophunt.core.paint.Canvas(4, 4, all)); Hem k = Hem.of(one, q.n.clone(), q, Direction.SOUTH);
            check(k.colour(one, red, 0, 5) == -1 && k.colour(one, red, 1, 5) == 0xFF0000, "a plane keeps its own paint and gives it to what touches it");
            // without the near leg the udder covers its first row, below it is its own, blank
            p.on.clear(s.byName.get("near side")); p.on.clear(s.byName.get("near front")); h = Hem.of(s, p.n.clone(), p, Direction.SOUTH);
            for (int y = 0; y < 12; y++) check(y == 0 ? (h.colour(s, art, s.byName.get("far side"), 0) & ~1) == 0x100 : h.colour(s, art, s.byName.get("far side"), y * 4) == -1, "row " + y + " of the far leg: " + h.colour(s, art, s.byName.get("far side"), y * 4));
        }
    }
    private static void udder(Shape s, Shape.Pose p) { face(s, p, "udder back", 6, 1, true, 0, -1, 36, 24, .3666f, 36, 23, .3666f, 30, 24, .3666f); face(s, p, "udder front", 6, 1, true, 0, 1, 30, 24, .6334f, 30, 23, .6334f, 36, 24, .6334f); }
    /** Corners a, b, d in pixels. */
    private static void face(Shape s, Shape.Pose p, String name, int w, int h, boolean both, float nx, float nz, float... c) {
        Shape.Face f = new Shape.Face(name, w, h, Shape.ENTITY); f.twoSided = both; int i = s.add(f); float[] q = c.clone(); for (int k = 0; k < 9; k++) q[k] /= 16;
        p.set(i, 0, q[0], q[1], q[2]); p.set(i, 1, q[3], q[4], q[5]); p.set(i, 3, q[6], q[7], q[8]); p.set(i, 2, q[3] + q[6] - q[0], q[4] + q[7] - q[1], q[5] + q[8] - q[2]); p.normal(i, nx, 0, nz);
    }

    private static double area(double[] q, int n) { double s = 0; for (int i = 0; i < n; i++) { int j = (i + 1) % n * 5; s += q[i * 5] * q[j + 1] - q[j] * q[i * 5 + 1]; } return Math.abs(s) / 2; }
}
