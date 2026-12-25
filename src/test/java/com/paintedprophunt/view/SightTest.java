package com.paintedprophunt.view;

import com.paintedprophunt.client.FormMesh;
import org.joml.Vector3f;

import java.util.*;

/** The sampler in small scenes whose answer is known, its error measured on slivers, and its cost. Run with "table" for the numbers in docs/VISIBILITY.md. */
public final class SightTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    /** Blocks by position; everything else is air. */
    static final class Scene implements Rays.Grid {
        final Map<Long, Quads> blocks = new HashMap<>(); final Set<Long> glass = new HashSet<>();
        static long key(int x, int y, int z) { return (x & 0x1FFFFFL) << 42 | (y & 0x1FFFFFL) << 21 | z & 0x1FFFFFL; }
        Scene put(int x, int y, int z, Quads q) { blocks.put(key(x, y, z), q); return this; }
        Scene fill(int x0, int y0, int z0, int x1, int y1, int z1, Quads q) { for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) put(x, y, z, q); return this; }
        @Override public Quads at(int x, int y, int z) { return blocks.get(key(x, y, z)); }
        @Override public boolean culled(int x, int y, int z, int s) { return glass.contains(key(x, y, z)) && glass.contains(key(x + (s == 4 ? -1 : s == 5 ? 1 : 0), y + (s == 0 ? -1 : s == 1 ? 1 : 0), z + (s == 2 ? -1 : s == 3 ? 1 : 0))); }
    }
    static double[] box(double... b) { return b; }
    static Quads cube(double x, double y, double z) { return Quads.boxes(box(x, y, z, x + 1, y + 1, z + 1)); }
    static Sight.Eye eye(double x, double y, double z, double tx, double ty, double tz) {
        Sight.Eye e = new Sight.Eye(); e.set(x, y, z, 70, 16 / 9.); double dx = tx - x, dy = ty - y, dz = tz - z; e.look(Math.toDegrees(Math.atan2(-dx, dz)), -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)))); return e;
    }
    /** Frames out of n in which the body was seen. */
    static int frames(int n, Sight s, Sight.Eye e, Quads body, Rays r) { int k = 0; for (int i = 0; i < n; i++) if (s.look(e, body, r, Sight.QUIET)) k++; return k; }

    static final Quads FENCE = Quads.boxes(box(.375, 0, .375, .625, 1, .625), box(0, .375, .4375, .375, .5625, .5625), box(.625, .375, .4375, 1, .5625, .5625), box(0, .75, .4375, .375, .9375, .5625), box(.625, .75, .4375, 1, .9375, .5625));

    public static void main(String[] a) {
        eyes(); hidden(); gaps(); small(); glass(); edge(); bodies(); lingering();
        boolean table = a.length > 0;
        slivers(table); if (table) cost(); 
    }

    static void eyes() {
        Sight.Eye e = eye(3, 4, 5, 9, 1, 11);
        double l = Math.sqrt(81); check(Math.abs(e.fx - 6 / l) < 1e-9 && Math.abs(e.fy + 3 / l) < 1e-9, "forward");
        check(Math.abs(e.fx * e.rx + e.fy * e.ry + e.fz * e.rz) < 1e-9 && Math.abs(e.fx * e.ux + e.fy * e.uy + e.fz * e.uz) < 1e-9 && e.uy > 0, "right angles");
        // right = forward x up
        check(Math.abs(e.fy * e.uz - e.fz * e.uy - e.rx) < 1e-9 && Math.abs(e.fx * e.uy - e.fy * e.ux - e.rz) < 1e-9, "handedness");
        check(e.sees(9, 1, 11, .5, 100) && !e.sees(-3, 7, -1, .5, 100) && !e.sees(9, 1, 11, .5, 5), "ball");
    }

    /** Nothing may leak: no face shared with a neighbour, no edge, no corner, near the origin and far away from it. */
    static void hidden() {
        for (int o : new int[]{0, 5000, -20000}) {
            Scene w = new Scene().fill(o - 6, 0, 6, o + 6, 6, 6, Quads.FULL); Rays r = new Rays(w); Random n = new Random(1);
            Sight s = new Sight(); Quads body = cube(o, 1, 8);
            for (int i = 0; i < 4000; i++) check(!s.look(eye(o + n.nextDouble() * 6 - 3, 1 + n.nextDouble() * 3, n.nextDouble() * 3, o + .5, 1.5, 8.5), body, r, 32), "behind a wall at " + o);
            // enclosed on all sides, seen from everywhere
            w = new Scene().fill(o - 1, -1, -1, o + 1, 1, 1, Quads.FULL); w.blocks.remove(Scene.key(o, 0, 0)); r = new Rays(w); s = new Sight(); body = cube(o, 0, 0);
            for (int i = 0; i < 8000; i++) { double u = n.nextDouble() * 6.3, v = n.nextDouble() * 3.1 - 1.5, d = 3 + n.nextDouble() * 20; check(!s.look(eye(o + .5 + d * Math.cos(u) * Math.cos(v), .5 + d * Math.sin(v), .5 + d * Math.sin(u) * Math.cos(v), o + .5, .5, .5), body, r, 32), "enclosed at " + o); }
            // in a row of blocks only the front is open, and only from the front
            w.blocks.remove(Scene.key(o, 0, -1)); r = new Rays(w); s = new Sight();
            check(frames(50, s, eye(o + .5, .5, -6, o + .5, .5, .5), body, r) == 50, "open front");
            for (int i = 0; i < 4000; i++) { s.away(); check(!s.look(eye(o + .5 + n.nextDouble() * 8 - 4, .5 + n.nextDouble() * 8 - 4, 4 + n.nextDouble() * 5, o + .5, .5, .5), body, r, 32), "from behind"); }
        }
    }

    static void gaps() {
        Rays r = new Rays(new Scene().fill(-8, 0, 4, 8, 3, 4, FENCE));
        check(frames(60, new Sight(), eye(.5, 1.5, 0, .5, .5, 8), cube(0, 0, 8), r) == 60, "through a fence");
        // a slit of 1/16 between two wide boards, a body one block behind it
        Quads left = Quads.boxes(box(0, 0, 0, .46875, 1, 1)), right = Quads.boxes(box(.53125, 0, 0, 1, 1, 1));
        Scene w = new Scene().fill(-9, 0, 4, 9, 4, 4, Quads.FULL); for (int y = 0; y < 5; y++) w.put(0, y, 4, Quads.boxes(box(0, 0, 0, .46875, 1, 1), box(.53125, 0, 0, 1, 1, 1)));
        check(frames(120, new Sight(), eye(.5, 1.5, 0, .5, .5, 6), cube(0, 0, 6), new Rays(w)) == 120, "through a slit");
        check(left.n == 6 && right.n == 6, "boards");
        // stair: the lower half in front hides only the lower half
        w = new Scene().fill(-9, 0, 4, 9, 0, 4, Quads.boxes(box(0, 0, 0, 1, .5, 1)));
        check(frames(60, new Sight(), eye(.5, .6, 0, .5, .5, 6), cube(0, 0, 6), new Rays(w)) == 60, "over a slab");
        w = new Scene().fill(-9, 0, 4, 9, 0, 4, Quads.boxes(box(0, 0, 0, 1, .5, 1)));
        check(frames(300, new Sight(), eye(.5, .3, 0, .5, .3, 6), Quads.boxes(box(0, 0, 5, 1, .1, 6)), new Rays(w)) == 0, "behind a slab");
    }

    static void small() {
        Quads button = Quads.boxes(box(.3125, 1.375, 9.875, .6875, 1.625, 10)); Scene w = new Scene().fill(-5, 0, 10, 5, 5, 10, Quads.FULL);
        for (double d : new double[]{2, 10, 60, 120}) check(frames(60, new Sight(), eye(.5, 1.6, 10 - d, .5, 1.5, 10), button, new Rays(w)) == 60, "button from " + d);
        check(frames(300, new Sight(), eye(.5, 1.5, 16, .5, 1.5, 10), button, new Rays(w)) == 0, "button from behind the wall");
        w.fill(-5, 0, 5, 5, 5, 5, Quads.FULL).put(0, 1, 5, FENCE);
        check(frames(60, new Sight(), eye(.7, 1.65, 0, .5, 1.5, 10), button, new Rays(w)) == 60, "button through a fence in a window");
    }

    /** Pane quads with an opaque border one sixteenth wide. */
    static Quads pane() {
        BitSet m = new BitSet(256); for (int i = 0; i < 16; i++) { m.set(i); m.set(240 + i); m.set(i * 16); m.set(i * 16 + 15); }
        List<FormMesh.Surface> l = new ArrayList<>(); for (FormMesh.Surface s : Quads.mesh(box(0, 0, 0, 1, 1, 1)).surfaces) l.add(new FormMesh.Surface(s.id(), s.name(), 16, 16, s.a(), s.b(), s.c(), s.d(), s.normal(), false, m, null));
        return Quads.of(new FormMesh(l));
    }
    static void glass() {
        Scene w = new Scene().fill(-5, 0, 4, 5, 5, 4, pane());
        check(frames(60, new Sight(), eye(.5, 1.5, 0, .5, 1.5, 8), cube(0, 1, 8), new Rays(w)) == 60, "behind glass");
        Quads thin = Quads.boxes(box(.99, 1.4, 5.05, 1.01, 1.6, 5.06));
        check(frames(200, new Sight(), eye(1, 1.5, 0, 1, 1.5, 5), thin, new Rays(w)) == 0, "behind the frame of the pane");
        // slanting through the side between two panes, where it has a border: that side is only drawn when the panes are not joined
        thin = Quads.boxes(box(3.72, 1.4, 6, 3.74, 1.6, 6.002));
        check(frames(200, new Sight(), eye(-4.67, 1.5, 0, 3.73, 1.5, 6), thin, new Rays(w)) == 0, "behind the side of a single pane");
        for (int x = -5; x <= 5; x++) for (int y = 0; y <= 5; y++) w.glass.add(Scene.key(x, y, 4));
        check(frames(60, new Sight(), eye(-4.67, 1.5, 0, 3.73, 1.5, 6), thin, new Rays(w)) == 60, "no side between joined panes");
        // a flower is only where its texture is
        BitSet none = new BitSet(256), dot = new BitSet(256); dot.set(8 * 16 + 3);
        for (BitSet m : new BitSet[]{none, dot}) {
            FormMesh f = new FormMesh(List.of(new FormMesh.Surface(1, "f", 16, 16, new Vector3f(0, 1, 5), new Vector3f(0, 0, 5), new Vector3f(1, 0, 5), new Vector3f(1, 1, 5), new Vector3f(0, 0, 1), true, m, null)));
            Sight s = new Sight(); check(frames(60, s, eye(.5, .5, 0, .5, .5, 5), Quads.of(f), new Rays(new Scene())) == (m == dot ? 60 : 0), "texels");
            if (m == dot) check(s.px > 3 / 16. && s.px < 4 / 16. && s.py < 1 - 8 / 16. && s.py > 1 - 9 / 16., "seen where it is opaque: " + s.px + " " + s.py);
        }
    }

    static void edge() {
        Rays r = new Rays(new Scene()); Sight.Eye e = eye(0, 0, 0, 0, 0, 10); // looks along +z, right is -x
        double w = 10 * e.tx;
        check(frames(200, new Sight(), e, Quads.boxes(box(11 * e.tx + .01, -.5, 10, 11 * e.tx + 1, .5, 11)), r) == 0, "off the screen");
        check(frames(200, new Sight(), e, Quads.boxes(box(w - .1, -.5, 10, w + .9, .5, 11)), r) >= 199, "a tenth inside the screen");
        check(frames(100, new Sight(), e, cube(-.5, -.5, -8), r) == 0, "behind the camera");
        e.set(0, 0, 0, 30, 1); check(frames(100, new Sight(), e, cube(5, 0, 10), r) == 0, "zoomed in");
    }

    static void bodies() {
        Rays r = new Rays(new Scene()); int[] asked = {0}; Quads screen = Quads.boxes(box(-1, 0, 4, 2, 3, 4.2)), body = cube(0, 1, 8);
        r.add(() -> { asked[0]++; return screen; }, .5, 1.5, 4, 2.5); check(frames(200, new Sight(), eye(.5, 1.5, 0, .5, 1.5, 8), body, r) == 0 && asked[0] > 0, "behind another disguise");
        r.clear(); asked[0] = 0; r.add(() -> { asked[0]++; return screen; }, 30, 1.5, 4, 2.5); check(frames(20, new Sight(), eye(.5, 1.5, 0, .5, 1.5, 8), body, r) == 20 && asked[0] == 0, "far off body costs nothing");
        // yaw turns clockwise from above: the south face goes west
        Quads q = Quads.of(Quads.mesh(box(-.1, 0, 1, .1, 1, 2)), 90, 10, 0, 0); check(q.box[0] > 7.9 && q.box[3] < 9.1 && Math.abs(q.box[2] + .1) < 1e-6, "turned with yaw");
    }

    /** Once covered, a body is gone in the same frame. */
    static void lingering() {
        Scene w = new Scene(); Rays r = new Rays(w); Sight s = new Sight(); Sight.Eye e = eye(.5, 1.5, 0, .5, 1.5, 8); Quads b = cube(0, 1, 8);
        for (int i = 0; i < 200; i++) { w.blocks.clear(); check(s.look(e, b, r, 32), "open"); r.cast = 0; s.look(e, b, r, 32); check(r.cast <= 3, "plain view is cheap: " + r.cast); w.fill(-3, 0, 4, 4, 4, 4, Quads.FULL); check(!s.look(e, b, r, 32), "shut"); }
    }

    /** A cube peeks out behind a wall by a given share of its picture while the camera sways. */
    static void slivers(boolean table) {
        Rays wallOnly = new Rays(new Scene().fill(-3, 0, 4, 3, 4, 4, Quads.FULL));
        if (table) System.out.println("share of the picture | first seen after, mean / 95 % / worst | frames missed after that | counted of 2 s, mean / worst");
        for (double share : new double[]{.5, .1, .05, .02, .01, .005, .002}) {
            int runs = 400, fps = 60, len = 120; double[] first = new double[runs], got = new double[runs]; long missed = 0, after = 0; Random n = new Random(3);
            for (int k = 0; k < runs; k++) {
                double z = 6 + n.nextDouble() * 8, phase = n.nextDouble() * 6, speed = 1 + n.nextDouble() * 4; Sight s = new Sight(); boolean[] on = new boolean[len];
                for (int i = 20 + n.nextInt(200); i > 0; i--) s.look(eye(.5, 1.5, 0, .5, 1.5, z), cube(0, 1, z), wallOnly, Sight.QUIET); // hidden for a while, no burst
                int f = -1;
                for (int i = 0; i < len; i++) {
                    double t = i / (double) fps, cx = .5 + .6 * Math.sin(phase + t * speed), cy = 1.5 + .2 * Math.sin(phase + t * speed * 1.3); double wall = z - 1.5;
                    // the edge of the wall follows, so that exactly this share of the front stays in sight
                    double edge = cx + (share - cx) * (wall - 0) / z;
                    Rays r = new Rays(new Scene()); Quads board = Quads.boxes(box(edge, -9, wall, 30, 12, wall + .001));
                    r.add(() -> board, .5, 1.5, wall, 60);
                    // only the front face, so the share is exact
                    Quads body = Quads.of(new FormMesh(Quads.mesh(box(0, 1, z, 1, 2, z + 1)).surfaces.subList(2, 3)));
                    on[i] = s.look(eye(cx, cy, 0, .5, 1.5, z), body, r, Sight.QUIET);
                    if (on[i] && f < 0) f = i;
                    if (f >= 0 && i > f) { after++; if (!on[i]) missed++; }
                }
                first[k] = f < 0 ? len : f;
                // what the ledger would count: runs of 15 frames and more
                int run = 0, sum = 0; for (int i = 0; i <= len; i++) if (i < len && on[i]) run++; else { if (run >= 15) sum += run; run = 0; }
                got[k] = sum / (double) fps;
            }
            Arrays.sort(first); Arrays.sort(got); double mean = Arrays.stream(first).average().orElse(0) / fps * 1000, p95 = first[(int) (runs * .95)] / fps * 1000, max = first[runs - 1] / fps * 1000, g = Arrays.stream(got).average().orElse(0);
            if (table) System.out.printf(Locale.ROOT, "%.1f %% | %.0f / %.0f / %.0f ms | %.2f %% | %.2f / %.2f s%n", share * 100, mean, p95, max, 100. * missed / Math.max(1, after), g, got[0]);
            if (share >= .05) check(max <= 100 && missed == 0, "share " + share + ": first " + max + " ms, missed " + missed);
            if (share >= .01) check(mean < 120 && missed <= after * .01, "share " + share + ": mean " + mean + " ms, missed " + missed + " of " + after);
        }
    }

    /** CPU time of this thread, so that a busy machine does not count. */
    static long cpu() { return java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime(); }

    /** 16 hiders in a furnished town: per frame cost of one seeker's client. */
    static void cost() {
        Random n = new Random(8); Scene w = new Scene().fill(-32, -1, -32, 32, -1, 32, Quads.FULL);
        for (int i = 0; i < 900; i++) w.put(n.nextInt(64) - 32, n.nextInt(4), n.nextInt(64) - 32, i % 3 == 0 ? FENCE : i % 7 == 0 ? pane() : Quads.FULL);
        for (int i = -32; i <= 32; i += 8) { w.fill(i, 0, -32, i, 3, 32, Quads.FULL); w.fill(-32, 0, i, 32, 3, i, Quads.FULL); }
        record Case(String name, double y, double pitchTo, Quads form) {}
        List<double[]> many = new ArrayList<>(); for (int i = 0; i < 16; i++) many.add(box(i % 4 * .25, i / 4 * .25, 0, i % 4 * .25 + .2, i / 4 * .25 + .2, .5));
        for (Object[] c : new Object[][]{{"all hidden, cubes", false, new double[][]{box(0, 0, 0, 1, 1, 1)}}, {"all hidden, 96 faces each", false, many.toArray(double[][]::new)}, {"mixed from above, cubes", true, new double[][]{box(0, 0, 0, 1, 1, 1)}}, {"mixed from above, 96 faces each", true, many.toArray(double[][]::new)}}) {
            boolean above = (boolean) c[1]; Scene v = new Scene(); v.blocks.putAll(w.blocks); if (!above) v.fill(-32, 0, -34, 32, 5, -34, Quads.FULL);
            List<FormMesh> forms = new ArrayList<>(); List<double[]> at = new ArrayList<>(); for (int i = 0; i < 16; i++) { at.add(new double[]{n.nextInt(40) - 20, 0, n.nextInt(40) - 20}); forms.add(Quads.mesh((double[][]) c[2])); }
            Rays r = new Rays(v); Sight[] s = new Sight[16]; for (int i = 0; i < 16; i++) s[i] = new Sight();
            double[] us = new double[6000]; long lines = 0, vis = 0;
            for (int f = 0; f < 12000; f++) {
                double t = f / 200.; Sight.Eye e = above ? eye(20 * Math.sin(t / 3), 34, -34, 0, 0, 0) : eye(10 * Math.sin(t / 3), 1.8, -42, 0, 1, 0); long n0 = cpu(); r.cast = 0; int hidden = 0, seen = 0;
                for (Sight x : s) if (!x.visible()) hidden++; int budget = Math.clamp(320 / Math.max(1, hidden), 8, 32);
                for (int i = 0; i < 16; i++) { double[] p = at.get(i); if (!e.sees(p[0] + .5, p[1] + .5, p[2] + .5, .9, 250)) { s[i].away(); continue; } if (s[i].look(e, Quads.of(forms.get(i), 0, p[0], p[1], p[2]), r, budget)) seen++; }
                if (f >= 6000) { us[f - 6000] = (cpu() - n0) / 1000.; lines += r.cast; vis += seen; }
            }
            Arrays.sort(us); System.out.printf(Locale.ROOT, "%s | %.1f of 16 visible | %.0f lines | %.0f / %.0f / %.0f us (mean, 95 %%, 99 %%)%n", c[0], vis / 6000., lines / 6000., Arrays.stream(us).average().orElse(0), us[5700], us[5940]);
        }
    }
}
