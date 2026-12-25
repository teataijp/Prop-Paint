package com.paintedprophunt.seeker;

import com.paintedprophunt.api.FormService;
import net.minecraft.world.phys.Vec3;

/**
 * Where a shot goes. The camera only says which point is under the crosshair; the bullet itself starts at the rifle, which hangs on the body.
 * The server runs this with its own body position and world; the shooter's client runs the same code for the picture.
 */
public final class Ballistics {
    private Ballistics() {}
    public static final double RANGE = 192;
    /** Rifle on the shoulder: joint relative to the eye, and from there to the muzzle along the view. */
    public static final double SIDE = 0.36, DROP = 0.42, DROP_PRONE = 0.15, LENGTH = 1.95;
    /** The camera rig: its longest boom at the seeker's size plus the collision margin, and how far its pivot may stand above and below the eye. The pivot glides between standing and prone. */
    private static final double BOOM = 11.5, PIVOT_UP = 3, PIVOT_DOWN = 2.2;
    /** A camera this far beside its place is still explained by latency. */
    private static final double SLACK = 0.9;
    private static final float ANGLE = 30;

    /** First thing on a segment. body is null for blocks and ordinary entities. */
    public record Impact(Vec3 point, FormService.Hit body) {}
    public interface Scene { /** Null when the way is free. */ Impact first(Vec3 from, Vec3 to); }
    /** from: where the bullet leaves; dir: unit; impact: what it meets, or null; to: the end of the tracer. */
    public record Shot(Vec3 from, Vec3 dir, Vec3 to, Impact impact) {}

    /** Vanilla looks sines up in a table that is off by a centimetre at a hundred blocks; a button is not much bigger. */
    public static Vec3 direction(float pitch, float yaw) {
        double p = Math.toRadians(pitch), y = Math.toRadians(yaw), c = Math.cos(p);
        return new Vec3(-Math.sin(y) * c, -Math.sin(p), Math.cos(y) * c);
    }

    public static Vec3 shoulder(Vec3 eye, float yaw, boolean prone) {
        double r = Math.toRadians(yaw);
        return eye.add(-Math.cos(r) * SIDE, -(prone ? DROP_PRONE : DROP), -Math.sin(r) * SIDE);
    }
    public static Vec3 muzzle(Vec3 eye, float yaw, float pitch, boolean prone) { return shoulder(eye, yaw, prone).add(direction(pitch, yaw).scale(LENGTH)); }

    /** May a client that stands here honestly see through this camera? moved: how far the body travels in a tick. */
    public static boolean plausible(Vec3 eye, Vec3 cam, float yaw, float pitch, float bodyYaw, float bodyPitch, double moved) {
        if (!finite(cam) || !Float.isFinite(yaw) || !Float.isFinite(pitch) || Math.abs(pitch) > 90 || Math.abs(yaw) > 1e6) return false;
        float turn = Math.abs((yaw - bodyYaw) % 360);
        if (Math.min(turn, 360 - turn) > ANGLE && Math.abs(bodyPitch) < 80 || Math.abs(pitch - bodyPitch) > ANGLE) return false;
        double slack = SLACK + Math.min(4, moved * 2);
        Vec3 c = cam.subtract(eye), d = direction(pitch, yaw);
        double flat = d.x * d.x + d.z * d.z, boom, height;
        // The boom runs backwards along the view to a pivot straight above or below the eye.
        if (flat > 0.02) { boom = -(c.x * d.x + c.z * d.z) / flat; height = c.y + d.y * boom; }
        else { boom = Math.min(BOOM, Math.max(0, -c.y * d.y)); height = c.y + d.y * boom; }
        // Along the line itself, latency along a steep view looks like boom; measured on the level it stays honest.
        if (boom * Math.sqrt(flat) < -slack || boom > BOOM + slack / Math.sqrt(Math.max(flat, 0.02)) || c.length() > BOOM + PIVOT_UP + slack) return false;
        double x = c.x + d.x * boom, z = c.z + d.z * boom, up = slack / Math.sqrt(Math.max(flat, 0.02));
        return Math.sqrt(x * x + z * z) <= slack && height <= PIVOT_UP + up && height >= -PIVOT_DOWN - up;
    }
    private static boolean finite(Vec3 v) { return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z); }

    /** The point under the crosshair. What stands between the camera and the own body does not count. */
    public static Vec3 aim(Scene s, Vec3 eye, Vec3 cam, Vec3 dir) {
        Vec3 from = cam.add(dir.scale(Math.max(0, eye.subtract(cam).dot(dir)))), to = from.add(dir.scale(RANGE));
        Impact i = s.first(from, to);
        return i == null ? to : i.point;
    }

    public static Shot solve(Scene s, Vec3 eye, Vec3 cam, float yaw, float pitch, boolean prone) {
        Vec3 dir = direction(pitch, yaw), aim = aim(s, eye, cam, dir);
        Vec3 from = clear(s, eye, muzzle(eye, yaw, pitch, prone)), d = aim.subtract(from);
        if (d.dot(dir) < 0.35) {
            // Closer than the end of the barrel, or beside it. Aiming back would turn the shot around, so it starts at the eye.
            d = aim.subtract(eye);
            if (d.dot(dir) > 0.15) from = eye; else d = dir;
        }
        d = d.normalize();
        Vec3 end = from.add(d.scale(RANGE));
        Impact hit = s.first(from, end);
        return new Shot(from, d, hit == null ? end : hit.point, hit);
    }

    /** The barrel does not reach through or around anything: where something stands between eye and muzzle the bullet starts in front of it. */
    private static Vec3 clear(Scene s, Vec3 eye, Vec3 muzzle) {
        Impact i = s.first(eye, muzzle);
        if (i == null) return muzzle;
        Vec3 v = i.point.subtract(eye);
        double l = v.length();
        return l < 0.08 ? eye : eye.add(v.scale((l - 0.06) / l));
    }

    /** 0: barrel free, 1: fully blocked. For the way the rifle is drawn. */
    public static float blocked(Scene s, Vec3 eye, float yaw, float pitch, boolean prone) {
        Vec3 m = muzzle(eye, yaw, pitch, prone);
        Impact i = s.first(eye, m);
        return i == null ? 0 : (float) (1 - i.point.distanceTo(eye) / m.distanceTo(eye));
    }
}
