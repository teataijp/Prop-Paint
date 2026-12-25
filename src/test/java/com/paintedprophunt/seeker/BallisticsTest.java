package com.paintedprophunt.seeker;

import com.paintedprophunt.seeker.client.Stance;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Aim geometry in a world of boxes. The shooter stands at the origin and looks along +z; +x is on the left. */
public final class BallisticsTest {
    static final Vec3 EYE = new Vec3(0, 2.43, 0);
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    static Ballistics.Scene world(AABB... boxes) {
        return (from, to) -> {
            Vec3 best = null;
            for (AABB b : boxes) { Vec3 p = b.contains(from) ? from : b.clip(from, to).orElse(null); if (p != null && (best == null || p.distanceToSqr(from) < best.distanceToSqr(from))) best = p; }
            return best == null ? null : new Ballistics.Impact(best, null);
        };
    }
    static AABB box(double x0, double y0, double z0, double x1, double y1, double z1) { return new AABB(x0, y0, z0, x1, y1, z1); }
    /** Third person camera behind and above, looking at a point. */
    static float[] look(Vec3 cam, Vec3 at) { Vec3 d = at.subtract(cam).normalize(); return new float[]{(float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.asin(d.y))}; }
    static Ballistics.Shot shoot(Ballistics.Scene s, Vec3 cam, Vec3 at) { float[] l = look(cam, at); return Ballistics.solve(s, EYE, cam, l[0], l[1], false); }

    public static void main(String[] a) {
        Vec3 cam = new Vec3(0, 3.6, -4.8);
        AABB floor = box(-200, -1, -200, 200, 0, 200);

        // A button sized target, 20 blocks away: the shot arrives where the crosshair is, although the barrel is somewhere else.
        AABB button = box(-0.19, 1.38, 20, 0.19, 1.62, 20.12);
        Vec3 aim = new Vec3(0.15, 1.45, 20);
        check(shoot(world(floor, button), cam, aim).to().distanceTo(aim) < 1e-3, "tiny target hit");
        Ballistics.Shot near = shoot(world(floor, button), cam, new Vec3(0.21, 1.45, 20));
        check(near.to().z > 20.5, "a near miss passes: " + near.to());

        // Straight past a corner on the right: the camera sees the target, the barrel does not. The corner takes the bullet.
        AABB corner = box(-6, 0, 3, -0.2, 6, 3.4), target = box(-2.4, 0, 9, -1.4, 1, 10);
        Vec3 side = new Vec3(3.2, 3.4, -3.6), wish = new Vec3(-1.6, 0.6, 9);
        check(world(corner, target).first(side, wish.add(0, 0, 0.01)).point().z > 8.9, "the camera does see it");
        Ballistics.Shot c = shoot(world(floor, corner, target), side, wish);
        check(c.to().z < 3.41, "blocked by the corner, ended at " + c.to());

        // Barrel against a wall, and through a thin one: the bullet starts on this side.
        AABB wall = box(-6, 0, 1.0, 6, 6, 1.1), behind = box(-1, 0, 2, 1, 3, 3);
        Ballistics.Shot w = shoot(world(floor, wall, behind), cam, new Vec3(0, 2, 1));
        check(w.from().z < 1 && w.to().z <= 1.001, "thin wall holds: " + w);
        float[] l = look(EYE, new Vec3(0, 2, 5));
        w = Ballistics.solve(world(floor, wall, behind), EYE, EYE, l[0], l[1], false);
        check(w.to().z <= 1.001, "also in first person");
        // Diagonal: muzzle would reach around a pillar's far side.
        AABB pillar = box(-0.9, 0, 0.8, -0.1, 4, 1.6);
        w = shoot(world(floor, pillar, behind), new Vec3(1.5, 3, -4), new Vec3(-0.5, 2, 1.0));
        check(w.to().z < 1.61, "pillar beside the barrel holds");

        // Point blank: closer than the muzzle still hits what is under the crosshair, whatever the camera distance.
        AABB close = box(-0.15, 1.2, 0.9, 0.15, 1.5, 1.05); Vec3 mark = new Vec3(0, 1.35, 0.9);
        for (Vec3 from : new Vec3[]{EYE, cam}) { Ballistics.Shot p = shoot(world(floor, close), from, mark); check(p.to().distanceTo(mark) < 0.02, "point blank from " + from + ": " + p); }
        // At the own feet.
        check(shoot(world(floor), EYE, new Vec3(0, 0, 0.5)).to().y < 0.01, "own feet");
        // Things between camera and body do not count.
        Ballistics.Shot past = shoot(world(floor, button, box(-1, 3.0, -3.2, 1, 3.6, -3)), cam, aim);
        check(past.to().distanceTo(aim) < 1e-3, "nothing behind the shooter stops it");
        // Into the sky.
        Ballistics.Shot sky = Ballistics.solve(world(floor), EYE, cam, 10, -40, false);
        check(sky.impact() == null && Math.abs(sky.from().distanceTo(sky.to()) - Ballistics.RANGE) < 1e-6 && sky.dir().dot(Ballistics.direction(-40, 10)) > 0.999, "sky");
        // Blocks never let anything through, from any angle.
        java.util.Random r = new java.util.Random(5);
        AABB cover = box(-400, 0, 1.5, 400, 400, 1.6);
        for (int i = 0; i < 20000; i++) {
            float yaw = r.nextFloat() * 170 - 85, pitch = r.nextFloat() * 170 - 85; boolean prone = r.nextBoolean();
            Vec3 eye = new Vec3(0, prone ? 0.6 : 2.43, r.nextDouble()), d = Ballistics.direction(pitch, yaw), back = eye.add(0, r.nextDouble() * 0.6, 0).add(d.scale(-r.nextDouble() * 9));
            Ballistics.Shot s = Ballistics.solve(world(floor, cover), eye, back, yaw, pitch, prone);
            check(s.from().z < 1.5 && s.to().z <= 1.5001 && s.from().y > -1e-6, "leak: yaw " + yaw + " pitch " + pitch + " " + s);
        }

        // Cameras.
        for (int i = 0; i < 20000; i++) {
            float yaw = r.nextFloat() * 360 - 180, pitch = r.nextFloat() * 178 - 89;
            Vec3 d = Ballistics.direction(pitch, yaw), honest = EYE.add(0, r.nextDouble() * 0.7, 0).add(d.scale(-r.nextDouble() * 10.8));
            check(Ballistics.plausible(EYE.add(r.nextDouble() * 0.3, 0, r.nextDouble() * 0.3), honest, yaw, pitch, yaw + r.nextFloat() * 8, Math.clamp(pitch + 3, -90, 90), 0.28), "honest camera refused: yaw " + yaw + " pitch " + pitch + " " + honest);
        }
        check(!Ballistics.plausible(EYE, new Vec3(0, 3, -16), 0, 0, 0, 0, 0), "too far behind"); check(!Ballistics.plausible(EYE, new Vec3(0, 2.4, 6), 0, 0, 0, 0, 0), "in front of the body");
        check(!Ballistics.plausible(EYE, new Vec3(5, 2.6, -4), 0, 0, 0, 0, 0), "beside the boom"); check(!Ballistics.plausible(EYE, new Vec3(0, 12, -4), 0, 0, 0, 0, 0), "high above");
        check(!Ballistics.plausible(EYE, cam, 90, 0, 0, 0, 0), "looking elsewhere than the body"); check(!Ballistics.plausible(EYE, new Vec3(Double.NaN, 0, 0), 0, 0, 0, 0, 0), "not a number");
        check(!Ballistics.plausible(EYE, cam, Float.POSITIVE_INFINITY, 0, 0, 0, 0) && !Ballistics.plausible(EYE, cam, 0, 100, 0, 90, 0), "impossible angles");

        // The rifle is drawn where the bullet starts, and both hands hold it.
        for (int lying = 0; lying < 2; lying++) for (int yaw = -45; yaw <= 45; yaw += 15) for (int pitch = -75; pitch <= 75; pitch += 15) {
            if (lying == 1 && pitch > 15) continue; // into the floor
            Stance s = new Stance(); s.in.yaw = (float) Math.toRadians(yaw); s.in.pitch = (float) Math.toRadians(pitch); s.in.prone = lying; s.solve();
            Vec3 eye = new Vec3(0, lying == 1 ? 0.6 : 2.43, 0), want = Ballistics.muzzle(eye, yaw, pitch, lying == 1);
            float u = Stance.UNIT;
            // World frame of a body facing south, as the body renderer sets it up.
            Matrix4f m = new Matrix4f().rotateY((float) (Math.PI + Math.toRadians(s.rootTurn))).translate(0, s.rootUp, s.rootBack).rotateX((float) Math.toRadians(s.rootTip)).scale(-u, -u, u).translate(0, -24, 0).mul(s.rifle);
            Vector3f v = m.transformPosition(new Vector3f(Stance.MUZZLE));
            check(want.distanceTo(new Vec3(v.x, v.y, v.z)) < 0.12, "muzzle drawn at " + v + " but shoots from " + want + " (yaw " + yaw + ", pitch " + pitch + ", lying " + lying + ")");
            check(s.rightMiss < 2.5 && s.leftMiss < 5.5, "hands off the rifle: " + s.rightMiss + " " + s.leftMiss + " at yaw " + yaw + " pitch " + pitch + " lying " + lying);
        }
    }
}
