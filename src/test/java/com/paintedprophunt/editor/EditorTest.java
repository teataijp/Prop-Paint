package com.paintedprophunt.editor;

import com.paintedprophunt.camera.Boom;
import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.client.UiBox;
import com.paintedprophunt.core.paint.Canvas;
import com.paintedprophunt.core.paint.PaintAction;
import com.paintedprophunt.core.paint.PaintOp;
import com.paintedprophunt.core.paint.PaintReplica;
import com.paintedprophunt.core.paint.Rect;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Palette, rays and faces, strokes, turned picking, camera limits, copies and layout. */
public final class EditorTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    public static void main(String[] a) {
        palette(); rays(); strokes(); lifted(); covered(); turned(); camera(); clips(); layout(); speed();
    }

    // ---- palette ----
    static double light(int c) { double r = lin(c >> 16), g = lin(c >> 8), b = lin(c); double l = .2104542553 * Math.cbrt(.4122214708 * r + .5363325363 * g + .0514459929 * b), m = .7936177850 * Math.cbrt(.2119034982 * r + .6806995451 * g + .1073969566 * b), s = -.0040720468 * Math.cbrt(.0883024619 * r + .2817188376 * g + .6299787005 * b); return l + m + s; }
    static double lin(int v) { double c = (v & 255) / 255.0; return c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4); }
    static void palette() {
        Set<Integer> all = new HashSet<>(); for (int c : Swatches.RGB) { check((c & 0xFF000000) == 0, "rgb"); all.add(c); }
        check(Swatches.RGB.length == 256 && all.size() == 256, "256 different colours: " + all.size());
        check(Swatches.NAMES.length == Swatches.RAMPS && new HashSet<>(List.of(Swatches.NAMES)).size() == 32, "named groups");
        for (int r = 0; r < 32; r++) for (int i = 1; i < 8; i++) check(light(Swatches.of(r, i)) > light(Swatches.of(r, i - 1)), Swatches.NAMES[r] + " runs from dark to light at " + i);
        for (int c : new int[]{0, 0xFFFFFF, 0xAF8F55 /* oak planks */, 0x747474 /* stone */}) check(Swatches.index(c) >= 0, "has " + Integer.toHexString(c));
    }

    // ---- scene helpers ----
    static final int W = 427, H = 240;
    static View look(double x, double y, double z, double tx, double ty, double tz) {
        Matrix4f p = new Matrix4f().perspective((float) Math.toRadians(70), 16f / 9, .05f, 700), m = new Matrix4f().lookAlong((float) (tx - x), (float) (ty - y), (float) (tz - z), 0, 1, 0);
        return new View(p, m, x, y, z, W, H);
    }
    /** A cube with its corner at x, y, z; faces 1 north, 2 south, 3 west, 4 east, 5 up, 6 down, seen from outside. */
    static List<FormMesh.Surface> cube(float x, float y, float z, float s, int id) {
        float X = x + s, Y = y + s, Z = z + s;
        float[][][] f = {{{X, Y, z}, {X, y, z}, {x, y, z}, {x, Y, z}}, {{x, Y, Z}, {x, y, Z}, {X, y, Z}, {X, Y, Z}}, {{x, Y, z}, {x, y, z}, {x, y, Z}, {x, Y, Z}}, {{X, Y, Z}, {X, y, Z}, {X, y, z}, {X, Y, z}}, {{x, Y, z}, {x, Y, Z}, {X, Y, Z}, {X, Y, z}}, {{x, y, Z}, {x, y, z}, {X, y, z}, {X, y, Z}}};
        float[][] n = {{0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}, {0, 1, 0}, {0, -1, 0}};
        List<FormMesh.Surface> l = new ArrayList<>(); int px = Math.round(64 * s);
        for (int i = 0; i < 6; i++) l.add(new FormMesh.Surface(id + i, "f" + (id + i), px, px, v(f[i][0]), v(f[i][1]), v(f[i][2]), v(f[i][3]), v(n[i]), false, null, null));
        return l;
    }
    static Vector3f v(float[] f) { return new Vector3f(f[0], f[1], f[2]); }
    static FormMesh.Hit pick(View w, FormMesh m, double sx, double sy) { double[] d = new double[3]; w.dir(sx, sy, d); return m.trace(new Vec3(w.x, w.y, w.z), new Vec3(d[0], d[1], d[2]), 64); }

    // ---- screen to face and back ----
    static void rays() {
        FormMesh m = new FormMesh(cube(100, 64, -300, 1, 1)); View w = look(102, 66, -297.5, 100.5, 64.5, -299.5); double[] at = new double[3]; float[] s = new float[2]; int seen = 0;
        for (FormMesh.Surface f : m.surfaces) for (int y = 0; y < 64; y += 7) for (int x = 0; x < 64; x += 7) {
            Faces.point(f, x + .5, y + .5, at); check(w.project(at[0], at[1], at[2], s, 0), "in front of the camera");
            FormMesh.Hit h = pick(w, m, s[0], s[1]);
            if (f.id() == 2 || f.id() == 4 || f.id() == 5) { seen++; check(h != null && h.surface().id() == f.id() && h.x() == x && h.y() == y, f.name() + " pixel " + x + "," + y + " comes back, not " + (h == null ? "nothing" : h.surface().name() + " " + h.x() + "," + h.y())); }
            else check(h == null || h.surface().id() != f.id(), "faces turned away are never picked");
        }
        check(seen == 300, "three visible faces");
        check(pick(w, m, 3, 3) == null, "beside the model is nothing");
    }

    // ---- strokes ----
    /** What the paint module does with the lines of one gesture. */
    static final class Paper implements StrokePath.Brush {
        final Canvas c; final int size, id; int[] last; int lines;
        Paper(int id, int w, int h, int size) { this.id = id; c = new Canvas(w, h); this.size = size; }
        @Override public void line(int[] p) { lines++; int[] q = p; if (last != null) { q = new int[p.length + 2]; q[0] = last[0]; q[1] = last[1]; System.arraycopy(p, 0, q, 2, p.length); } last = new int[]{p[p.length - 2], p[p.length - 1]}; new PaintOp.Stroke(id, c.w, c.h, 0xFF000000, size, q).apply(c); }
        @Override public void lift() { last = null; }
        int count() { int n = 0; for (int v : c.px) if (v != 0) n++; return n; }
    }
    static StrokePath path(View w, FormMesh m, int id, Paper p) {
        FormMesh.Surface s = m.byId(id); double[] o = {w.x, w.y, w.z}, d = new double[3], at = new double[3];
        return new StrokePath(s.w(), s.h(), .5, (sx, sy, out) -> {
            w.dir(sx, sy, d); if (!Faces.at(s, o, d, at)) return StrokePath.NOWHERE;
            out[0] = at[0]; out[1] = at[1]; FormMesh.Hit h = m.trace(new Vec3(o[0], o[1], o[2]), new Vec3(d[0], d[1], d[2]), at[2]);
            return h != null && h.surface().id() != id && h.distance() < at[2] - 1e-3 ? StrokePath.COVERED : StrokePath.ON;
        }, p);
    }
    static float[] screen(View w, FormMesh.Surface s, double x, double y) { double[] at = new double[3]; float[] o = new float[2]; Faces.point(s, x, y, at); check(w.project(at[0], at[1], at[2], o, 0), "visible"); return o; }

    static void strokes() {
        FormMesh m = new FormMesh(cube(0, 0, 0, 1, 1)); View w = look(1.9, 1.6, 2.6, .5, .5, .5); FormMesh.Surface s = m.byId(2);
        // one single jump over the whole face and beyond, as at two frames a second
        Paper p = new Paper(2, 64, 64, 1); StrokePath k = path(w, m, 2, p); float[] a = screen(w, s, 10.5, 32.5), b = screen(w, s, 40.5, 32.5);
        k.start(a[0], a[1]); k.to(a[0] + (b[0] - a[0]) * 4, a[1] + (b[1] - a[1]) * 4);
        for (int x = 10; x < 64; x++) check(p.c.get(x, 32) != 0 || p.c.get(x, 31) != 0 || p.c.get(x, 33) != 0, "no gap at " + x);
        for (int x = 0; x < 10; x++) check(p.c.get(x, 32) == 0, "starts where the button went down"); check(p.c.get(63, 32) != 0 || p.c.get(63, 31) != 0 || p.c.get(63, 33) != 0, "reaches the last pixel before the edge");
        // the same way in many small events gives the same pixels, give or take rounding
        Random r = new Random(5);
        for (int round = 0; round < 40; round++) {
            Paper one = new Paper(2, 64, 64, 1); StrokePath q = path(w, m, 2, one); float[] at = screen(w, s, 4 + r.nextInt(56), 4 + r.nextInt(56)); q.start(at[0], at[1]);
            for (int i = 0; i < 12; i++) { at = screen(w, s, r.nextInt(120) - 28, r.nextInt(120) - 28); q.to(at[0], at[1]); }
            check(connected(one.c), "every visible part of a stroke hangs together or touches the edge");
        }
        // around a corner outside of the face: nothing is painted across it
        Paper out = new Paper(2, 64, 64, 3); StrokePath q = path(w, m, 2, out); float[] at = screen(w, s, 32, 60); q.start(at[0], at[1]);
        for (double[] c : new double[][]{{32, 90}, {90, 90}, {90, 4}, {60, 4}}) { at = screen(w, s, c[0], c[1]); q.to(at[0], at[1]); }
        check(out.c.get(48, 32) == 0 && out.c.get(46, 40) == 0, "leaving and coming back draws no shortcut"); check(out.c.get(32, 63) != 0 && out.c.get(62, 4) != 0, "both visible ends are painted");
        // straight ways are sent as two points, whatever their length
        check(p.lines <= 3, "few lines: " + p.lines);
    }
    /** A drag that left the face and came back is one undo step without a line between the two parts. */
    static void lifted() {
        PaintReplica r = new PaintReplica(new PaintReplica.Out() { @Override public void dirty(UUID p, String f, int s, Rect q) {} @Override public void resync(int[] h) {} @Override public void send(int s, int q, List<PaintAction> l) {} });
        UUID me = new UUID(1, 1); r.open(me, "x"); r.stroke(5, 64, 64, 0xFF123456, 1, 0, 5, 10, 5); r.lift(); r.stroke(5, 64, 64, 0xFF123456, 1, 60, 50, 63, 50); r.endGesture(); Canvas c = r.get(me, "x").get(5); int n = 0; for (int v : c.px) if (v != 0) n++;
        check(n == 15 && c.get(10, 5) != 0 && c.get(60, 50) != 0, "two separate lines: " + n); check(r.undoSteps() == 1, "one undo step");
    }
    /** Every painted pixel reaches the start or the border through painted neighbours. */
    static boolean connected(Canvas c) {
        boolean[] seen = new boolean[c.px.length]; int parts = 0;
        for (int i = 0; i < c.px.length; i++) if (c.px[i] != 0 && !seen[i]) {
            boolean edge = false; java.util.ArrayDeque<Integer> q = new java.util.ArrayDeque<>(); q.add(i); seen[i] = true;
            while (!q.isEmpty()) { int n = q.poll(), x = n % c.w, y = n / c.w; edge |= x == 0 || y == 0 || x == c.w - 1 || y == c.h - 1; for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) { int X = x + dx, Y = y + dy; if (X >= 0 && Y >= 0 && X < c.w && Y < c.h && c.px[Y * c.w + X] != 0 && !seen[Y * c.w + X]) { seen[Y * c.w + X] = true; q.add(Y * c.w + X); } } }
            if (!edge) parts++;
        }
        return parts <= 1;
    }
    /** A small cube in front of a face: the part of the face behind it stays white, and the drag goes on on the other side. */
    static void covered() {
        List<FormMesh.Surface> l = cube(0, 0, 0, 1, 1); l.addAll(cube(.4f, .4f, 1.2f, .2f, 11)); FormMesh m = new FormMesh(l); View w = look(.5, .5, 3, .5, .5, 0); FormMesh.Surface s = m.byId(2);
        Paper p = new Paper(2, 64, 64, 1); StrokePath k = path(w, m, 2, p); float[] a = screen(w, s, 2.5, 32.5), b = screen(w, s, 61.5, 32.5); k.start(a[0], a[1]); k.to(b[0], b[1]);
        check(p.c.get(32, 32) == 0 && p.c.get(26, 32) == 0, "hidden pixels stay as they are"); check(p.c.get(10, 32) != 0 && p.c.get(55, 32) != 0, "visible ones on both sides are painted");
        check(pick(w, m, W / 2.0, H / 2.0).surface().id() == 12, "the nearest face wins");
    }

    // ---- turned model ----
    static void turned() {
        FormMesh rest = new FormMesh(cube(-.5f, 0, -.5f, 1, 1)); Random r = new Random(3); View w = look(8, 3, -7, 5, 1.5, -9); double[] right = {1, 0, 0}, up = {0, 1, 0}; int hits = 0; Set<Integer> faces = new HashSet<>();
        for (int i = 0; i < 300; i++) {
            Turn t = new Turn(); t.box(-.5, 0, -.5, .5, 1, .5); t.place(5, 1, -9, r.nextInt(360)); t.drag(r.nextInt(360), r.nextInt(360), right, up); t.snap();
            check(t.turned() || i > 0, "turned");
            FormMesh.Surface s = rest.surfaces.get(r.nextInt(6)); int x = r.nextInt(64), y = r.nextInt(64); double[] at = new double[3], o = {w.x, w.y, w.z}, d = new double[3]; float[] p = new float[2];
            Faces.point(s, x + .5, y + .5, at); double[] back = at.clone(); t.toWorld(at); double[] c = at.clone(); t.toRest(c); for (int k = 0; k < 3; k++) check(Math.abs(c[k] - back[k]) < 1e-5, "there and back again");
            Vector3f m = t.matrix(w.x, w.y, w.z).rotateY((float) Math.toRadians(-t.yaw())).transformPosition(new Vector3f((float) back[0], (float) back[1], (float) back[2])); check(Math.abs(m.x + w.x - at[0]) < 1e-4 && Math.abs(m.y + w.y - at[1]) < 1e-4 && Math.abs(m.z + w.z - at[2]) < 1e-4, "drawn where it is picked");
            check(w.project(at[0], at[1], at[2], p, 0), "visible"); w.dir(p[0], p[1], d); t.toRest(o); t.dirToRest(d);
            FormMesh.Hit h = rest.trace(new Vec3(o[0], o[1], o[2]), new Vec3(d[0], d[1], d[2]), 64); check(h != null, "the ray meets the model");
            if (h.surface() == s) { hits++; faces.add(s.id()); check(Math.abs(h.x() - x) <= 1 && Math.abs(h.y() - y) <= 1, "turned pixel " + x + "," + y + " is " + h.x() + "," + h.y()); }
        }
        check(hits > 100 && faces.size() == 6, "every side can be reached, the underside too: " + faces);
        // the ball follows the mouse: dragging up shows the underside
        Turn t = new Turn(); t.box(-.5, 0, -.5, .5, 1, .5); t.place(0, 0, 0, 0); t.drag(0, -90, new double[]{1, 0, 0}, new double[]{0, 1, 0}); t.snap(); double[] under = {0, 0, 0}; t.toWorld(under); check(under[2] > .49, "looking from the south, the underside turned to the front: " + under[2]);
        t.reset(); for (int i = 0; i < 200; i++) t.step(.016); check(!t.turned(), "reset ends in the true pose");
    }

    // ---- camera ----
    static void camera() {
        // a closed room 6 x 3 x 6 with a post; the model stands in its corner
        Boom.Solids room = (x0, y0, z0, x1, y1, z1, out) -> { out.add(-9, -1, -9, 9, 0, 9); out.add(-9, 3, -9, 9, 4, 9); out.add(-9, -1, -9, 0, 4, 9); out.add(6, -1, -9, 9, 4, 9); out.add(-9, -1, -9, 9, 4, 0); out.add(-9, -1, 6, 9, 4, 9); out.add(3, 0, 3, 3.25, 3, 3.25); };
        Turn t = new Turn(); t.box(-.5, 0, -.5, .5, 1, .5); t.place(.5, 0, .5, 0); Orbit o = new Orbit(); o.begin(30, 20, 9, t.radius(), 70); Random r = new Random(11); double near = Boom.radius(70, 16 / 9.0); double far = 0; int tight = 0;
        for (int i = 0; i < 20000; i++) {
            if (i % 7 == 0) o.rotate(r.nextGaussian() * 60, r.nextGaussian() * 40); if (i % 5 == 0) o.pan(r.nextGaussian(), r.nextGaussian(), 70, t.radius()); if (i % 11 == 0) o.zoom(r.nextInt(9) - 4, t);
            o.step(.03, room, t, 70, 16 / 9.0);
            check(o.x > near - .02 && o.x < 6 - near + .02 && o.y > near - .02 && o.y < 3 - near + .02 && o.z > near - .02 && o.z < 6 - near + .02, "the camera never leaves the room: " + o.x + " " + o.y + " " + o.z);
            far = Math.max(far, Math.hypot(Math.hypot(o.x - .5, o.y - .5), o.z - .5)); if (o.tight()) tight++;
        }
        check(far < t.radius() * 2 + .2 + Orbit.FAR, "limited distance " + far); check(tight > 0, "notices sides without room");
        Orbit f = new Orbit(); f.begin(0, 0, 3, .87, 70); Boom.Solids none = (a, b, c, d, e, g, h) -> {}; f.step(1, none, t, 70, 1.7); double was = f.x * f.x; for (int i = 0; i < 300; i++) f.step(.03, none, t, 70, 1.7);
        check(Math.abs(f.distance() - Orbit.fit(.87, 70)) < .05, "comes to rest at a distance that shows the model"); check(f.z < .5 && Math.abs(f.x - .5) < 1e-6, "yaw 0 looks south"); for (int i = 0; i < 60; i++) f.zoom(1, t); for (int i = 0; i < 200; i++) f.step(.03, none, t, 70, 1.7); check(f.distance() > .5 && f.distance() < .7, "closest is just outside the skin: " + f.distance());
    }

    // ---- copies ----
    static void clips() {
        int[] px = new int[12]; for (int i = 0; i < 12; i++) px[i] = i == 5 ? 0 : 0xFF000000 | i; Clip c = new Clip(4, 3, px);
        check(c.flipH().px()[0] == px[3] && c.flipV().px()[0] == px[8], "flips"); same(c, c.flipH().flipH(), "flip twice"); same(c, c.flipV().flipV(), "flip twice");
        Clip q = c.rotate(); check(q.w() == 3 && q.h() == 4 && q.px()[0] == px[8] && q.px()[2] == px[0], "clockwise: the lower left corner comes to the upper left"); same(c, q.rotate().rotate().rotate(), "four quarters"); same(c.flipH().flipV(), q.rotate(), "half a turn");
        px[0] = 7; check(c.flipH().px()[3] == 7 && q.px()[2] != 7, "transformed copies are independent"); check(!c.blank() && new Clip(2, 2, new int[4]).blank(), "blank");
        // clipped at the destination's edge, unpainted pixels leave it alone
        Canvas d = new Canvas(8, 8); new PaintOp.Paste(1, 8, 8, 6, -1, 4, 3, c.px()).apply(d); check(d.get(6, 0) == c.px()[4] && d.get(7, 0) == 0 && d.get(0, 0) == 0, "clips to the face");
    }
    static void same(Clip a, Clip b, String what) { check(a.w() == b.w() && a.h() == b.h() && java.util.Arrays.equals(a.px(), b.px()), what); }

    // ---- layout ----
    static void layout() {
        int[][] sizes = {{284, 160}, {320, 180}, {320, 240}, {427, 240}, {480, 270}, {640, 360}, {854, 480}, {960, 540}, {640, 270}, {1280, 720}, {1920, 1080}, {860, 360}};
        for (int[] z : sizes) for (int flags = 0; flags < 64; flags++) {
            EditorState s = new EditorState(); s.folded = (flags & 1) != 0; s.turned = (flags & 2) != 0; s.pasteTools = (flags & 4) != 0; s.mates = (flags & 8) != 0; s.matesOpen = (flags & 16) != 0;
            if ((flags & 32) != 0) { s.hints = List.of(EditorState.Hint.values()); s.hintWidth = 160; } else if (s.mates) s.painting = "Ada";
            for (int i = 0; i < 16; i++) s.recent.add(i * 77);
            List<EditorState.Partner> p = new ArrayList<>(); for (int i = 0; i < 9; i++) p.add(new EditorState.Partner("P" + i, EditorState.Mate.values()[i % 5], i == 3)); s.partners = p;
            EditorLayout l = new EditorLayout(z[0], z[1], s); String at = z[0] + "x" + z[1] + " flags " + flags + ": "; UiBox all = new UiBox(0, 0, z[0], z[1]);
            var e = new ArrayList<>(l.controls.entrySet());
            for (int i = 0; i < e.size(); i++) {
                Map.Entry<String, UiBox> c = e.get(i); UiBox b = c.getValue(); check(!b.empty() && all.contains(b), at + c.getKey() + " is on the screen " + b); check(c.getKey().equals(l.at(b.midX(), b.midY())), at + c.getKey() + " answers to its own middle, not " + l.at(b.midX(), b.midY()));
                for (int k = 0; k < i; k++) if (e.get(k).getKey().charAt(0) != '#' || c.getKey().charAt(0) != '#') check(!e.get(k).getValue().overlaps(b), at + c.getKey() + " on " + e.get(k).getKey());
            }
            UiBox[] sheets = {l.tools, l.extra, l.palette, l.turn, l.recents, l.mates, l.painting, l.hints};
            for (int i = 0; i < sheets.length; i++) { check(sheets[i].empty() || all.contains(sheets[i]), at + "sheet " + i + " on the screen " + sheets[i]); for (int k = 0; k < i; k++) check(!sheets[i].overlaps(sheets[k]), at + "sheets " + i + " and " + k); }
            UiBox clock = new UiBox(z[0] / 2 - 38, 0, 76, 40), middle = UiBox.centred(z[0] / 2, z[1] / 2, z[0] / 8, z[1] / 4), taunt = new UiBox(z[0] / 2 - 50, z[1] - 48, 100, 24);
            for (int i = 0; i < 5; i++) check(!sheets[i].overlaps(clock) && (z[0] < 320 || z[1] < 240 /* smaller than vanilla ever goes */ || !sheets[i].overlaps(middle) && !sheets[i].overlaps(taunt)), at + "sheet " + i + " leaves clock, model and taunt warning free " + sheets[i]);
            if (z[1] >= 240) check((s.folded ? 0 : l.palette.w()) <= z[0] * .36, at + "small footprint " + l.palette.w());
            long swatches = l.controls.keySet().stream().filter(n -> n.charAt(0) == '#').count(); check(swatches == (s.folded ? 0 : 256), at + "swatches " + swatches);
        }
    }

    static void speed() {
        List<FormMesh.Surface> l = new ArrayList<>(); Random r = new Random(1); for (int i = 0; i < 100; i++) l.addAll(cube(r.nextFloat() * 2 - 1, r.nextFloat() * 2, r.nextFloat() * 2 - 1, .1f, i * 10 + 1)); FormMesh m = new FormMesh(l); View w = look(2, 2, 3, 0, 1, 0);
        for (int i = 0; i < 20000; i++) pick(w, m, i % W, i % H);
        long t = System.nanoTime(); for (int i = 0; i < 5000; i++) pick(w, m, i % W, i % H); double ms = (System.nanoTime() - t) / 5000e6; System.out.printf("  picking among %d faces: %.4f ms%n", l.size(), ms); check(ms < .2, "picking takes " + ms + " ms");
    }
}
