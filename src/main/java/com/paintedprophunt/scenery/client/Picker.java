package com.paintedprophunt.scenery.client;

import com.paintedprophunt.scenery.MeshFile.Mode;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

/** One line through the scenery, tested against what is drawn: front sides only, holes in textures are holes. Reused; render thread. */
final class Picker {
    final Map<ResourceLocation, Tex> textures;
    double x, y, z, dx, dy, dz, distance; int colour; boolean solidOnly;
    double lx, ly, lz, ldx, ldy, ldz; Model model;
    /** Distance is counted in the world's blocks, because the direction shrinks with the model. */
    final Bvh.Leaf quads = this::quad;

    Picker(Map<ResourceLocation, Tex> t) { textures = t; }
    void aim(double x, double y, double z, double dx, double dy, double dz, boolean solidOnly) { this.x = x; this.y = y; this.z = z; this.dx = dx; this.dy = dy; this.dz = dz; this.solidOnly = solidOnly; distance = -1; }

    private double quad(int index, double max) {
        int part = model.part(index), q = model.inPart(index, part); Model.Part p = model.parts.get(part);
        if (solidOnly && p.mode() == Mode.TRANSLUCENT) return max;
        double t = triangle(p, q, 0, 8, 16, max); if (t == max) t = triangle(p, q, 16, 24, 0, max);
        return t != max && solidOnly ? -1 : t;
    }

    private double triangle(Model.Part p, int quad, int a, int b, int c, double max) {
        float[] v = p.v(); int q = quad * 32; a += q; b += q; c += q;
        double ex = v[b] - v[a], ey = v[b + 1] - v[a + 1], ez = v[b + 2] - v[a + 2], fx = v[c] - v[a], fy = v[c + 1] - v[a + 1], fz = v[c + 2] - v[a + 2];
        double hx = ldy * fz - ldz * fy, hy = ldz * fx - ldx * fz, hz = ldx * fy - ldy * fx, det = ex * hx + ey * hy + ez * hz;
        if (det < 1e-14) return max; // seen from behind, or no area
        double sx = lx - v[a], sy = ly - v[a + 1], sz = lz - v[a + 2], s = (sx * hx + sy * hy + sz * hz) / det; if (s < 0 || s > 1) return max;
        double kx = sy * ez - sz * ey, ky = sz * ex - sx * ez, kz = sx * ey - sy * ex, r = (ldx * kx + ldy * ky + ldz * kz) / det; if (r < 0 || s + r > 1) return max;
        double t = (fx * kx + fy * ky + fz * kz) / det; if (t < 0 || t >= max) return max;
        int rgb = 0xFFFFFFFF; double w = 1 - s - r;
        if (p.texture() != null) {
            Tex x = textures.get(p.texture()); if (x == null) return max;
            rgb = x.at(v[a + 3] * w + v[b + 3] * s + v[c + 3] * r, v[a + 4] * w + v[b + 4] * s + v[c + 4] * r);
            if (p.mode() != Mode.SOLID && rgb >>> 24 < (p.mode() == Mode.TRANSLUCENT ? 13 : 128)) return max;
        }
        if (p.colour() != null) rgb = p.colour()[quad];
        distance = t; colour = rgb & 0xFFFFFF; return t;
    }
}
