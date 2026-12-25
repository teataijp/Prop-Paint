package com.paintedprophunt.remains;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

/** Start, launch, rest and plausibility of bodies in small worlds made of boxes. */
public final class RemainsRulesTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    static Predicate<AABB> free(AABB... solid) { return b -> { for (AABB s : solid) if (s.intersects(b)) return false; return true; }; }
    static boolean clear(Vec3 a, Vec3 b, AABB... solid) { for (AABB s : solid) if (s.contains(a) || s.clip(a, b).isPresent()) return false; return true; }
    static Vec3 slide(AABB b, Vec3 v, List<AABB> solid) {
        double[] d = {v.x, v.y, v.z};
        for (int axis : new int[]{1, 0, 2}) {
            for (AABB s : solid) {
                AABB m = b.expandTowards(axis == 0 ? d[0] : 0, axis == 1 ? d[1] : 0, axis == 2 ? d[2] : 0);
                if (!m.intersects(s)) continue;
                d[axis] = switch (axis) { case 0 -> d[0] > 0 ? s.minX - b.maxX : s.maxX - b.minX; case 1 -> d[1] > 0 ? s.minY - b.maxY : s.maxY - b.minY; default -> d[2] > 0 ? s.minZ - b.maxZ : s.maxZ - b.minZ; };
            }
            b = b.move(axis == 0 ? d[0] : 0, axis == 1 ? d[1] : 0, axis == 2 ? d[2] : 0);
        }
        return new Vec3(d[0], d[1], d[2]);
    }

    public static void main(String[] x) {
        AABB floor = new AABB(-99, -1, -99, 99, 0, 99), roof = new AABB(-99, 1, -1, 99, 2, 99);
        Vec3 north = new Vec3(0, 0, 1);

        // a 0.9 block tall humanoid on open floor stands up to its full size
        Launch.Start s = Launch.place(new Vec3(0, .45, 0), north, free(floor), (a, b) -> clear(a, b, floor));
        check(!s.lying() && s.torso().y > 1.1 && s.torso().y < 1.6, "open floor: " + s);
        // under a table one block high it starts lying down
        s = Launch.place(new Vec3(0, .25, 5), north, free(floor, roof), (a, b) -> clear(a, b, floor, roof));
        check(s.lying() && free(floor, roof).test(Launch.box(s.torso(), true)), "crawlspace: " + s);
        // a button on a wall: the body starts in front of the wall, never behind it
        AABB wall = new AABB(-99, 0, .5, 99, 99, 1.5);
        s = Launch.place(new Vec3(0, 1.5, .44), north, free(floor, wall), (a, b) -> clear(a, b, floor, wall));
        check(!s.lying() && s.torso().z < .16, "wall button: " + s);
        // a lantern under a ceiling hangs its body lower, not through the ceiling
        AABB ceiling = new AABB(-99, 3, -99, 99, 4, 99);
        s = Launch.place(new Vec3(0, 2.7, 0), north, free(floor, ceiling), (a, b) -> clear(a, b, floor, ceiling));
        check(Launch.box(s.torso(), s.lying()).maxY <= 3, "lantern: " + s);
        // enclosed completely: some answer all the same
        check(Launch.place(Vec3.ZERO, north, b -> false, (a, b) -> true).lying(), "no room at all");

        for (int seed = 0; seed < 200; seed++) for (Vec3 dir : new Vec3[]{north, new Vec3(1, 0, 0), new Vec3(-.6, -.5, .6).normalize(), new Vec3(0, -1, 0), new Vec3(0, 1, 0)}) {
            Vec3 v = Launch.velocity(dir, 40, seed);
            check(Math.hypot(v.x, v.z) > 5 && Math.hypot(v.x, v.z) < 12 && v.y >= 7 && v.y < 13, "strength " + v);
            if (Math.abs(dir.y) < .9) check((v.x * dir.x + v.z * dir.z) / Math.hypot(v.x, v.z) / Math.hypot(dir.x, dir.z) > .99, "along the shot: " + v);
        }
        check(Launch.velocity(north, 0, 5).equals(Launch.velocity(north, 0, 5)), "the same for everybody");

        // the simple body: several blocks far, on the floor, still; and never through a wall
        Vec3 v = Launch.velocity(north, 0, 3), start = new Vec3(0, 1.2, 0);
        Tumble t = new Tumble(start, v, (b, m) -> slide(b, m, List.of(floor)));
        Vec3 end = t.settle(-50);
        check(t.still && end.z > 5 && end.z < 20 && Math.abs(end.y - Tumble.HALF) < .02 && Math.abs(Math.abs(t.tilt % 180) - 90) < 2, "open field: " + end + " tilt " + t.tilt);
        AABB stop = new AABB(-99, 0, 3, 99, 9, 4);
        end = new Tumble(start, v, (b, m) -> slide(b, m, List.of(floor, stop))).settle(-50);
        check(end.z <= 3 - Tumble.HALF + 1e-6 && end.z > -4, "wall: " + end);
        check(new Tumble(start, v, (b, m) -> m).settle(-64).y <= -64, "bottomless pit ends");

        // plausibility of what a client claims
        AABB play = new AABB(-20, -5, -30, 20, 20, 30);
        check(ok(new Vec3(1, .2, 11), start, v, play) && ok(new Vec3(-1, .2, -1.5), start, v, play) && ok(new Vec3(0, -4, 6), start, v, play), "honest places");
        check(!ok(new Vec3(0, .2, -14), start, v, play), "far behind the shooter's side"); check(!ok(new Vec3(17, .2, 4), start, v, play), "far beside the shot");
        check(!ok(new Vec3(0, 12, 4), start, v, play), "on a roof"); check(!ok(new Vec3(0, .2, 60), start, v, null), "too far"); check(!ok(new Vec3(0, .2, 34), start, v, play), "outside the play area");
        check(!ok(new Vec3(Double.NaN, .2, 4), start, v, play) && !ok(new Vec3(0, Double.POSITIVE_INFINITY, 4), start, v, null), "no number");
        Rest good = Rest.lying(new Vec3(0, .2, 8), 0, 1);
        check(good.sound(), "own pose"); check(Math.abs(good.parts()[Rest.STRIDE + 2] - .625) < 1e-4 && Math.abs(good.parts()[Rest.STRIDE + 1]) < 1e-4, "head points along the flight, level");
        float[] p = good.parts().clone(); p[Rest.STRIDE] = 3; check(!Settle.plausible(new Rest(good.torso(), p), start, v, play), "torn off head");
        p = good.parts().clone(); p[4] = 40; check(!Settle.plausible(new Rest(good.torso(), p), start, v, play), "no rotation");
        p = good.parts().clone(); p[20] = Float.NaN; check(!Settle.plausible(new Rest(good.torso(), p), start, v, play), "NaN in a limb");
    }
    static boolean ok(Vec3 at, Vec3 start, Vec3 v, AABB play) { return Settle.plausible(Rest.lying(at, 0, 1), start, v, play); }
}
