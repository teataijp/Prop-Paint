package com.paintedprophunt.remains;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Random;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/** Where and how a body of normal size starts, although it may have been a button, or sat in a crawlspace. Blocks and seconds. */
public final class Launch {
    private Launch() {}
    public static final double SPEED = 9, UP = 7;
    /** Physics parts around the torso's centre. A lying body always starts with its head towards +z, that is how Ragdollified turns it. */
    private static final AABB STANDING = new AABB(-.35, -1.1, -.35, .35, .88, .35), LYING = new AABB(-.42, -.2, -1.12, .42, .25, .88);

    public record Start(Vec3 torso, boolean lying) {}

    static AABB box(Vec3 torso, boolean lying) { return (lying ? LYING : STANDING).move(torso); }

    /**
     * Free spot nearest to the middle of the disguise. The shot came through open space, so stepping back along it is the natural way out of a niche.
     * clear: nothing solid between two points, so nobody ends up behind a wall.
     */
    public static Start place(Vec3 centre, Vec3 dir, Predicate<AABB> free, BiPredicate<Vec3, Vec3> clear) {
        for (int pass = 0; pass < 2; pass++) {
            boolean lying = pass == 1;
            Start best = null; double cost = Double.MAX_VALUE;
            for (int back = 0; back <= 6; back++) for (int up = -5; up <= 5; up++) {
                double c = back * .3 + Math.abs(up) * .22;
                if (c >= cost) continue;
                Vec3 p = centre.subtract(dir.scale(back * .3)).add(0, up * .22, 0);
                if (free.test(box(p, lying)) && clear.test(centre, p)) { best = new Start(p, lying); cost = c; }
            }
            if (best != null) return best;
        }
        return new Start(centre, true); // the solver pushes it out
    }

    /** The direction of a shot into a wall as it comes back from it; nx and nz point out of the wall. */
    public static Vec3 outward(Vec3 dir, double nx, double nz) {
        double in = dir.x * nx + dir.z * nz;
        if (in < 0) dir = dir.subtract(nx * 2 * in, 0, nz * 2 * in);
        // Along the wall it would scrape the picture: always some way into the room.
        double out = dir.x * nx + dir.z * nz;
        return (out < 0.35 ? dir.add(nx * (0.35 - out), 0, nz * (0.35 - out)) : dir).normalize();
    }

    /** Several blocks along the shot, in a high comic arc, whatever the angle of the shot. */
    public static Vec3 velocity(Vec3 dir, float yaw, long seed) {
        Random r = new Random(seed);
        double h = Math.hypot(dir.x, dir.z), x = dir.x, z = dir.z;
        if (h < .15) { double a = Math.toRadians(yaw); x = Math.sin(a); z = -Math.cos(a); h = 1; } // straight from above or below: backwards
        double s = SPEED * (.92 + .16 * r.nextDouble()) * (1 - .35 * Math.abs(dir.y)) / h, side = r.nextDouble() * 1.6 - .8;
        return new Vec3(x * s - z / h * side, UP + 4 * Math.max(0, dir.y) + r.nextDouble(), z * s + x / h * side);
    }
}
