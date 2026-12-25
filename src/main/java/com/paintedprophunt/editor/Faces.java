package com.paintedprophunt.editor;

import com.paintedprophunt.client.FormMesh;
import org.joml.Vector3f;

/** Maths between a ray and the paint pixels of one face. */
public final class Faces {
    private Faces() {}

    /** Where a ray meets the endless plane of a face: paint position in out[0], out[1] (fractional, may lie outside the canvas), distance in out[2]. False when it never does. */
    public static boolean at(FormMesh.Surface s, double[] o, double[] d, double[] out) {
        Vector3f a = s.a(), b = s.b(), e = s.d();
        double ux = e.x - a.x, uy = e.y - a.y, uz = e.z - a.z, vx = b.x - a.x, vy = b.y - a.y, vz = b.z - a.z;
        double nx = vy * uz - vz * uy, ny = vz * ux - vx * uz, nz = vx * uy - vy * ux, nd = nx * d[0] + ny * d[1] + nz * d[2], nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1e-12 || Math.abs(nd) < 1e-4 * nl) return false;
        double t = ((a.x - o[0]) * nx + (a.y - o[1]) * ny + (a.z - o[2]) * nz) / nd;
        if (t < 0) return false;
        double px = o[0] + d[0] * t - a.x, py = o[1] + d[1] * t - a.y, pz = o[2] + d[2] * t - a.z;
        double uu = ux * ux + uy * uy + uz * uz, vv = vx * vx + vy * vy + vz * vz, uv = ux * vx + uy * vy + uz * vz, pu = px * ux + py * uy + pz * uz, pv = px * vx + py * vy + pz * vz, det = uu * vv - uv * uv;
        out[0] = (pu * vv - pv * uv) / det * s.w(); out[1] = (pv * uu - pu * uv) / det * s.h(); out[2] = t;
        return true;
    }

    /** Position of a paint position on the face, in the mesh's coordinates. */
    public static void point(FormMesh.Surface s, double x, double y, double[] out) {
        double u = x / s.w(), v = y / s.h(); Vector3f a = s.a(), b = s.b(), d = s.d();
        out[0] = a.x + (d.x - a.x) * u + (b.x - a.x) * v; out[1] = a.y + (d.y - a.y) * u + (b.y - a.y) * v; out[2] = a.z + (d.z - a.z) * u + (b.z - a.z) * v;
    }
}
