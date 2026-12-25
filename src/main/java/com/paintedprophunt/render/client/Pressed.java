package com.paintedprophunt.render.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.paintedprophunt.api.Press;
import com.paintedprophunt.client.SceneryLight;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/**
 * A body pressed into a picture. The picture is lit cell by cell like a wall of blocks, each cell as two triangles. The body's faces are cut along the
 * same lines and take their light from the same function, so paint and picture of one colour are one colour on the screen as well.
 */
final class Pressed {
    private Pressed() {}
    /** Corner positions relative to the form's origin become flat, their order towards the room stays. */
    static void flatten(Shape.Pose p, Direction facing) {
        int fx = facing.getStepX(), fz = facing.getStepZ(); float lo = 9e9f, hi = -9e9f;
        for (int f = p.on.nextSetBit(0); f >= 0; f = p.on.nextSetBit(f + 1)) for (int i = f * 12; i < f * 12 + 12; i += 3) { float d = p.p[i] * fx + p.p[i + 2] * fz; lo = Math.min(lo, d); hi = Math.max(hi, d); }
        if (hi < lo) return;
        float steep = hi - lo < 1e-6f ? 1 : (float) ((hi - lo) / (Press.HIGH - Press.LOW));
        for (int f = p.on.nextSetBit(0); f >= 0; f = p.on.nextSetBit(f + 1)) {
            for (int i = f * 12; i < f * 12 + 12; i += 3) { float d = p.p[i] * fx + p.p[i + 2] * fz, go = (float) Press.depth(d, lo, hi) - d; p.p[i] += fx * go; p.p[i + 2] += fz * go; }
            int n = f * 3; float d = p.n[n] * fx + p.n[n + 2] * fz, more = d * steep - d, x = p.n[n] + fx * more, y = p.n[n + 1], z = p.n[n + 2] + fz * more, l = Mth.sqrt(x * x + y * y + z * z);
            if (l > 1e-6f) { p.n[n] = x / l; p.n[n + 1] = y / l; p.n[n + 2] = z / l; }
        }
    }

    // ---- drawing. One polygon at a time: right, up, out of the wall (all in blocks, absolute on the wall's own grid), texture u, v.
    private static final int S = 5, MAX = 16;
    private static final SceneryLight.Face LIGHT = new SceneryLight.Face();
    private static double[] poly = new double[MAX * S], next = new double[MAX * S];
    private static final double[] cellPoly = new double[MAX * S], half = new double[MAX * S];

    /** pose stands on the form's origin, which is at origin in the world, on the picture plane. */
    static void emit(Shape s, Shape.Pose p, PaintTexture t, PoseStack pose, MultiBufferSource buffers, BlockAndTintGetter level, Vec3 origin, Direction facing) {
        Direction r = facing.getCounterClockWise();
        int fx = facing.getStepX(), fz = facing.getStepZ(), rx = r.getStepX(), rz = r.getStepZ(), n = 0;
        double ou = origin.x * rx + origin.z * rz, ov = origin.y;
        // From the picture outwards: where two parts are too close for the depth buffer, the nearer one wins by coming later.
        long[] order = new long[p.on.cardinality()];
        for (int f = p.on.nextSetBit(0); f >= 0; f = p.on.nextSetBit(f + 1)) {
            if (p.n[f * 3] * fx + p.n[f * 3 + 2] * fz < -1e-3f && !s.faces.get(f).twoSided) continue; // looks into the wall
            float d = 0; for (int i = f * 12; i < f * 12 + 12; i += 3) d += p.p[i] * fx + p.p[i + 2] * fz;
            order[n++] = (long) (d * 1e8) << 20 | f;
        }
        Arrays.sort(order, 0, n);
        PoseStack.Pose m = pose.last();
        for (int o = 0; o < n; o++) {
            int f = (int) (order[o] & 0xFFFFF); Shape.Face face = s.faces.get(f);
            VertexConsumer out = buffers.getBuffer(t.type(face.layer == Shape.TRANSLUCENT || face.layer == Shape.ENTITY_TRANSLUCENT ? Shape.PRESSED_TRANSLUCENT : Shape.PRESSED));
            double x0 = 9e9, y0 = 9e9, x1 = -9e9, y1 = -9e9;
            for (int k = 0; k < 4; k++) {
                int i = f * 12 + k * 3, j = k * S; double x = p.p[i] * rx + p.p[i + 2] * rz + ou, y = p.p[i + 1] + ov;
                poly[j] = x; poly[j + 1] = y; poly[j + 2] = p.p[i] * fx + p.p[i + 2] * fz; poly[j + 3] = BlockForm.u(s, face, k); poly[j + 4] = BlockForm.v(s, face, k);
                x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y);
            }
            // Which way round the corners run for somebody outside.
            double nr = p.n[f * 3] * rx + p.n[f * 3 + 2] * rz, nu = p.n[f * 3 + 1], no = p.n[f * 3] * fx + p.n[f * 3 + 2] * fz;
            double ax = poly[S] - poly[0], ay = poly[S + 1] - poly[1], az = poly[S + 2] - poly[2], bx = poly[3 * S] - poly[0], by = poly[3 * S + 1] - poly[1], bz = poly[3 * S + 2] - poly[2];
            boolean back = (ay * bz - az * by) * nr + (az * bx - ax * bz) * nu + (ax * by - ay * bx) * no < 0;
            for (int cx = Mth.floor(x0 + 1e-5), ex = Math.max(cx, Mth.ceil(x1 - 1e-5) - 1); cx <= ex; cx++) for (int cy = Mth.floor(y0 + 1e-5), ey = Math.max(cy, Mth.ceil(y1 - 1e-5) - 1); cy <= ey; cy++) {
                double wx = cx + .5;
                LIGHT.set(level, facing, BlockPos.containing(rx == 0 ? origin.x + fx * .5 : wx * rx, cy + .5, rz == 0 ? origin.z + fz * .5 : wx * rz));
                int c = 4; System.arraycopy(poly, 0, cellPoly, 0, 4 * S);
                if (cx > Mth.floor(x0 + 1e-5)) c = cut(cellPoly, c, 1, 0, cx);
                if (cx < ex) c = cut(cellPoly, c, -1, 0, -cx - 1);
                if (cy > Mth.floor(y0 + 1e-5)) c = cut(cellPoly, c, 0, 1, cy);
                if (cy < ey) c = cut(cellPoly, c, 0, -1, -cy - 1);
                if (c < 3) continue;
                // The cell's own diagonal: upper left to lower right, or the other one.
                double a = 1, b = LIGHT.flip ? -1 : 1, e = LIGHT.flip ? cx - cy : cx + cy + 1;
                System.arraycopy(cellPoly, 0, half, 0, c * S); int h = cut(half, c, a, b, e); fan(half, h, cx, cy, m, out, back, face.twoSided, origin, ou, r, facing);
                System.arraycopy(cellPoly, 0, half, 0, c * S); h = cut(half, c, -a, -b, -e); fan(half, h, cx, cy, m, out, back, face.twoSided, origin, ou, r, facing);
            }
        }
    }

    /** Keeps the part of a convex polygon where a x + b y is at least e. Returns the new number of corners. */
    static int cut(double[] q, int n, double a, double b, double e) {
        int c = 0; boolean any = false;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n * S, k = i * S; double d = a * q[k] + b * q[k + 1] - e, g = a * q[j] + b * q[j + 1] - e;
            if (d >= -1e-7) { System.arraycopy(q, k, next, c++ * S, S); any |= d > 1e-7; }
            if (d < -1e-7 && g > 1e-7 || d > 1e-7 && g < -1e-7) { double w = d / (d - g); for (int x = 0; x < S; x++) next[c * S + x] = q[k + x] + (q[j + x] - q[k + x]) * w; c++; }
        }
        if (!any) {
            // Lies on the line, as the side of a cube may: one half takes it.
            if (c == n && a > 0) return n;
            return 0;
        }
        System.arraycopy(next, 0, q, 0, c * S);
        return c;
    }

    private static void fan(double[] q, int n, int cx, int cy, PoseStack.Pose m, VertexConsumer out, boolean back, boolean both, Vec3 origin, double ou, Direction r, Direction f) {
        for (int i = 1; i + 1 < n; i += 2) for (int side = 0; side < (both ? 2 : 1); side++) {
            int c = i + 2 < n ? i + 2 : i + 1; // a triangle repeats its last corner
            boolean turn = back ^ side == 1;
            vertex(q, 0, cx, cy, m, out, origin, ou, r, f); vertex(q, turn ? c : i, cx, cy, m, out, origin, ou, r, f);
            vertex(q, i + 1, cx, cy, m, out, origin, ou, r, f); vertex(q, turn ? i : c, cx, cy, m, out, origin, ou, r, f);
        }
    }
    private static void vertex(double[] q, int i, int cx, int cy, PoseStack.Pose m, VertexConsumer out, Vec3 origin, double ou, Direction r, Direction f) {
        i *= S; double x = q[i] - ou, y = q[i + 1] - origin.y, z = q[i + 2];
        long lit = LIGHT.at(q[i] - cx, q[i + 1] - cy);
        out.addVertex(m, (float) (x * r.getStepX() + z * f.getStepX()), (float) y, (float) (x * r.getStepZ() + z * f.getStepZ())).setColor(SceneryLight.colour(lit)).setUv((float) q[i + 3], (float) q[i + 4])
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(SceneryLight.light(lit)).setNormal(m, f.getStepX(), 0, f.getStepZ());
    }
}
