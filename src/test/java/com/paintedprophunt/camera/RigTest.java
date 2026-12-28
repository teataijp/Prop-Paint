package com.paintedprophunt.camera;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

public final class RigTest {
    record Cell(int x, int y, int z) {}
    /** Unit voxels plus free boxes. */
    static final class World implements Boom.Solids {
        final Set<Cell> cells = new HashSet<>(); final Boom.Boxes extra = new Boom.Boxes();
        void fill(int x0, int y0, int z0, int x1, int y1, int z1) { for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) cells.add(new Cell(x, y, z)); }
        @Override public void collect(double x0, double y0, double z0, double x1, double y1, double z1, Boom.Boxes out) {
            for (int x = (int) Math.floor(x0); x <= Math.floor(x1); x++) for (int y = (int) Math.floor(y0); y <= Math.floor(y1); y++) for (int z = (int) Math.floor(z0); z <= Math.floor(z1); z++)
                if (cells.contains(new Cell(x, y, z))) out.add(x, y, z, x + 1, y + 1, z + 1);
            for (int i = 0; i < extra.n; i++) { double[] v = extra.v; int j = i * 6; if (v[j] < x1 && v[j + 3] > x0 && v[j + 1] < y1 && v[j + 4] > y0 && v[j + 2] < z1 && v[j + 5] > z0) out.add(v[j], v[j + 1], v[j + 2], v[j + 3], v[j + 4], v[j + 5]); }
        }
        double gap(double x, double y, double z) {
            Boom.Boxes b = new Boom.Boxes(); collect(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1, b); double m = 9;
            for (int i = 0; i < b.n; i++) { int j = i * 6; double[] v = b.v; m = Math.min(m, Math.max(Math.max(Math.max(v[j] - x, x - v[j + 3]), Math.max(v[j + 1] - y, y - v[j + 4])), Math.max(v[j + 2] - z, z - v[j + 5]))); }
            return m;
        }
    }
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
    static void near(double a, double b, double tol, String what) { check(Math.abs(a - b) <= tol, what + ": " + a + " instead of " + b); }
    static Rig.Body body(double x, double y, double z, double eye, double h, double w) { Rig.Body b = new Rig.Body(); b.x = x; b.y = y; b.z = z; b.eye = eye; b.height = h; b.width = w; return b; }
    static final double R = Boom.radius(70, 16 / 9.0);
    static void run(Rig r, World w, Rig.Body b, double[] back, double seconds) { for (double t = 0; t < seconds; t += 1 / 60.0) r.step(w, b, back[0], back[1], back[2], R, 1 / 60.0); }
    static double[] dir(double yaw, double pitch) { double c = Math.cos(pitch); return new double[]{Math.sin(yaw) * c, Math.sin(pitch), Math.cos(yaw) * c}; }

    /** The free camera: nothing lets it through at any frame rate, it slides along walls, and it says so when something closes around it. */
    static void drift() {
        World room = new World(); room.fill(-6, -1, -6, 6, -1, 6); room.fill(-6, 5, -6, 6, 5, 6);
        for (int i = -6; i <= 6; i++) { room.fill(i, 0, -6, i, 4, -6); room.fill(i, 0, 6, i, 4, 6); room.fill(-6, 0, i, -6, 4, i); room.fill(6, 0, i, 6, 4, i); }
        room.fill(2, 0, 2, 2, 4, 2); room.extra.add(-3, 0, -4, -2.95, 5, 4); room.extra.add(-5, 2, -5, 5, 2.02, -3);
        Drift d = new Drift(); Random rnd = new Random(7); double far = 0;
        for (double dt : new double[]{1 / 240.0, 1 / 60.0, 1 / 12.0, 0.1}) {
            d.start(0, 1.5, 0); double[] w = {0, 0, 0};
            for (int i = 0; i < 6000; i++) {
                if (i % 25 == 0) { double[] n = dir(rnd.nextDouble() * 6.3, rnd.nextDouble() * 3 - 1.5); w = n; }
                double[] was = d.at.clone(); check(d.step(room, w[0], w[1], w[2], R, dt), "never buried by its own flight");
                check(room.gap(d.at[0], d.at[1], d.at[2]) > R - 0.03, "near plane clear of walls: " + room.gap(d.at[0], d.at[1], d.at[2]));
                check(Math.abs(d.at[0]) < 6 && Math.abs(d.at[2]) < 6 && d.at[1] > 0 && d.at[1] < 5, "stays in the room"); check(!(was[0] < -3 && d.at[0] > -2.95 || was[0] > -2.95 && d.at[0] < -3) || Math.abs(was[2]) > 4, "thin wall holds");
                far = Math.max(far, Math.abs(d.at[0] - was[0]));
            }
        }
        check(far > 0.5, "it does move fast");
        d.start(0, 1.5, 0); for (int i = 0; i < 120; i++) d.step(room, .7071, 0, .7071, R, 1 / 60.0);
        check(d.at[0] > 4 || d.at[2] > 4, "slides along what is in the way"); d.start(.5, 1.5, .5); for (int i = 0; i < 30; i++) d.step(room, 0, 1, 0, R, 1 / 60.0); double y = d.at[1]; check(y > 3, "rises");
        for (int i = 0; i < 60; i++) d.step(room, 0, 0, 0, R, 1 / 60.0); check(Math.abs(d.v[1]) < 1e-3, "comes to rest");
        room.fill((int) Math.floor(d.at[0]), (int) Math.floor(d.at[1]), (int) Math.floor(d.at[2]), (int) Math.floor(d.at[0]), (int) Math.floor(d.at[1]), (int) Math.floor(d.at[2])); check(!d.step(room, 1, 0, 0, R, 1 / 60.0), "a block placed over the camera is noticed");
    }

    public static void main(String[] a) {
        double[] back = {0, 0, 1}, p = new double[3];
        World floor = new World(); floor.fill(-20, -1, -20, 20, -1, 20);
        Rig.Body man = body(0.5, 0, 0.5, 1.62, 1.8, 0.6);

        // Zoom: smooth both ways, first person at the inward end, comes back out.
        Rig r = new Rig(true); r.step(floor, man, 0, 0, 1, R, 1 / 60.0);
        near(r.distance(), 4, 0.01, "starts in third person"); check(!r.firstPerson(), "body visible in third person");
        r.zoom(2); double before = r.distance(); run(r, floor, man, back, 1 / 60.0); check(r.distance() > before && r.distance() < 6, "zoom out is animated");
        run(r, floor, man, back, 2); near(r.distance(), 6.2, 0.01, "zoom out arrives");
        r.zoom(-50); run(r, floor, man, back, 1.5); check(r.firstPerson() && r.notch() == 0, "inward limit is first person");
        r.place(floor, man, 0, 0, 1, R, p); near(p[0], 0.5, 1e-6, "eye x"); near(p[1], 1.62, 1e-6, "eye y"); near(p[2], 0.5, 1e-6, "eye z");
        r.zoom(1); run(r, floor, man, back, 1.5); check(!r.firstPerson() && r.distance() > 1.4, "scroll out returns to third person");
        r.zoom(50); check(r.notch() == Rig.MAX, "outer limit");
        Rig pin = new Rig(true); pin.pinToEyes(true); run(pin, floor, man, back, 1 / 60.0); check(pin.firstPerson() && pin.distance() == 0, "pinned from the first frame");
        pin.zoom(5); run(pin, floor, man, back, 1); check(pin.firstPerson() && pin.notch() == 0, "the wheel does not leave the eyes"); pin.pinToEyes(false); run(pin, floor, man, back, 2); near(pin.distance(), 4, 0.01, "chosen zoom is back after pinning");

        // A wall pushes at once, recovery is smooth, the chosen zoom stays.
        World wall = new World(); wall.fill(-20, -1, -20, 20, -1, 20); wall.fill(-5, 0, 3, 5, 6, 3);
        r = new Rig(true); r.step(floor, man, 0, 0, 1, R, 1 / 60.0);
        r.step(wall, man, 0, 0, 1, R, 1 / 60.0); check(r.distance() < 2.5, "pushed in within one frame");
        r.place(wall, man, 0, 0, 1, R, p); check(wall.gap(p[0], p[1], p[2]) >= R - 0.02, "near plane outside the wall");
        run(r, floor, man, back, 0.05); check(r.distance() < 2.5, "no pop on recovery"); run(r, floor, man, back, 2); near(r.distance(), 4, 0.01, "zoom restored"); check(r.notch() == Rig.DEFAULT, "chosen zoom unchanged");

        drift();

        // Back against the wall: first person while squeezed, third person again afterwards.
        World close = new World(); close.fill(-20, -1, -20, 20, -1, 20); close.fill(-5, 0, 1, 5, 6, 1);
        run(r, close, man, back, 1); check(r.firstPerson(), "squeezed view hides the own body"); check(r.notch() == Rig.DEFAULT, "squeeze keeps the zoom");
        run(r, floor, man, back, 2); check(!r.firstPerson(), "squeeze ends");

        // A thin post between two rays would slip through vanilla's eight rays; the swept cube finds it.
        World post = new World(); post.extra.add(0.45, 0, 2.5, 0.47, 3, 2.52);
        near(new Boom().sweep(post, 0.5, 1.5, 0.5, 0, 0, 1, 5, R), 2 - R - 0.01, 1e-6, "thin post");
        // Sliding along a wall closer than the radius is allowed, moving into it is not.
        World side = new World(); side.fill(1, -3, -9, 1, 5, 9);
        near(new Boom().sweep(side, 0.95, 1, 0, 0, 0, 1, 6, R), 6, 0, "slide"); check(new Boom().sweep(side, 0.95, 1, 0, 1, 0, 0, 6, R) < 0.06, "into the wall");
        double[] q = {0.95, 1, 0}; new Boom().clear(side, q, R); near(q[0], 1 - R, 1e-3, "pivot kept clear");
        World gap = new World(); gap.extra.add(-5, -1, -5, 5, 0, 5); gap.extra.add(-5, 0.2, -5, 5, 1, 5);
        q = new double[]{0, 0.03, 0}; new Boom().clear(gap, q, R); check(q[1] > 0.06 && q[1] < 0.14, "centred in a narrow gap: " + q[1]);

        // Every form in a cluttered room from every side: camera and near plane never inside anything, never behind a sealed wall.
        World room = new World(); room.fill(-6, -1, -6, 6, 5, 6);
        for (int x = -5; x <= 5; x++) for (int y = 0; y <= 4; y++) for (int z = -5; z <= 5; z++) room.cells.remove(new Cell(x, y, z));
        Random rnd = new Random(5);
        for (int i = 0; i < 60; i++) { int x = rnd.nextInt(11) - 5, z = rnd.nextInt(11) - 5; if (Math.abs(x) + Math.abs(z) > 2) room.fill(x, 0, z, x, rnd.nextInt(5), z); }
        double[][] forms = {{0.06, 0.12, 0.3}, {0.8, 0.9, 0.3}, {0.5, 1, 0.98}, {2.43, 2.7, 0.9}, {0.6, 0.9, 0.9}, {2.6, 4, 4}};
        for (double[] f : forms) for (int i = 0; i < 1500; i++) {
            Rig.Body b = body(0.5, 0, 0.5, f[0], f[1], f[2]); b.hanging = i % 7 == 0 && f[1] < 0.5; if (b.hanging) b.y = 4;
            double[] d = dir(rnd.nextDouble() * 6.3, rnd.nextDouble() * 2.8 - 1.4);
            Rig g = new Rig(i % 3 > 0); g.zoom(rnd.nextInt(6)); g.step(room, b, d[0], d[1], d[2], R, 0.02); g.place(room, b, d[0], d[1], d[2], R, p);
            check(Math.abs(p[0]) < 7 && p[0] > -5 && p[0] < 6 && p[1] > 0 && p[1] < 5 && p[2] > -5 && p[2] < 6, "outside the sealed room");
            check(room.gap(p[0], p[1], p[2]) > R - 0.03, "clipping: form " + f[1] + " gap " + room.gap(p[0], p[1], p[2]));
        }

        // Forms: change is smooth, bigger bodies stand further away, the pivot clears the top of the body.
        r = new Rig(true); Rig.Body cube = body(0.5, 0, 0.5, 0.5, 1, 0.98); r.step(floor, cube, 0, 0, 1, R, 0.02); r.place(floor, cube, 0, 0, 1, R, p);
        check(p[1] > 1.1, "crosshair passes above a cube");
        Rig.Body ghast = body(0.5, 0, 0.5, 2.6, 4, 4); double y = p[1]; r.step(floor, ghast, 0, 0, 1, R, 1 / 60.0); r.place(floor, ghast, 0, 0, 1, R, p); check(p[1] - y < 1.2, "no jump on transform");
        run(r, floor, ghast, back, 3); check(r.distance() > 5, "further from a ghast");
        r = new Rig(false); r.zoom(-50); run(r, floor, man, back, 1); check(!r.firstPerson() && r.distance() > 1, "spectators stay in third person");

        // Reach ball.
        near(ViewMath.exit(0, 0, 4, 0, 0, -1, 4.5), 8.5, 1e-9, "a long boom adds no reach"); near(ViewMath.exit(0, 0, 0, 1, 0, 0, 4.5), 4.5, 1e-9, "from the eye");
        check(ViewMath.exit(9, 0, 4, 0, 0, -1, 4.5) < 0, "ray passes the reach ball");

        // Follow order.
        List<String> l = List.of("a", "b", "c");
        check(ViewMath.cycle(l, "c", 2, 1).equals("a") && ViewMath.cycle(l, "a", 0, -1).equals("c"), "wraps both ways");
        check(ViewMath.cycle(List.of("a", "c"), "b", 1, 0).equals("c") && ViewMath.cycle(List.of("a"), "b", 1, 0).equals("a") && ViewMath.cycle(List.<String>of(), "b", 1, 1) == null, "vanished target");
    }
}
