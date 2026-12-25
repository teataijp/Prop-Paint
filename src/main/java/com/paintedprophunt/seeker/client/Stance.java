package com.paintedprophunt.seeker.client;

import com.paintedprophunt.seeker.Ballistics;
import com.paintedprophunt.seeker.Motion;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Third person posture of a seeker with the rifle. Pure maths in the pixel space of the player model: x to the body's left, y down, the
 * face towards -z, feet at y = 24. First the body and the rifle are placed, then each arm is pointed at the spot its hand holds.
 */
public final class Stance {
    /** Blocks per model pixel of a seeker. */
    public static final float UNIT = 1.5f * 0.9375f / 16;
    private static final float DEG = (float) Math.PI / 180;
    /** Places on the rifle, in its own frame (x right, y up, muzzle to -z). */
    static final Vector3f GRIP = new Vector3f(.3f, -2.2f, -5.6f), FOREND = new Vector3f(-.4f, -1.9f, -12.2f), NEAR = new Vector3f(-.6f, -3, -8.2f), HANDLE = new Vector3f(2.55f, .45f, -6.4f), AXIS = new Vector3f(0, .45f, 0);
    public static final Vector3f MUZZLE = new Vector3f(0, 0, -22.3f), PORT = new Vector3f(.9f, .9f, -9.3f);

    public static final class In {
        /** Radians, head against body and against the horizon; positive looks right and down. */
        public float yaw, pitch;
        /** Ticks since the last shot and since equipping. */
        public float shot = 1000, equip = 1000;
        /** 0..1: lying, rifle carried rather than aimed, barrel against a wall. */
        public float prone, carry, tuck;
        /** Vanilla's walk cycle, and unpaused age in ticks. */
        public float limb, stride, age;
        public float shoulderY = 2;
    }
    public final In in = new In();

    /** For a model part: position and rotation (applied z, y, x). */
    public static final class Joint { public float x, y, z, rx, ry, rz; }
    public final Joint head = new Joint(), body = new Joint(), right = new Joint(), left = new Joint(), rightLeg = new Joint(), leftLeg = new Joint();
    /** The rifle's frame in the model's pixels. */
    public final Matrix4f rifle = new Matrix4f();
    /** Root, in blocks above the model's own flip: turn about the vertical, move back and up, then tip about the feet. Degrees. */
    public float rootTurn, rootBack, rootUp, rootTip;
    /** How far each hand misses what it should hold, in pixels. For the tests. */
    public float rightMiss, leftMiss;

    private final Matrix4f tip = new Matrix4f(), untip = new Matrix4f();
    private final Matrix3f turn = new Matrix3f();
    private final Vector3f v = new Vector3f(), w = new Vector3f();

    public void solve() {
        float p = Motion.smooth(in.prone, 0, 1), k = Motion.recoil(in.shot), carry = Motion.smooth(in.carry, 0, 1), low = Motion.lowered(in.equip), lean = Motion.lean(in.shot), breath = Motion.breath(in.age);
        float step = (float) Math.sin(in.limb * 0.6662f) * in.stride, bounce = (float) Math.abs(Math.cos(in.limb * 0.6662f)) * in.stride;
        // The way the body lies: tipped forward about the feet, neck above where the feet stood, so head and eyes stay in the body's box.
        rootBack = 24 * UNIT * p; rootUp = 2 * UNIT * p; rootTip = -90 * p; 
        // A lying body turns as a whole towards the look, a standing one at the waist.
        rootTurn = 4 * p * step - p * in.yaw / DEG;
        float look = in.yaw * (1 - p);
        tip.translation(0, 24 - 2 * p, 24 * p).rotateX(90 * DEG * p).translate(0, -24, 0);
        tip.invert(untip);

        // Torso: left shoulder forward, following the look at the waist.
        float twist = (Math.clamp(look, -1.2f, 1.2f) * 0.85f + 0.55f * (1 - 0.45f * carry)) * (1 - p) - 0.06f * k * (1 - p);
        body.x = body.y = body.z = 0; body.rx = 0; body.ry = twist; body.rz = 0;
        shoulder(right, -5, twist, breath * 0.12f); shoulder(left, 5, twist, breath * 0.12f);

        // Head: the look, in a frame that may be tipped.
        turn.rotationY(look).rotateX(in.pitch - 0.05f * k);
        if (p > 0) turn.mulLocal(untip.get3x3(new Matrix3f()));
        turn.getEulerAnglesZYX(v);
        head.x = head.y = head.z = 0; head.rx = v.x; head.ry = v.y; head.rz = v.z;
        // Chin on the stock.
        if (p == 0) head.rz -= 0.10f * (1 - carry);

        // Aimed: exactly where the server lets the bullet start. Eye height 1.62 of 1.8 standing, 0.6 blocks lying.
        float eye = 24 - (float) (1.62 * 1.5 + (0.6 - 1.62 * 1.5) * p) / UNIT, drop = (float) (Ballistics.DROP + (Ballistics.DROP_PRONE - Ballistics.DROP) * p) / UNIT, side = (float) Ballistics.SIDE / UNIT;
        float c = (float) Math.cos(look), s = (float) Math.sin(look);
        float ax = -side * c, ay = eye + drop + breath * 0.10f, az = side * s, yaw = look, pitch = in.pitch + breath * 0.006f;
        // Carried: butt at the right hip, barrel up across the chest; lying, it just lies in front.
        float hip = carry * (1 - p);
        float cx = -5.4f, cy = 9.6f + bounce * 0.5f, cz = 1.2f + step * 0.5f, cyaw = -0.62f + look * 0.25f + step * 0.05f, cpitch = -0.66f + bounce * 0.05f;
        ax += (cx - ax) * hip; ay += (cy - ay) * hip; az += (cz - az) * hip; yaw += (cyaw - yaw) * hip; pitch += (cpitch - pitch) * hip;
        // Coming up from below, tipped by recoil, held back by a wall.
        ay += low * 7 * (1 - p); pitch += low * 0.9f * (1 - p);
        float tuck = Motion.smooth(in.tuck, 0, 1);
        pitch -= tuck * (p > 0.5f ? 0.25f : 0.95f) * (1 - hip); ay += tuck * 2.4f * (1 - p); 
        pitch -= 0.17f * k; yaw += lean * 0.10f; pitch += lean * (0.16f - 0.10f * p); ay += lean * 2.4f * (1 - p);
        rifle.translation(ax, ay, az).rotateY(yaw).rotateX(pitch).translate(0, 0, 1.7f * k + (p > 0 ? 0 : step * 0.25f) + tuck * 2.5f).rotateZ((float) Math.PI + 0.22f * lean - 0.30f * hip);

        // Hands. The right one leaves the grip to work the bolt.
        float work = Motion.hand(in.shot);
        handle(in.shot, w); v.set(GRIP).lerp(w, work);
        rightMiss = reach(right, rifle.transformPosition(v), -1);
        leftMiss = reach(left, rifle.transformPosition(v.set(FOREND).lerp(NEAR, p)), 1);
        rifle.mulLocal(untip);

        leg(rightLeg, -1.9f, step, p, -1); leg(leftLeg, 1.9f, -step, p, 1);
        // A steady stance instead of parade feet.
        float open = (1 - p) * (1 - in.stride) * (1 - carry);
        rightLeg.z = 1.6f * open; leftLeg.z = -1.6f * open; rightLeg.rx += 0.10f * open; leftLeg.rx -= 0.12f * open; rightLeg.ry += 0.35f * open;
    }

    /** Where the bolt handle's ball is now. */
    static Vector3f handle(float shot, Vector3f out) {
        float a = Motion.turn(shot) * Motion.BOLT_TURN * DEG, x = HANDLE.x, y = HANDLE.y - AXIS.y;
        return out.set((float) (x * Math.cos(a) - y * Math.sin(a)), (float) (x * Math.sin(a) + y * Math.cos(a)) + AXIS.y, HANDLE.z + Motion.back(shot) * Motion.BOLT_TRAVEL);
    }

    private void shoulder(Joint j, float x, float twist, float lift) {
        j.x = x * (float) Math.cos(twist); j.y = in.shoulderY - Math.max(0, lift); j.z = -x * (float) Math.sin(twist);
    }

    /** Points the arm (hand 10 px from the joint, 1 px off its axis) at a place given in the untipped frame. Returns the gap left. */
    private float reach(Joint j, Vector3f target, float off) {
        untip.transformPosition(target).sub(j.x, j.y, j.z);
        float l = target.length();
        target.div(l);
        // Point beside the target by the hand's own offset, seen from the shoulder.
        target.x -= off / Math.max(6, l); target.normalize();
        j.rx = -(float) Math.acos(Math.clamp(target.y, -1f, 1f));
        j.ry = (float) Math.atan2(-target.x, -target.z);
        j.rz = 0;
        // Upper arm slides out of the sleeve a little rather than letting go.
        float gap = l - 10, slide = Math.clamp(gap, -4, 3.2f);
        j.x += target.x * slide; j.y += target.y * slide; j.z += target.z * slide;
        return Math.abs(gap - slide);
    }

    private void leg(Joint j, float x, float step, float p, float side) {
        j.x = x; j.y = 12; j.z = 0;
        j.rx = step * 1.4f * (1 - p) - p * 0.02f; j.ry = -0.005f * side + p * side * -0.18f; j.rz = p * side * -(0.16f + 0.14f * step * side);
    }
}
