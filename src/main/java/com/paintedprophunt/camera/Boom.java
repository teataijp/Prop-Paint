package com.paintedprophunt.camera;

/**
 * Camera collision: a cube big enough to hold the whole near plane is swept along the boom, so thin posts, corners and ceilings stop it and
 * nothing can be cut open by the near plane. Works on plain boxes, free of Minecraft and OpenGL.
 */
public final class Boom {
    private static final double SKIN = 0.01, EPS = 1e-6;

    /** Growable list of boxes, six doubles each. */
    public static final class Boxes {
        public double[] v = new double[6 * 64];
        public int n;
        public void clear() { n = 0; }
        public void add(double x0, double y0, double z0, double x1, double y1, double z1) {
            if (n * 6 == v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
            int i = n++ * 6;
            v[i] = x0; v[i + 1] = y0; v[i + 2] = z0; v[i + 3] = x1; v[i + 4] = y1; v[i + 5] = z1;
        }
    }
    /** Adds every solid box touching the region (extra ones do no harm). */
    public interface Solids { void collect(double x0, double y0, double z0, double x1, double y1, double z1, Boxes out); }

    private final Boxes boxes = new Boxes();
    private final double[] side = new double[6];

    /** Radius of the sphere around the camera that contains its near plane. */
    public static double radius(double fovDegrees, double aspect) {
        double t = Math.tan(Math.toRadians(Math.min(fovDegrees, 150)) / 2);
        return 0.05 * Math.sqrt(1 + t * t * (1 + aspect * aspect)) + 0.015;
    }

    /** How far (0..len) a cube of half size r may travel from a point along a unit direction. */
    public double sweep(Solids s, double x, double y, double z, double dx, double dy, double dz, double len, double r) {
        for (double done = 0; done < len; ) {
            double to = Math.min(len, done + 1.25);
            double ax = x + dx * done, ay = y + dy * done, az = z + dz * done, bx = x + dx * to, by = y + dy * to, bz = z + dz * to;
            boxes.clear();
            s.collect(Math.min(ax, bx) - r, Math.min(ay, by) - r, Math.min(az, bz) - r, Math.max(ax, bx) + r, Math.max(ay, by) + r, Math.max(az, bz) + r, boxes);
            if (done == 0 && !contact(x, y, z, r)) return 0;
            double best = Double.MAX_VALUE;
            for (int i = 0; i < boxes.n; i++) best = Math.min(best, enter(i * 6, x, y, z, dx, dy, dz));
            if (best < to) return Math.max(0, best - SKIN);
            done = to;
        }
        return len;
    }

    /** Clearance kept on each side of the camera (low and high face per axis). Where the start is already closer than r, that gap is all there is to keep. */
    private boolean contact(double x, double y, double z, double r) {
        java.util.Arrays.fill(side, r);
        double[] v = boxes.v;
        for (int j = 0; j < boxes.n; j++) {
            int i = j * 6;
            double gx = Math.max(v[i] - x, x - v[i + 3]), gy = Math.max(v[i + 1] - y, y - v[i + 4]), gz = Math.max(v[i + 2] - z, z - v[i + 5]), g = Math.max(gx, Math.max(gy, gz));
            if (g < -EPS) return false;
            if (g >= r) continue;
            int k = g == gx ? (v[i] - x > x - v[i + 3] ? 0 : 1) : g == gy ? (v[i + 1] - y > y - v[i + 4] ? 2 : 3) : v[i + 2] - z > z - v[i + 5] ? 4 : 5;
            side[k] = Math.min(side[k], Math.max(0, g) - 1e-5);
        }
        return true;
    }

    private double enter(int i, double x, double y, double z, double dx, double dy, double dz) {
        double[] v = boxes.v;
        double t0 = 0, t1 = Double.MAX_VALUE;
        for (int a = 0; a < 3; a++) {
            double p = a == 0 ? x : a == 1 ? y : z, d = a == 0 ? dx : a == 1 ? dy : dz, lo = v[i + a] - side[a * 2], hi = v[i + 3 + a] + side[a * 2 + 1];
            if (Math.abs(d) < 1e-9) { if (p <= lo || p >= hi) return Double.MAX_VALUE; continue; }
            double u = (lo - p) / d, w = (hi - p) / d;
            t0 = Math.max(t0, Math.min(u, w)); t1 = Math.min(t1, Math.max(u, w));
        }
        return t0 < t1 ? t0 : Double.MAX_VALUE;
    }

    /** The point itself is inside something solid. */
    public boolean buried(Solids s, double x, double y, double z) {
        boxes.clear();
        s.collect(x - 0.01, y - 0.01, z - 0.01, x + 0.01, y + 0.01, z + 0.01, boxes);
        double[] v = boxes.v;
        for (int j = 0; j < boxes.n; j++) { int i = j * 6; if (x > v[i] + EPS && x < v[i + 3] - EPS && y > v[i + 1] + EPS && y < v[i + 4] - EPS && z > v[i + 2] + EPS && z < v[i + 5] - EPS) return true; }
        return false;
    }

    /** Moves a point (in place) until it keeps r away from everything, or as far as a narrow gap allows. Never passes through anything. */
    public void clear(Solids s, double[] p, double r) {
        double x = p[0], y = p[1], z = p[2], bx = x, by = y, bz = z, best = -1;
        for (int it = 0; it < 9; it++) {
            boxes.clear();
            s.collect(x - r, y - r, z - r, x + r, y + r, z + r, boxes);
            double worst = r, px = 0, py = 0, pz = 0;
            for (int j = 0; j < boxes.n; j++) {
                double[] v = boxes.v; int i = j * 6;
                double gx = Math.max(v[i] - x, x - v[i + 3]), gy = Math.max(v[i + 1] - y, y - v[i + 4]), gz = Math.max(v[i + 2] - z, z - v[i + 5]);
                double g = Math.max(gx, Math.max(gy, gz));
                if (g >= worst - EPS) continue;
                worst = g; px = py = pz = 0;
                double push = r - g + EPS;
                if (g == gx) px = v[i] - x > x - v[i + 3] ? -push : push;
                else if (g == gy) py = v[i + 1] - y > y - v[i + 4] ? -push : push;
                else pz = v[i + 2] - z > z - v[i + 5] ? -push : push;
            }
            if (it == 0 && worst < -EPS) return;
            if (worst > best) { best = worst; bx = x; by = y; bz = z; }
            if (worst >= r - 1e-4) break;
            double f = it < 3 ? 1 : 0.5;
            x += px * f; y += py * f; z += pz * f;
        }
        double dx = bx - p[0], dy = by - p[1], dz = bz - p[2], d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d < 1e-9) return;
        double go = sweep(s, p[0], p[1], p[2], dx / d, dy / d, dz / d, d, 0.002) / d;
        p[0] += dx * go; p[1] += dy * go; p[2] += dz * go;
    }
}
