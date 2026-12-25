package com.paintedprophunt.seeker.client;

import com.paintedprophunt.seeker.Motion;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** First person counterpart of Stance, driven by the same inputs and the same Motion. Camera space: x right, y up, -z ahead, blocks. */
public final class HandView {
    static final float SCALE = 0.060f, ARM = 0.044f;
    private static final float DEG = (float) Math.PI / 180;

    public final Matrix4f rifle = new Matrix4f();
    /** Where each fist is, and the unit direction from there to the elbow. */
    public final Vector3f right = new Vector3f(), left = new Vector3f(), rightArm = new Vector3f(), leftArm = new Vector3f();
    /** 0..1 lying down or getting up right now, and how far the view turned lately in degrees. */
    public float shift, swayX, swayY;

    public void solve(Stance.In in) {
        float k = Motion.recoil(in.shot), carry = Motion.smooth(in.carry, 0, 1), low = Motion.lowered(in.equip), lean = Motion.lean(in.shot), breath = Motion.breath(in.age), tuck = Motion.smooth(in.tuck, 0, 1), p = Motion.smooth(in.prone, 0, 1);
        float phase = in.limb * 0.6662f, step = (float) Math.sin(phase) * in.stride, bounce = (float) Math.abs(Math.cos(phase)) * in.stride;
        float x = 0.46f, y = -0.335f, z = -0.40f, rx = 5.5f, ry = 14.5f, rz = 3;
        y += breath * 0.0045f; rx += breath * 0.35f;
        x += step * 0.012f * (1 + carry); y -= bounce * 0.010f * (1 + carry * 1.5f); rz += step * 0.8f;
        // Crawling: the elbows push in turn.
        x += p * step * 0.03f; rz += p * step * 4; y += p * 0.02f;
        // Carried across the chest while running or while there is nothing to shoot yet.
        x -= carry * 0.02f; y -= carry * 0.07f; z += carry * 0.02f; ry += carry * 30; rx += carry * 12; rz += carry * 13;
        // Shot: straight back, up, and down again.
        z += k * 0.13f; y += k * 0.012f; rx += k * 8.5f; rz -= k * 2.5f;
        // Bolt work: rolled over so that the open breech faces the eye.
        x -= lean * 0.07f; y += lean * 0.055f; z += lean * 0.03f; rz += lean * 17; rx += lean * 5; ry += lean * 7;
        float jerk = Motion.smooth(in.shot, 14, 16) * (1 - Motion.smooth(in.shot, 16, 19)) - 0.7f * Motion.smooth(in.shot, 25, 27.5f) * (1 - Motion.smooth(in.shot, 27.5f, 31));
        z += jerk * 0.03f; rx += jerk * 1.6f;
        y -= low * 0.55f; rx -= low * 32; rz += low * 12;
        z += tuck * 0.22f; y -= tuck * 0.05f; rx += tuck * 34; ry += tuck * 6;
        y -= shift * 0.10f; rz += shift * 7; rx -= shift * 5;
        ry -= swayX * 0.22f; rx += swayY * 0.18f; x -= swayX * 0.0012f; y += swayY * 0.0010f;
        rifle.translation(x, y, z).rotateY(ry * DEG).rotateX(rx * DEG).rotateZ(rz * DEG).scale(SCALE);

        float work = Motion.hand(in.shot);
        Stance.handle(in.shot, right);
        right.lerp(Stance.GRIP, 1 - work);
        // Over the rifle in an arc, not through it.
        right.y += (float) Math.sin(Math.PI * work) * 0.8f; right.x += (float) Math.sin(Math.PI * work) * 0.9f;
        rifle.transformPosition(right); rifle.transformPosition(left.set(-.5f, -2.7f, -13.4f));
        rightArm.set(0.34f + 0.66f * work, -0.80f + 0.20f * work, 0.62f - 0.28f * work).normalize();
        leftArm.set(-0.42f, -0.86f, 0.52f).normalize();
    }
}
