package com.paintedprophunt.client;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

/**
 * The single geometry definition used for drawing, painting and visibility. One Surface per quad of the source model, never shared, never
 * mirrored. corners run a(0,0) top left, b(0,h) bottom left, c(w,h) bottom right, d(w,0) top right of its canvas, seen from outside.
 * mask is the source texture's opacity on the paint grid (null = solid) and base the unlit source colour, only set for seekers' skins.
 */
public final class FormMesh {
    public static final FormMesh EMPTY = new FormMesh(List.of());
    public final List<Surface> surfaces;
    public FormMesh(List<Surface> surfaces) { this.surfaces = List.copyOf(surfaces); }

    public record Surface(int id, String name, int w, int h, Vector3f a, Vector3f b, Vector3f c, Vector3f d, Vector3f normal, boolean twoSided, java.util.BitSet mask, int[] base) {
        public boolean opaque(int x, int y) { return mask == null || mask.get(y * w + x); }
    }
    /** x and y are the paint pixel. */
    public record Hit(Surface surface, int x, int y, double distance) {}

    public Surface byId(int id) { for (Surface s : surfaces) if (s.id == id) return s; return null; }

    /** Nearest visible, opaque paint pixel along the ray, or null. dir need not be normalised; distance is in blocks. */
    public Hit trace(Vec3 from, Vec3 dir, double reach) {
        dir = dir.normalize();
        Hit best = null;
        for (Surface s : surfaces) {
            double nd = s.normal.x * dir.x + s.normal.y * dir.y + s.normal.z * dir.z;
            if (Math.abs(nd) < 1e-7 || nd > 0 && !s.twoSided) continue;
            double t = ((s.a.x - from.x) * s.normal.x + (s.a.y - from.y) * s.normal.y + (s.a.z - from.z) * s.normal.z) / nd;
            if (t < 0 || t > reach || best != null && t >= best.distance) continue;
            double[] uv = uv(s, from.x + dir.x * t, from.y + dir.y * t, from.z + dir.z * t);
            if (uv == null) continue;
            int x = Math.min(s.w - 1, (int) (uv[0] * s.w)), y = Math.min(s.h - 1, (int) (uv[1] * s.h));
            if (s.opaque(x, y)) best = new Hit(s, x, y, t);
        }
        return best;
    }

    /** Position on a face's plane as 0..1 canvas coordinates; unclamped = false gives null outside. */
    public static double[] uv(Surface s, double px, double py, double pz) {
        double ux = s.d.x - s.a.x, uy = s.d.y - s.a.y, uz = s.d.z - s.a.z, vx = s.b.x - s.a.x, vy = s.b.y - s.a.y, vz = s.b.z - s.a.z;
        double wx = px - s.a.x, wy = py - s.a.y, wz = pz - s.a.z;
        double uu = ux * ux + uy * uy + uz * uz, vv = vx * vx + vy * vy + vz * vz, uvd = ux * vx + uy * vy + uz * vz, wu = wx * ux + wy * uy + wz * uz, wv = wx * vx + wy * vy + wz * vz;
        double det = uu * vv - uvd * uvd;
        if (det < 1e-12) return null;
        double u = (wu * vv - wv * uvd) / det, v = (wv * uu - wu * uvd) / det;
        return u < 0 || u > 1 || v < 0 || v > 1 ? null : new double[]{u, v};
    }
}
