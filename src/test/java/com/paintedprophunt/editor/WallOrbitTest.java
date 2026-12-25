package com.paintedprophunt.editor;

/** The editor before a picture: straight on, never behind the wall. */
public final class WallOrbitTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
    public static void main(String[] args) {
        for (int side = 0; side < 4; side++) {
            double in = side * 90, a = Math.toRadians(in), nx = Math.sin(a), nz = -Math.cos(a); // out of the wall
            Turn t = new Turn(); t.box(-.5, 0, -.5, .5, 1, .5); t.place(nx * .16, 64, nz * .16, 0); t.flat = true;
            Orbit o = new Orbit(); o.begin(in + 130, 40, 3, t.radius(), 70); o.face(in, true, t.radius(), 70);
            var wall = (com.paintedprophunt.camera.Boom.Solids) (x0, y0, z0, x1, y1, z1, out) -> out.add(nx > .5 ? -1 : nx < -.5 ? 0 : -9, 50, nz > .5 ? -1 : nz < -.5 ? 0 : -9, nx > .5 ? 0 : nx < -.5 ? 1 : 9, 80, nz > .5 ? 0 : nz < -.5 ? 1 : 9);
            o.step(.02, wall, t, 70, 1.78);
            check(Math.abs(Math.IEEEremainder(o.yaw() - in, 360)) < .01 && o.pitch() == 0 && !o.tight() && o.distance() > 1.2, "straight on: " + o.yaw() + " " + o.distance());
            for (int i = 0; i < 400; i++) {
                o.rotate(i < 200 ? 9 : -9, i % 90 < 45 ? 6 : -6); if (i % 7 == 0) o.zoom(i % 3 - 1, t);
                o.step(.02, wall, t, 70, 1.78);
                check(o.x * nx + o.z * nz > .1, "on the room's side: " + (o.x * nx + o.z * nz));
            }
        }
    }
}
