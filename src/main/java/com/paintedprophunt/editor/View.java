package com.paintedprophunt.editor;

import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector4d;

/** The picture as it was last drawn: turns screen points into rays and world points into screen points. Screen units are GUI pixels of a w x h screen. */
public final class View {
    public final double x, y, z;
    public final int w, h;
    private final Matrix4d clip, back;
    private final Vector4d v = new Vector4d();

    /** x, y, z: position of the camera. modelView is its rotation. */
    public View(Matrix4f projection, Matrix4f modelView, double x, double y, double z, int w, int h) {
        clip = new Matrix4d(projection).mul(new Matrix4d(modelView)); back = clip.invert(new Matrix4d());
        this.x = x; this.y = y; this.z = z; this.w = w; this.h = h;
    }

    /** Unit direction of the ray through a screen point, into out. */
    public void dir(double sx, double sy, double[] out) {
        back.transform(v.set(2 * sx / w - 1, 1 - 2 * sy / h, -1, 1));
        double a = v.x / v.w, b = v.y / v.w, c = v.z / v.w, l = Math.sqrt(a * a + b * b + c * c);
        out[0] = a / l; out[1] = b / l; out[2] = c / l;
    }

    /** Screen position of a world point into out at i. False behind the camera. */
    public boolean project(double px, double py, double pz, float[] out, int i) {
        clip.transform(v.set(px - x, py - y, pz - z, 1));
        if (v.w < .02) return false;
        out[i] = (float) ((v.x / v.w + 1) / 2 * w); out[i + 1] = (float) ((1 - v.y / v.w) / 2 * h);
        return true;
    }
}
