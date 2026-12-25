package com.paintedprophunt.scenery.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.paintedprophunt.api.MapService.Canvas;
import com.paintedprophunt.client.SceneryLight;
import com.paintedprophunt.scenery.Decor;
import com.paintedprophunt.scenery.MeshFile.Mode;
import com.paintedprophunt.scenery.Sway;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/** One placed thing: mesh, text or picture. */
abstract class Item {
    /** World box of everything it ever covers. */
    AABB box;
    /** The light it was baked with is out of date. */
    boolean stale = true;
    /** Phases in which it is shown, a bit per Phase. */
    int phases = 0xFF;

    abstract List<Model.Part> parts();
    /** Vertices of one part, relative to an origin. */
    abstract void write(int part, ClientLevel level, Vec3 origin, BufferBuilder out);
    /** Before the parts are written: look at the world once for all of them. */
    void look(ClientLevel level) {}
    void done() {}
    /** Shown to somebody who looks from here. */
    boolean faces(double x, double y, double z) { return true; }
    /** Texel hit by a line of unit length, nearer than max: puts distance and colour into the picker. */
    abstract double trace(Picker p, double max);

    static SceneryLight.Volume volume(ClientLevel l, AABB b) { return new SceneryLight.Volume(l, Mth.floor(b.minX), Mth.floor(b.minY), Mth.floor(b.minZ), Mth.floor(b.maxX), Mth.floor(b.maxY), Mth.floor(b.maxZ)); }

    /** A mesh or a text. */
    static final class Solid extends Item {
        final Model model; final Decor.Piece piece; final Decor.Text text; final float scale; private final List<Model.Part> lit; private final Vec3 pos;
        private SceneryLight.Volume light;
        /** A text that reads from behind stands there twice, back to back in the same place, and everybody sees the one that faces them. 0: only once. */
        private final int side; private final float nx, ny, nz;
        /** Pose relative to pos. Moving things get a new one every frame. */
        final Matrix4f pose, inverse = new Matrix4f();

        Solid(Model m, Decor.Piece p, Decor.Text t, int side) {
            model = m; piece = p; text = t; scale = p != null ? p.scale() : 1; pos = p != null ? p.pos() : t.pos(); if (t != null) phases = t.phases();
            lit = m.lit(scale); pose = at(0, 0); this.side = side; nx = pose.m20(); ny = pose.m21(); nz = pose.m22(); if (side < 0) pose.rotateY((float) Math.PI); pose.invert(inverse);
            box = moving() ? path() : around(pose, null);
        }

        boolean moving() { return !sway().still() || text != null && text.billboard(); }
        private Sway sway() { return piece != null ? piece.sway() : text.sway(); }
        private Matrix4f at(double seconds, float yaw) { return piece != null ? piece.pose(pos, seconds) : text.pose(pos, seconds, text.billboard() ? yaw : text.yaw()); }
        /** yaw: of a reader who stands where the camera is. */
        void move(double seconds, Vec3 camera) { pose.set(at(seconds, (float) Math.toDegrees(Math.atan2(-(camera.x - pos.x), camera.z - pos.z))));
            if (text != null && text.bothSides() && (camera.x - pos.x) * pose.m20() + (camera.y - pos.y) * pose.m21() + (camera.z - pos.z) * pose.m22() < 0) pose.rotateY((float) Math.PI);
            pose.invert(inverse);
        }
        @Override boolean faces(double x, double y, double z) { return side == 0 || (((x - pos.x) * nx + (y - pos.y) * ny + (z - pos.z) * nz >= 0) == side > 0); }

        private AABB around(Matrix4f m, AABB with) {
            Vector3f v = new Vector3f(); float[] l = model.lim; if (l[0] > l[3]) return new AABB(pos, pos);
            for (int i = 0; i < 8; i++) { m.transformPosition(v.set(l[(i & 1) * 3], l[1 + (i >> 1 & 1) * 3], l[2 + (i >> 2) * 3])); AABB b = new AABB(pos.x + v.x, pos.y + v.y, pos.z + v.z, pos.x + v.x, pos.y + v.y, pos.z + v.z); with = with == null ? b : with.minmax(b); }
            return with;
        }
        /** Everywhere the motion can take it: turns by steps, up and down to the full. */
        private AABB path() {
            Sway s = sway(); AABB b = null; boolean bill = text != null && text.billboard(); double cycle = s.type() == Sway.Type.SPIN || s.type() == Sway.Type.ORBIT ? s.speed() == 0 ? 1 : 360 / Math.abs(s.speed()) : s.seconds();
            for (int i = 0; i < 48; i++) b = around(at(cycle * i / 48, i * 7.5f), b);
            for (int i = 0; bill && i < 48; i++) b = around(at(0, i * 7.5f), b);
            double r = Math.max(b.getXsize(), b.getZsize()) * .01 + .05; return b.inflate(r, r + Math.abs(s.height()) * (s.type() == Sway.Type.BOB ? .02 : 2), r);
        }

        @Override List<Model.Part> parts() { return lit; }
        @Override void look(ClientLevel level) { if (light == null || stale) light = volume(level, box); }
        @Override void done() { if (!moving()) light = null; }

        @Override void write(int part, ClientLevel level, Vec3 origin, BufferBuilder out) {
            Model.Part p = lit.get(part); Matrix4f m = pose; float[] v = p.v(); boolean glow = p.mode() == Mode.GLOW;
            double ox = pos.x, oy = pos.y, oz = pos.z; float rx = (float) (ox - origin.x), ry = (float) (oy - origin.y), rz = (float) (oz - origin.z), k = 1 / Math.abs(scale);
            float a = m.m00(), b = m.m01(), c = m.m02(), d = m.m10(), e = m.m11(), f = m.m12(), g = m.m20(), h = m.m21(), i = m.m22(), tx = m.m30(), ty = m.m31(), tz = m.m32();
            for (int n = 0, q = 0; n < v.length; n += 8, q++) {
                float x = v[n], y = v[n + 1], z = v[n + 2], nx = v[n + 5], ny = v[n + 6], nz = v[n + 7];
                float wx = a * x + d * y + g * z + tx, wy = b * x + e * y + h * z + ty, wz = c * x + f * y + i * z + tz;
                float ux = (a * nx + d * ny + g * nz) * k, uy = (b * nx + e * ny + h * nz) * k, uz = (c * nx + f * ny + i * nz) * k;
                long l = glow ? SceneryLight.GLOW : light.at(ox + wx, oy + wy, oz + wz, ux, uy, uz);
                float s = SceneryLight.shade(l); if (p.shade() != null) s *= p.shade()[q];
                out.addVertex(wx + rx, wy + ry, wz + rz, SceneryLight.shaded(p.colour() == null ? -1 : p.colour()[q >> 2], s), v[n + 3], v[n + 4], OverlayTexture.NO_OVERLAY, SceneryLight.light(l), ux, uy, uz);
            }
        }

        @Override double trace(Picker p, double max) {
            Matrix4f m = inverse; double x = p.x - pos.x, y = p.y - pos.y, z = p.z - pos.z;
            p.lx = m.m00() * x + m.m10() * y + m.m20() * z + m.m30(); p.ly = m.m01() * x + m.m11() * y + m.m21() * z + m.m31(); p.lz = m.m02() * x + m.m12() * y + m.m22() * z + m.m32();
            p.ldx = m.m00() * p.dx + m.m10() * p.dy + m.m20() * p.dz; p.ldy = m.m01() * p.dx + m.m11() * p.dy + m.m21() * p.dz; p.ldz = m.m02() * p.dx + m.m12() * p.dy + m.m22() * p.dz;
            p.model = model; return model.tree.trace(p.lx, p.ly, p.lz, p.ldx, p.ldy, p.ldz, max, p.quads);
        }
    }

    /** A picture on a wall: one quad per block cell behind it, with the light of that block's face. */
    static final class Picture extends Item {
        final Canvas canvas; private final List<Model.Part> parts; private final double[] us, vs; private final SceneryLight.Face face = new SceneryLight.Face();

        Picture(Canvas c) {
            canvas = c; Vec3 far = c.corner().add(c.right().scale(c.w())).add(0, c.h(), 0); box = new AABB(c.corner(), far).inflate(.01);
            Direction r = SceneryLight.right(c.facing()); double at = r.getAxis() == Direction.Axis.X ? c.corner().x : c.corner().z; us = cuts(r.getAxisDirection() == Direction.AxisDirection.POSITIVE ? at : -at, c.w()); vs = cuts(c.corner().y, c.h());
            parts = List.of(new Model.Part(c.texture(), Mode.SOLID, new float[(us.length - 1) * (vs.length - 1) * 32], null, null)); // only its length counts
        }
        /** 0, every block boundary in between, size. */
        static double[] cuts(double start, double size) {
            java.util.ArrayList<Double> l = new java.util.ArrayList<>(List.of(0.0));
            for (double b = Math.floor(start + 1e-6) + 1; b < start + size - 1e-6; b++) l.add(b - start);
            l.add(size); return l.stream().mapToDouble(Double::doubleValue).toArray();
        }

        @Override List<Model.Part> parts() { return parts; }
        @Override void write(int part, ClientLevel level, Vec3 origin, BufferBuilder out) {
            Direction n = canvas.facing(); Vec3 r = canvas.right(), c = canvas.corner().subtract(origin); face.forget();
            for (int i = 0; i + 1 < us.length; i++) for (int j = 0; j + 1 < vs.length; j++) {
                double um = (us[i] + us[i + 1]) / 2, vm = (vs[j] + vs[j + 1]) / 2; Vec3 mid = canvas.corner().add(r.scale(um)).add(0, vm, 0);
                face.set(level, n, Mth.floor(mid.x + n.getStepX() * .5), Mth.floor(mid.y), Mth.floor(mid.z + n.getStepZ() * .5));
                double pu = r.x + r.z > 0 ? canvas.corner().x * r.x + canvas.corner().z * r.z : -(canvas.corner().x * -r.x + canvas.corner().z * -r.z), pv = canvas.corner().y, cu = Math.floor(pu + um), cv = Math.floor(pv + vm);
                for (int k = 0; k < 4; k++) {
                    int q = face.flip ? k + 1 & 3 : k; double u = us[q >= 2 ? i + 1 : i], v = vs[q == 0 || q == 3 ? j + 1 : j]; long l = face.at(pu + u - cu, pv + v - cv);
                    out.addVertex((float) (c.x + r.x * u), (float) (c.y + v), (float) (c.z + r.z * u), SceneryLight.colour(l), (float) (u / canvas.w()), (float) (1 - v / canvas.h()), OverlayTexture.NO_OVERLAY, SceneryLight.light(l), n.getStepX(), 0, n.getStepZ());
                }
            }
        }

        @Override double trace(Picker p, double max) {
            if (p.solidOnly) return max; // the wall behind it hides just as well
            Direction n = canvas.facing(); double nd = n.getStepX() * p.dx + n.getStepZ() * p.dz; if (nd >= -1e-9) return max;
            Vec3 r = canvas.right(), c = canvas.corner(); double t = ((c.x - p.x) * n.getStepX() + (c.z - p.z) * n.getStepZ()) / nd;
            // painted onto the wall: at the same distance the picture is what one sees
            if (t < 0 || t > max + 2e-3) return max;
            double u = (p.x + p.dx * t - c.x) * r.x + (p.z + p.dz * t - c.z) * r.z, v = p.y + p.dy * t - c.y;
            if (u < 0 || v < 0 || u >= canvas.w() || v >= canvas.h()) return max;
            Tex x = p.textures.get(canvas.texture()); if (x == null) return max;
            p.distance = t; p.colour = x.at(u / canvas.w(), 1 - v / canvas.h() - 1e-7) & 0xFFFFFF; return Math.min(max, t);
        }
    }
}
