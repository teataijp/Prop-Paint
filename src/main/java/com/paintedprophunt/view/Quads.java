package com.paintedprophunt.view;

import com.paintedprophunt.client.FormMesh;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/** Flat, allocation-free form of textured quads for rays. A quad stops sight where its texture is opaque and only from the side it is drawn on. */
public final class Quads {
    /** A block that fills its cell. Rays treat it without looking at quads. */
    public static final Quads FULL = new Quads(List.of(), 0, 0, 0, 0);

    final int n;
    /** Per quad: corner a, edges a-d (u) and a-b (v), normal, plane distance, and the two vectors that turn a point on the plane into u and v. */
    final double[] a, u, v, normal, plane, du, dv;
    final int[] id, w, h;
    final BitSet[] mask;
    final boolean[] two;
    /** Side of the cell (Direction order) the quad lies flush with, or -1. Only meaningful for quads in cell coordinates. */
    final byte[] side;
    final double[] box = {9e9, 9e9, 9e9, -9e9, -9e9, -9e9};
    /** The block shifts its model by a position dependent offset. */
    public boolean shifted;

    private Quads(List<FormMesh.Surface> s, float yaw, double x, double y, double z) {
        n = s.size();
        a = new double[n * 3]; u = new double[n * 3]; v = new double[n * 3]; normal = new double[n * 3]; plane = new double[n]; du = new double[n * 3]; dv = new double[n * 3];
        id = new int[n]; w = new int[n]; h = new int[n]; mask = new BitSet[n]; two = new boolean[n]; side = new byte[n];
        double cos = Math.cos(Math.toRadians(yaw)), sin = Math.sin(Math.toRadians(yaw));
        for (int i = 0, k = 0; i < n; i++, k += 3) {
            FormMesh.Surface f = s.get(i);
            turn(f.a(), cos, sin, a, k); turn(f.d(), cos, sin, u, k); turn(f.b(), cos, sin, v, k); turn(f.normal(), cos, sin, normal, k);
            for (int j = 0; j < 3; j++) { u[k + j] -= a[k + j]; v[k + j] -= a[k + j]; }
            a[k] += x; a[k + 1] += y; a[k + 2] += z;
            double uu = dot(u, k, u, k), vv = dot(v, k, v, k), uv = dot(u, k, v, k), det = uu * vv - uv * uv, r = det < 1e-14 ? 0 : 1 / det;
            for (int j = 0; j < 3; j++) { du[k + j] = (vv * u[k + j] - uv * v[k + j]) * r; dv[k + j] = (uu * v[k + j] - uv * u[k + j]) * r; }
            plane[i] = dot(normal, k, a, k);
            id[i] = f.id(); w[i] = f.w(); h[i] = f.h(); mask[i] = f.mask(); two[i] = f.twoSided() || det < 1e-14;
            for (int c = 0; c < 4; c++) for (int j = 0; j < 3; j++) { double p = corner(i, c, j); box[j] = Math.min(box[j], p); box[j + 3] = Math.max(box[j + 3], p); }
            side[i] = side(i);
        }
    }

    /** World space mesh, as FormMesh of a posed body has it. */
    public static Quads of(FormMesh m) { return new Quads(m.surfaces, 0, 0, 0, 0); }
    /** Rest geometry turned by yaw (clockwise from above, 0 south) and moved. */
    public static Quads of(FormMesh m, float yaw, double x, double y, double z) { return new Quads(m.surfaces, yaw, x, y, z); }

    /** Six solid faces per box, each box as minX, minY, minZ, maxX, maxY, maxZ. */
    public static Quads boxes(double[]... boxes) { return of(mesh(boxes)); }
    public static FormMesh mesh(double[]... boxes) {
        List<FormMesh.Surface> l = new ArrayList<>();
        for (double[] b : boxes) for (int f = 0; f < 6; f++) {
            int ax = f < 2 ? 1 : f < 4 ? 2 : 0; boolean hi = (f & 1) == 1; int p = (ax + 1) % 3, q = (ax + 2) % 3;
            Vector3f[] c = new Vector3f[4];
            for (int k = 0; k < 4; k++) {
                // a, b, c, d counterclockwise seen from outside
                boolean pp = hi ? k == 1 || k == 2 : k >= 2, qq = hi ? k >= 2 : k == 1 || k == 2; float[] o = new float[3];
                o[ax] = (float) b[hi ? ax + 3 : ax]; o[p] = (float) b[pp ? p + 3 : p]; o[q] = (float) b[qq ? q + 3 : q]; c[k] = new Vector3f(o);
            }
            float[] nn = new float[3]; nn[ax] = hi ? 1 : -1;
            l.add(new FormMesh.Surface(l.size() + 1, "box", 16, 16, c[0], c[1], c[2], c[3], new Vector3f(nn), false, null, null));
        }
        return new FormMesh(l);
    }

    private static void turn(Vector3f p, double cos, double sin, double[] out, int k) { out[k] = p.x * cos - p.z * sin; out[k + 1] = p.y; out[k + 2] = p.x * sin + p.z * cos; }
    private static double dot(double[] p, int i, double[] q, int j) { return p[i] * q[j] + p[i + 1] * q[j + 1] + p[i + 2] * q[j + 2]; }

    /** Corner c (a, b, c, d) of quad i on one axis. */
    double corner(int i, int c, int axis) { int k = i * 3 + axis; return a[k] + (c == 1 || c == 2 ? v[k] : 0) + (c >= 2 ? u[k] : 0); }

    private byte side(int i) {
        for (int ax = 0; ax < 3; ax++) for (int e = 0; e < 2; e++) {
            boolean flush = true;
            for (int c = 0; c < 4; c++) flush &= Math.abs(corner(i, c, ax) - e) < 1e-4;
            if (flush) return (byte) ((ax == 0 ? 4 : ax == 1 ? 0 : 2) + e);
        }
        return -1;
    }

    /** First quad at or after start that stops the ray before tmax, or -1. The direction must have unit length. */
    int hit(int start, double ox, double oy, double oz, double dx, double dy, double dz, double tmax, int skip) {
        for (int i = start, k = start * 3; i < n; i++, k += 3) {
            double nd = normal[k] * dx + normal[k + 1] * dy + normal[k + 2] * dz;
            if (nd > -1e-9 && (!two[i] || nd < 1e-9) || i == skip) continue;
            double t = (plane[i] - normal[k] * ox - normal[k + 1] * oy - normal[k + 2] * oz) / nd;
            if (t <= 0 || t >= tmax) continue;
            double px = ox + dx * t - a[k], py = oy + dy * t - a[k + 1], pz = oz + dz * t - a[k + 2];
            double s = px * du[k] + py * du[k + 1] + pz * du[k + 2], r = px * dv[k] + py * dv[k + 1] + pz * dv[k + 2];
            if (s < -1e-7 || s > 1.0000001 || r < -1e-7 || r > 1.0000001) continue;
            if (mask[i] == null || mask[i].get(Math.clamp((int) (r * h[i]), 0, h[i] - 1) * w[i] + Math.clamp((int) (s * w[i]), 0, w[i] - 1))) return i;
        }
        return -1;
    }

    /** Whether the segment comes near the box around all quads. */
    boolean near(double ox, double oy, double oz, double dx, double dy, double dz, double tmax) {
        double lo = 0, hi = tmax;
        for (int j = 0; j < 3; j++) {
            double o = j == 0 ? ox : j == 1 ? oy : oz, d = j == 0 ? dx : j == 1 ? dy : dz;
            if (Math.abs(d) < 1e-12) { if (o < box[j] - 1e-6 || o > box[j + 3] + 1e-6) return false; continue; }
            double p = (box[j] - 1e-6 - o) / d, q = (box[j + 3] + 1e-6 - o) / d;
            lo = Math.max(lo, Math.min(p, q)); hi = Math.min(hi, Math.max(p, q));
        }
        return lo <= hi;
    }
}
