package com.paintedprophunt.editor;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Where the model stands for the editor: its place and yaw in the world, plus the local turn that only this player sees. "Rest" coordinates
 * are those of ClientServices.Forms.mesh(). The turn goes about the middle of the model's box.
 */
public final class Turn {
    private final Quaternionf now = new Quaternionf(), want = new Quaternionf(), inverse = new Quaternionf();
    private double ox, oy, oz, sin, cos = 1;
    private float yaw;
    /** Middle and half size of the model's box at rest. */
    private double cx, cy, cz, hx = .5, hy = .5, hz = .5;
    private final Vector3d v = new Vector3d();
    /** The model is seen pressed into a picture as long as it is not turned: next to no depth. */
    public boolean flat;

    public void box(double x0, double y0, double z0, double x1, double y1, double z1) { cx = (x0 + x1) / 2; cy = (y0 + y1) / 2; cz = (z0 + z1) / 2; hx = (x1 - x0) / 2; hy = (y1 - y0) / 2; hz = (z1 - z0) / 2; }
    /** Origin of the rest geometry in the world and its yaw in degrees, clockwise from above. */
    public void place(double x, double y, double z, float yaw) { ox = x; oy = y; oz = z; this.yaw = yaw; double a = Math.toRadians(yaw); sin = Math.sin(a); cos = Math.cos(a); }
    public float yaw() { return yaw; }
    public double radius() { return Math.sqrt(hx * hx + hy * hy + hz * hz); }

    /** Differs from the true pose, now or in a moment. */
    public boolean turned() { return angle(now) > .004 || angle(want) > .004; }
    private static double angle(Quaternionf q) { return 2 * Math.acos(Math.min(1, Math.abs(q.w))); }
    public void reset() { want.identity(); }
    public void snap() { now.set(want); inverse.set(now).conjugate(); }

    /** Turns as if the model were a ball under the mouse: right and up are the camera's axes, angles in degrees. */
    public void drag(double right, double down, double[] rightAxis, double[] upAxis) {
        Quaternionf q = new Quaternionf().rotateAxis((float) Math.toRadians(right), (float) upAxis[0], (float) upAxis[1], (float) upAxis[2])
                .mul(new Quaternionf().rotateAxis((float) Math.toRadians(down), (float) rightAxis[0], (float) rightAxis[1], (float) rightAxis[2]));
        want.premul(q).normalize();
    }
    public void step(double dt) {
        now.slerp(want, (float) (1 - Math.exp(-22 * dt)));
        if (Math.abs(now.dot(want)) > .9999995f) now.set(want);
        now.normalize(); inverse.set(now).conjugate();
    }

    // Ry(-yaw) turns rest axes into world axes
    private void yawed(double x, double y, double z) { v.set(x * cos - z * sin, y, x * sin + z * cos); }
    private void unyawed(double x, double y, double z) { v.set(x * cos + z * sin, y, -x * sin + z * cos); }

    /** Middle of the model in the world. */
    public void centre(double[] out) { yawed(cx, cy, cz); out[0] = v.x + ox; out[1] = v.y + oy; out[2] = v.z + oz; }
    public void toWorld(double[] p) {
        yawed(p[0] - cx, p[1] - cy, p[2] - cz); now.transform(v);
        double a = v.x, b = v.y, c = v.z; yawed(cx, cy, cz);
        p[0] = a + v.x + ox; p[1] = b + v.y + oy; p[2] = c + v.z + oz;
    }
    /** Inverse of toWorld, for the start of a ray. */
    public void toRest(double[] p) {
        yawed(cx, cy, cz); double mx = v.x + ox, my = v.y + oy, mz = v.z + oz;
        inverse.transform(v.set(p[0] - mx, p[1] - my, p[2] - mz)); unyawed(v.x, v.y, v.z);
        p[0] = v.x + cx; p[1] = v.y + cy; p[2] = v.z + cz;
    }
    /** The same for a direction. */
    public void dirToRest(double[] d) { inverse.transform(v.set(d[0], d[1], d[2])); unyawed(v.x, v.y, v.z); d[0] = v.x; d[1] = v.y; d[2] = v.z; }

    /** Distance from the middle to the skin of the box along a world direction. */
    public double skin(double[] dir) {
        if (flat && !turned()) return .12;
        inverse.transform(v.set(dir[0], dir[1], dir[2])); unyawed(v.x, v.y, v.z);
        return Math.min(hx / Math.max(1e-6, Math.abs(v.x)), Math.min(hy / Math.max(1e-6, Math.abs(v.y)), hz / Math.max(1e-6, Math.abs(v.z))));
    }

    /** World matrix for drawing something that applies the yaw itself, relative to a camera position. */
    public Matrix4f matrix(double camX, double camY, double camZ) {
        yawed(cx, cy, cz); Vector3f c = new Vector3f((float) v.x, (float) v.y, (float) v.z);
        return new Matrix4f().translate((float) (ox - camX), (float) (oy - camY), (float) (oz - camZ)).translate(c).rotate(now).translate(c.negate());
    }
}
