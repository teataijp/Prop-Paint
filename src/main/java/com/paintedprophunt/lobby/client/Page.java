package com.paintedprophunt.lobby.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.paintedprophunt.api.MapService.Spot;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Map;

/**
 * One leaf of the open sketchbook: a tilted plane, over which the paper rises in a soft curve. The build marks its middle and, one block further along
 * its edges, a point to the right and one above; the curve is the one of tools/assets/lobby_things.py, and BoardsTest compares both.
 * spine: +1 when the binding is at the right edge (left leaf), -1 when it is at the left.
 */
record Page(Vec3 middle, Vec3 right, Vec3 up, Vec3 normal, int spine) {
    static final double WIDTH = 14.6, HEIGHT = 14.6, CURVE = .95, LIFT = .025;

    /** Null when the build has no such leaf. */
    static Page of(Map<String, Spot> marks, String name, int spine) {
        Spot c = marks.get(name), r = marks.get(name + "_right"), u = marks.get(name + "_top");
        if (c == null || r == null || u == null) return null;
        Vec3 x = r.pos().subtract(c.pos()).normalize(), y = u.pos().subtract(c.pos()).normalize();
        return new Page(c.pos(), x, y, x.cross(y).normalize(), spine);
    }

    /** Height of the paper over its flat back, s = 0 at the binding, 1 at the outer edge. */
    static double bend(double s) { return s <= 0 || s >= 1 ? 0 : CURVE * Math.sin(Math.PI * Math.pow(s, .6)); }

    /** From the middle of the leaf, in blocks: along right, along up, over the flat back. */
    double height(double x) { return bend(.5 - spine * x / WIDTH); }

    AABB bounds() { return new AABB(middle, middle).inflate(WIDTH * .72); }
    boolean faces(Vec3 eye) { return eye.subtract(middle).dot(normal) > 0; }

    /** Distance along a view line to the paper, or infinity. */
    double hit(Vec3 from, Vec3 dir) {
        double k = dir.dot(normal), t = middle.add(normal.scale(CURVE * .6)).subtract(from).dot(normal) / k;
        if (k > -1e-4 || t < 0) return Double.POSITIVE_INFINITY;
        Vec3 p = from.add(dir.scale(t)).subtract(middle);
        return Math.abs(p.dot(right)) < WIDTH / 2 + .5 && Math.abs(p.dot(up)) < HEIGHT / 2 + .5 ? t : Double.POSITIVE_INFINITY;
    }

    /** Board coordinates: middle of the leaf, x right, y down, perBlock points to the block. The pose stands at the camera already. */
    void enter(PoseStack pose, float perBlock) {
        pose.pushPose(); pose.translate(middle.x, middle.y, middle.z);
        pose.mulPose(new Matrix4f((float) right.x, (float) right.y, (float) right.z, 0, (float) up.x, (float) up.y, (float) up.z, 0, (float) normal.x, (float) normal.y, (float) normal.z, 0, 0, 0, 0, 1));
        pose.scale(1 / perBlock, -1 / perBlock, 1 / perBlock);
    }

    /** Lifts everything drawn through it onto the paper. cam: where the pose has its zero. */
    MultiBufferSource curved(MultiBufferSource buffers, Vec3 cam) {
        Vec3 at = middle.subtract(cam); Bent bent = new Bent(at);
        return (RenderType t) -> { bent.out = buffers.getBuffer(t); return bent; };
    }
    private final class Bent implements VertexConsumer {
        private final Vec3 at; private VertexConsumer out;
        Bent(Vec3 at) { this.at = at; }
        @Override public VertexConsumer addVertex(float x, float y, float z) {
            double h = height((x - at.x) * right.x + (y - at.y) * right.y + (z - at.z) * right.z) + LIFT;
            out.addVertex((float) (x + normal.x * h), (float) (y + normal.y * h), (float) (z + normal.z * h)); return this;
        }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { out.setColor(r, g, b, a); return this; }
        @Override public VertexConsumer setUv(float u, float v) { out.setUv(u, v); return this; }
        @Override public VertexConsumer setUv1(int u, int v) { out.setUv1(u, v); return this; }
        @Override public VertexConsumer setUv2(int u, int v) { out.setUv2(u, v); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { out.setNormal(x, y, z); return this; }
    }
}
