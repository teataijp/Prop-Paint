package com.paintedprophunt.scenery;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Turns the collision boxes of a placed mesh into upright boxes of the world. */
final class Bake {
    private Bake() {}
    /** Widest strip a slanting box is cut into. */
    static final double STRIP = .25;

    static List<AABB> solids(Decor d) {
        List<AABB> out = new ArrayList<>();
        for (Decor.Piece p : d.pieces()) { Meshes.Head h = p.solid() ? Meshes.head(p.mesh()) : null; if (h != null && h.mesh() != null && !h.mesh().collision().isEmpty()) place(p, h.mesh().collision(), out); }
        return out;
    }

    /** Null, or why a mesh with a body may not move like this. */
    static String moving(Decor.Piece p) {
        Sway s = p.sway();
        return s.still() || (s.type() == Sway.Type.SPIN || s.type() == Sway.Type.ORBIT) && s.axis() == Sway.Axis.Y && s.height() == 0 && p.pitch() == 0 ? null
                : "has collision, so it may only spin or orbit around y without height or pitch. Write \"solid\": false, or move the still parts into a mesh of their own";
    }

    static void place(Decor.Piece p, List<AABB> boxes, List<AABB> out) {
        Vec3 o = p.pos(); double s = p.scale();
        if (!p.sway().still()) { for (AABB b : boxes) ring(p, b, out); return; }
        double turn = ((p.yaw() % 360) + 360) % 360; int quarter = (int) Math.round(turn / 90) & 3;
        if (p.pitch() == 0 && Math.abs(turn - Math.round(turn / 90) * 90) < .01) {
            for (AABB b : boxes) {
                // south, west, north, east: x and z of the mesh as they lie in the world
                double ax = b.minX * s, bx = b.maxX * s, az = b.minZ * s, bz = b.maxZ * s;
                double[] r = switch (quarter) { case 1 -> new double[]{-bz, ax, -az, bx}; case 2 -> new double[]{-bx, -bz, -ax, -az}; case 3 -> new double[]{az, -bx, bz, -ax}; default -> new double[]{ax, az, bx, bz}; };
                out.add(new AABB(o.x + r[0], o.y + b.minY * s, o.z + r[1], o.x + r[2], o.y + b.maxY * s, o.z + r[3]));
            }
            return;
        }
        Matrix4f m = p.pose(Vec3.ZERO, 0);
        for (AABB b : boxes) if (p.pitch() == 0) slant(p, b, out); else chunks(m, b, s, out);
    }

    /** An upright box at an odd angle: strips across its shadow, each as deep as the box is there. */
    private static void slant(Decor.Piece p, AABB b, List<AABB> out) {
        double a = -Math.toRadians(p.yaw()), c = Math.cos(a), n = Math.sin(a), s = p.scale(); double[] x = new double[4], z = new double[4];
        for (int i = 0; i < 4; i++) { double u = (i == 0 || i == 3 ? b.minX : b.maxX) * s, v = (i < 2 ? b.minZ : b.maxZ) * s; x[i] = u * c + v * n; z[i] = v * c - u * n; }
        double lo = Math.min(Math.min(x[0], x[1]), Math.min(x[2], x[3])), hi = Math.max(Math.max(x[0], x[1]), Math.max(x[2], x[3])); int k = Math.clamp((int) Math.ceil((hi - lo) / STRIP), 1, 256);
        for (int i = 0; i < k; i++) {
            double from = lo + (hi - lo) * i / k, to = lo + (hi - lo) * (i + 1) / k, mid = (from + to) / 2, near = 9e9, far = -9e9;
            for (int e = 0; e < 4; e++) { int f = (e + 1) % 4; if (mid < Math.min(x[e], x[f]) || mid > Math.max(x[e], x[f]) || Math.abs(x[e] - x[f]) < 1e-9) continue; double q = z[e] + (z[f] - z[e]) * (mid - x[e]) / (x[f] - x[e]); near = Math.min(near, q); far = Math.max(far, q); }
            if (far - near > 1e-3) out.add(new AABB(p.pos().x + from, p.pos().y + b.minY * s, p.pos().z + near, p.pos().x + to, p.pos().y + b.maxY * s, p.pos().z + far));
        }
    }

    /** A tilted box: pieces of at most half a block, each as large as its middle section makes it. */
    private static void chunks(Matrix4f m, AABB b, double s, List<AABB> out) {
        int nx = Math.clamp((int) Math.ceil(b.getXsize() * s / .5), 1, 24), ny = Math.clamp((int) Math.ceil(b.getYsize() * s / .5), 1, 24), nz = Math.clamp((int) Math.ceil(b.getZsize() * s / .5), 1, 24);
        Vector3f v = new Vector3f();
        for (int x = 0; x < nx; x++) for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++) {
            m.transformPosition(v.set((float) (b.minX + b.getXsize() * (x + .5) / nx), (float) (b.minY + b.getYsize() * (y + .5) / ny), (float) (b.minZ + b.getZsize() * (z + .5) / nz)));
            double hx = 0, hy = 0, hz = 0; double[] h = {b.getXsize() / nx / 2, b.getYsize() / ny / 2, b.getZsize() / nz / 2};
            for (int a = 0; a < 3; a++) { hx += Math.abs(m.get(a, 0)) * h[a]; hy += Math.abs(m.get(a, 1)) * h[a]; hz += Math.abs(m.get(a, 2)) * h[a]; }
            out.add(new AABB(v.x - hx, v.y - hy, v.z - hz, v.x + hx, v.y + hy, v.z + hz));
        }
    }

    /** Everything a box passes while it turns around y, standing still: nobody is ever pushed or caught. */
    private static void ring(Decor.Piece p, AABB b, List<AABB> out) {
        Matrix4f m = p.pose(p.pos(), 0); Vector3f v = new Vector3f(), mid = new Vector3f(p.sway().px(), 0, p.sway().pz());
        // the axis runs through the pivot, before the motion moved anything
        new Matrix4f().rotateY((float) -Math.toRadians(p.yaw())).transformPosition(mid);
        double far = 0, near = 9e9; double[] px = new double[4], pz = new double[4];
        for (int i = 0; i < 4; i++) { m.transformPosition(v.set((float) (i == 0 || i == 3 ? b.minX : b.maxX), 0, (float) (i < 2 ? b.minZ : b.maxZ))); px[i] = v.x - mid.x; pz[i] = v.z - mid.z; far = Math.max(far, Math.hypot(px[i], pz[i])); }
        boolean inside = true; double sign = 0;
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4; double ex = px[j] - px[i], ez = pz[j] - pz[i], t = Math.clamp(-(px[i] * ex + pz[i] * ez) / Math.max(1e-12, ex * ex + ez * ez), 0, 1), cross = ex * -pz[i] - ez * -px[i];
            near = Math.min(near, Math.hypot(px[i] + ex * t, pz[i] + ez * t)); if (sign == 0) sign = Math.signum(cross); else if (Math.signum(cross) != sign) inside = false;
        }
        if (inside) near = 0;
        double x = p.pos().x + mid.x, z = p.pos().z + mid.z, y0 = p.pos().y + b.minY * p.scale(), y1 = p.pos().y + b.maxY * p.scale(); // even steps around the circle, so the strips get narrow where it is steep
        int k = Math.clamp((int) Math.ceil(far * 2 / STRIP * 1.3), 4, 256);
        for (int i = 0; i < k; i++) {
            double from = -far * Math.cos(Math.PI * i / k), to = -far * Math.cos(Math.PI * (i + 1) / k), c = (from + to) / 2, w = Math.sqrt(Math.max(0, far * far - c * c)), hole = near > Math.abs(c) ? Math.sqrt(near * near - c * c) : 0;
            if (hole < .05) out.add(new AABB(x + from, y0, z - w, x + to, y1, z + w)); else { out.add(new AABB(x + from, y0, z - w, x + to, y1, z - hole)); out.add(new AABB(x + from, y0, z + hole, x + to, y1, z + w)); }
        }
    }
}
