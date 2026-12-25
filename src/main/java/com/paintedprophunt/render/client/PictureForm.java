package com.paintedprophunt.render.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.paintedprophunt.render.FaceGeo;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** A blank painting: a white front of w x h blocks, its back and four edges a sixteenth deep. Front to the south at rest, bottom centre at the origin. */
final class PictureForm extends Form {
    private static final float DEEP = 1 / 32f;
    private final float[][] at; private final int w, h;

    PictureForm(int w, int h) {
        super(new Shape(1)); this.w = w; this.h = h;
        float x = w / 2f, z = DEEP;
        // corners a, b, c, d of front, back, west, east, top, bottom
        at = new float[][]{{-x, h, z, -x, 0, z, x, 0, z, x, h, z}, {x, h, -z, x, 0, -z, -x, 0, -z, -x, h, -z}, {-x, h, -z, -x, 0, -z, -x, 0, z, -x, h, z},
                {x, h, z, x, 0, z, x, 0, -z, x, h, -z}, {-x, h, -z, -x, h, z, x, h, z, x, h, -z}, {x, 0, -z, x, 0, z, -x, 0, z, -x, 0, -z}};
        String[] names = {"front", "back", "west", "east", "top", "bottom"}; int d = FaceGeo.DENSITY;
        for (int i = 0; i < 6; i++) { int fw = i == 2 || i == 3 ? d / 16 : w * d, fh = i > 3 ? d / 16 : h * d; shape.add(new Shape.Face("picture/" + names[i] + "/" + fw + "x" + fh, fw, fh, Shape.ENTITY)); }
        rest();
    }

    @Override void pose(Shape.Pose out, Motion m) {
        out.on.clear(); out.size(6);
        Matrix4f mat = turned(m.yaw).last().pose(); Vector3f v = new Vector3f();
        for (int f = 0; f < 6; f++) {
            Vector3f[] c = new Vector3f[4];
            for (int k = 0; k < 4; k++) { mat.transformPosition(at[f][k * 3], at[f][k * 3 + 1], at[f][k * 3 + 2], v); out.set(f, k, v.x, v.y, v.z); c[k] = new Vector3f(v); }
            Vector3f n = FaceGeo.normal(c); out.normal(f, n.x, n.y, n.z);
        }
    }

    /** On the wall, lit block by block exactly as vanilla lights a painting. origin: the board's bottom centre in the world, pose stands there. */
    void hang(Shape.Pose p, PaintTexture t, PoseStack stack, MultiBufferSource buffers, BlockAndTintGetter level, Vec3 origin) {
        VertexConsumer out = buffers.getBuffer(t.type(Shape.ENTITY)); PoseStack.Pose m = stack.last(); float[] a = p.p;
        for (int f = 0; f < 6; f++) {
            Shape.Face face = shape.faces.get(f); int cols = f == 2 || f == 3 ? 1 : w, rows = f > 3 ? 1 : h, o = f * 12; float nx = p.n[f * 3], ny = p.n[f * 3 + 1], nz = p.n[f * 3 + 2];
            float u0 = BlockForm.u(shape, face, 0), u1 = BlockForm.u(shape, face, 2), v0 = BlockForm.v(shape, face, 0), v1 = BlockForm.v(shape, face, 2);
            for (int i = 0; i < cols; i++) for (int j = 0; j < rows; j++) {
                float mx = 0, my = 0, mz = 0; float[] q = new float[12];
                for (int k = 0; k < 4; k++) {
                    float s = (float) (i + (k >= 2 ? 1 : 0)) / cols, r = (float) (j + (k == 1 || k == 2 ? 1 : 0)) / rows;
                    for (int x = 0; x < 3; x++) q[k * 3 + x] = a[o + x] + (a[o + 9 + x] - a[o + x]) * s + (a[o + 3 + x] - a[o + x]) * r;
                    mx += q[k * 3] / 4; my += q[k * 3 + 1] / 4; mz += q[k * 3 + 2] / 4;
                }
                // The block this piece hangs in; edges lie just on the border of theirs.
                int light = LevelRenderer.getLightColor(level, BlockPos.containing(origin.x + mx - nx * .02, origin.y + my - ny * .02, origin.z + mz - nz * .02));
                for (int k = 0; k < 4; k++) {
                    float s = (float) (i + (k >= 2 ? 1 : 0)) / cols, r = (float) (j + (k == 1 || k == 2 ? 1 : 0)) / rows;
                    out.addVertex(m, q[k * 3], q[k * 3 + 1], q[k * 3 + 2]).setColor(-1).setUv(u0 + (u1 - u0) * s, v0 + (v1 - v0) * r).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m, nx, ny, nz);
                }
            }
        }
    }
}
