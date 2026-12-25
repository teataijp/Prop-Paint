package com.paintedprophunt.view;

import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Is any part of one body on the screen? Lines run from the camera to points spread evenly over the picture of the body: faces turned to the
 * camera, chosen by projected size, opaque texels only, a new set in every frame. A point that was seen is remembered and tried first, so a body in
 * plain view costs three lines per frame, and a sliver once found stays found. One instance per pair of camera and body.
 */
public final class Sight {
    /** Pinhole camera. Vectors are of unit length; tx and ty are the tangents of half the horizontal and vertical field of view. */
    public static final class Eye {
        public double x, y, z, fx, fy, fz, ux, uy, uz, rx, ry, rz, tx, ty;
        public void set(double x, double y, double z, double fovDegrees, double aspect) { this.x = x; this.y = y; this.z = z; ty = Math.tan(Math.toRadians(fovDegrees) / 2); tx = ty * aspect; }
        /** Vanilla angles, no roll. */
        public void look(double yaw, double pitch) {
            double a = Math.toRadians(yaw), b = Math.toRadians(pitch), ca = Math.cos(a), sa = Math.sin(a), cb = Math.cos(b), sb = Math.sin(b);
            fx = -sa * cb; fy = -sb; fz = ca * cb; rx = -ca; ry = 0; rz = -sa; ux = -sa * sb; uy = cb; uz = ca * sb;
        }
        /** Cheap test for a ball: false when it is surely off the screen. */
        public boolean sees(double px, double py, double pz, double r, double range) {
            double dx = px - x, dy = py - y, dz = pz - z, f = dx * fx + dy * fy + dz * fz;
            if (f < -r || dx * dx + dy * dy + dz * dz > (range + r) * (range + r)) return false;
            return Math.abs(dx * rx + dy * ry + dz * rz) <= f * tx + r * Math.sqrt(1 + tx * tx) && Math.abs(dx * ux + dy * uy + dz * uz) <= f * ty + r * Math.sqrt(1 + ty * ty);
        }
    }

    /** Lines per frame for a hidden body; after a loss or on entering the view; near the lost point. */
    static final int QUIET = 32, BURST = 256, LOCAL = 12, KEEP = 6;
    private static final double G1 = 0.7548776662466927, G2 = 0.5698402909980532, PHI = 0.6180339887498949, NEAR = 0.05;

    private final Map<BitSet, int[]> texels = new IdentityHashMap<>();
    private double[] weight = new double[16];
    private long index, frame;
    /** Points seen lately, newest first: surface id, index hint, u, v. */
    private final int[] seenId = new int[KEEP], seenAt = new int[KEEP];
    private final double[] seenU = new double[KEEP], seenV = new double[KEEP];
    private int seen;
    private boolean visible, fresh = true;
    /** The visible point found by the last successful look. */
    public double px, py, pz;

    public boolean visible() { return visible; }
    /** Not looked at in this frame (outside the view). Coming back counts as new. */
    public void away() { visible = false; fresh = true; }

    /**
     * One frame. bodies in rays are everything else that may stand in the way. budget caps the lines for a body that was hidden before.
     * Coordinates are absolute; their float precision decides how close to an edge a point may lie.
     */
    public boolean look(Eye e, Quads q, Rays rays, int budget) {
        frame++;
        if (weight.length < q.n) weight = new double[q.n * 2];
        double ulp = 2 * Math.ulp((float) Math.max(Math.abs(e.x), Math.max(Math.abs(e.y), Math.abs(e.z)))), eps = Math.max(.001, ulp), inset = 3 * eps;
        double total = 0; int front = 0;
        for (int i = 0; i < q.n; i++) { double s = weight[i] = size(e, q, i); if (s > 0) { total += s; front++; } }
        if (front == 0) return visible = fresh = false;
        boolean was = visible;
        for (int i = 0; i < seen; i++) {
            int f = find(q, i);
            if (f < 0 || weight[f] <= 0 || !test(e, q, f, seenU[i], seenV[i], rays, eps)) continue;
            remember(q, f, seenU[i], seenV[i]);
            // two more points in reserve, for when this one gets covered
            double ax = px, ay = py, az = pz;
            for (int k = 0; k < 2; k++) if (draw(e, q, rays, total, front, (k + frac(frame * PHI)) / 2, eps, inset)) reserve(q);
            px = ax; py = ay; pz = az;
            return visible = true;
        }
        if (was) for (int i = 0, end = seen; i < end; i++) {
            int f = find(q, i);
            if (f < 0 || weight[f] <= 0) continue;
            for (int k = 0; k < LOCAL / Math.min(end, 3); k++) {
                double r = .02 * (1 << k % 4), a = 2 * Math.PI * frac(++index * PHI), lu = length(q.u, f), lv = length(q.v, f);
                double u = seenU[i] + r * Math.cos(a) / lu, v = seenV[i] + r * Math.sin(a) / lv, mu = Math.min(inset / lu, .25), mv = Math.min(inset / lv, .25);
                if (u < mu || u > 1 - mu || v < mv || v > 1 - mv || !opaque(q, f, u, v) || !test(e, q, f, u, v, rays, eps)) continue;
                remember(q, f, u, v); return visible = true;
            }
            if (i == 2) break;
        }
        int lines = was || fresh ? BURST : budget; double shift = frac(frame * PHI);
        fresh = false;
        for (int k = 0; k < lines; k++) {
            // a stride prime to the count, so that even the first few lines are spread over the whole body
            double at = (Math.floorMod(k * 97L, lines) + shift) / lines;
            if (draw(e, q, rays, total, front, at, eps, inset)) { remember(q, last, lastU, lastV); return visible = true; }
        }
        seen = 0;
        return visible = false;
    }

    private int last; private double lastU, lastV;

    private boolean draw(Eye e, Quads q, Rays rays, double total, int front, double at, double eps, double inset) {
        // mostly by projected size, a little for every face however small
        double left = at; int f = -1; double even = .15 / front, by = .85 / total;
        for (int i = 0; i < q.n; i++) { if (weight[i] <= 0) continue; f = i; left -= weight[i] * by + even; if (left < 0) break; }
        long j = ++index; double r = frac(.5 + j * G1), s = frac(.5 + j * G2), u, v;
        if (q.mask[f] == null) { u = r; v = s; }
        else {
            int[] on = texels(q.mask[f]);
            if (on.length == 0) return false;
            double c = r * on.length; int t = on[(int) c]; u = (t % q.w[f] + c - (int) c) / q.w[f]; v = (t / q.w[f] + s) / q.h[f];
        }
        double mu = Math.min(inset / length(q.u, f), .25), mv = Math.min(inset / length(q.v, f), .25);
        if (q.mask[f] == null) { u = mu + u * (1 - 2 * mu); v = mv + v * (1 - 2 * mv); }
        else if (u < mu || u > 1 - mu || v < mv || v > 1 - mv) { u = Math.clamp(u, mu, 1 - mu); v = Math.clamp(v, mv, 1 - mv); if (!opaque(q, f, u, v)) return false; }
        last = f; lastU = u; lastV = v;
        return test(e, q, f, u, v, rays, eps);
    }

    private boolean test(Eye e, Quads q, int f, double u, double v, Rays rays, double eps) {
        int k = f * 3;
        double x = q.a[k] + q.u[k] * u + q.v[k] * v, y = q.a[k + 1] + q.u[k + 1] * u + q.v[k + 1] * v, z = q.a[k + 2] + q.u[k + 2] * u + q.v[k + 2] * v;
        double dx = x - e.x, dy = y - e.y, dz = z - e.z, d = dx * e.fx + dy * e.fy + dz * e.fz;
        if (d < NEAR || Math.abs(dx * e.rx + dy * e.ry + dz * e.rz) > d * e.tx || Math.abs(dx * e.ux + dy * e.uy + dz * e.uz) > d * e.ty) return false;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz); dx /= len; dy /= len; dz /= len;
        if (q.hit(0, e.x, e.y, e.z, dx, dy, dz, len - eps, f) >= 0 || !rays.open(e.x, e.y, e.z, dx, dy, dz, len - eps)) return false;
        px = x; py = y; pz = z;
        return true;
    }

    /** Roughly the size of a face on the screen; 0 when it is turned away or entirely off the screen. */
    private static double size(Eye e, Quads q, int i) {
        int k = i * 3; double face = q.normal[k] * e.x + q.normal[k + 1] * e.y + q.normal[k + 2] * e.z - q.plane[i];
        if (q.two[i]) face = Math.abs(face);
        if (face < 1e-6) return 0;
        int out = 31; double cx = 0, cy = 0, cz = 0;
        for (int c = 0; c < 4; c++) {
            double x = q.corner(i, c, 0) - e.x, y = q.corner(i, c, 1) - e.y, z = q.corner(i, c, 2) - e.z; cx += x / 4; cy += y / 4; cz += z / 4;
            double d = x * e.fx + y * e.fy + z * e.fz, r = x * e.rx + y * e.ry + z * e.rz, u = x * e.ux + y * e.uy + z * e.uz;
            out &= (d < NEAR ? 1 : 0) | (r > d * e.tx ? 2 : 0) | (-r > d * e.tx ? 4 : 0) | (u > d * e.ty ? 8 : 0) | (-u > d * e.ty ? 16 : 0);
        }
        if (out != 0) return 0;
        double d2 = Math.max(.01, cx * cx + cy * cy + cz * cz);
        return length(q.u, i) * length(q.v, i) * face / (d2 * Math.sqrt(d2));
    }

    private int[] texels(BitSet m) {
        int[] t = texels.get(m);
        if (t == null) { if (texels.size() > 512) texels.clear(); texels.put(m, t = m.stream().toArray()); }
        return t;
    }

    private static boolean opaque(Quads q, int f, double u, double v) { return q.mask[f] == null || q.mask[f].get(Math.min(q.h[f] - 1, (int) (v * q.h[f])) * q.w[f] + Math.min(q.w[f] - 1, (int) (u * q.w[f]))); }
    private int find(Quads q, int i) {
        int at = seenAt[i], id = seenId[i];
        if (at < q.n && q.id[at] == id) return at;
        for (int f = 0; f < q.n; f++) if (q.id[f] == id) return seenAt[i] = f;
        return -1;
    }
    /** Moves the point to the front of the list. */
    private void remember(Quads q, int f, double u, double v) {
        int at = 0;
        while (at < seen && !(seenId[at] == q.id[f] && seenU[at] == u && seenV[at] == v)) at++;
        if (at == seen) { if (seen < KEEP) seen++; at = seen - 1; }
        for (; at > 0; at--) { seenId[at] = seenId[at - 1]; seenAt[at] = seenAt[at - 1]; seenU[at] = seenU[at - 1]; seenV[at] = seenV[at - 1]; }
        seenId[0] = q.id[f]; seenAt[0] = f; seenU[0] = u; seenV[0] = v;
    }
    /** Puts the last drawn point behind the current one; the oldest falls out. */
    private void reserve(Quads q) {
        if (seen < KEEP) seen++;
        for (int at = seen - 1; at > 1; at--) { seenId[at] = seenId[at - 1]; seenAt[at] = seenAt[at - 1]; seenU[at] = seenU[at - 1]; seenV[at] = seenV[at - 1]; }
        seenId[1] = q.id[last]; seenAt[1] = last; seenU[1] = lastU; seenV[1] = lastV;
    }
    private static double length(double[] v, int i) { i *= 3; return Math.max(1e-6, Math.sqrt(v[i] * v[i] + v[i + 1] * v[i + 1] + v[i + 2] * v[i + 2])); }
    private static double frac(double v) { return v - Math.floor(v); }
}
