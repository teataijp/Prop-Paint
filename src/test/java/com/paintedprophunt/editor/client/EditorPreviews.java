package com.paintedprophunt.editor.client;

import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.client.Ui;
import com.paintedprophunt.core.paint.Canvas;
import com.paintedprophunt.core.paint.PaintOp;
import com.paintedprophunt.editor.Clip;
import com.paintedprophunt.editor.EditorState;
import com.paintedprophunt.editor.EditorState.Tool;
import com.paintedprophunt.editor.Orbit;
import com.paintedprophunt.editor.View;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipFile;

/**
 * Pictures of the editor without a client: a small block room is ray traced through the editor's own camera, the disguise through its own mesh and
 * picking, and the shipped interface code draws on top. Usage: tools/editor_preview.sh [folder] [name prefix]
 */
public final class EditorPreviews {
    static final Map<String, BufferedImage> TEX = new HashMap<>();
    static BufferedImage tex(String n) {
        return TEX.computeIfAbsent(n, k -> {
            for (String e : System.getProperty("java.class.path").split(":")) if (e.endsWith("mc-dev.jar")) try (ZipFile z = new ZipFile(e); var in = z.getInputStream(z.getEntry("assets/minecraft/textures/block/" + k + ".png"))) { return Headless.argb(ImageIO.read(in)); } catch (java.io.IOException x) { throw new RuntimeException(x); }
            throw new IllegalStateException("mc-dev.jar is not on the class path");
        });
    }
    /** Side, top. The disguise stands in the free cell 0, 0, 0 between two real furnaces. */
    static String[] block(int x, int y, int z) {
        if (y < 0) return new String[]{"spruce_planks", "spruce_planks"}; if (y > 3) return new String[]{"oak_planks", "oak_planks"};
        if (z < 0) return x == 2 && y < 2 || x == -3 && y < 3 ? new String[]{"bookshelf", "oak_planks"} : new String[]{y == 0 ? "stone_bricks" : "calcite", "calcite"};
        if (x < -5 || x > 5 || z > 7) return new String[]{"bricks", "bricks"};
        if (z == 0 && y == 0 && (x == -1 || x == 1)) return new String[]{"furnace_front", "furnace_top"};
        if (z == 0 && y == 1 && x == 1) return new String[]{"red_wool", "red_wool"}; if (z == 1 && y == 0 && x == -4) return new String[]{"barrel_side", "barrel_top"};
        return null;
    }
    static final double[] DIR = new double[3];
    /** Colour of the room along DIR and the distance in T. */
    static double T;
    static int room(double px, double py, double pz, boolean lit) {
        double[] p = {px, py, pz}; int[] c = new int[3], s = new int[3]; double[] t = new double[3], dt = new double[3];
        for (int a = 0; a < 3; a++) { c[a] = (int) Math.floor(p[a]); s[a] = DIR[a] > 0 ? 1 : -1; dt[a] = Math.abs(1 / DIR[a]); t[a] = (DIR[a] > 0 ? c[a] + 1 - p[a] : p[a] - c[a]) * dt[a]; }
        int a = 2; T = 0; String[] b = null;
        for (int n = 0; n < 60 && b == null; n++) { a = t[0] < t[1] ? t[0] < t[2] ? 0 : 2 : t[1] < t[2] ? 1 : 2; T = t[a]; t[a] += dt[a]; c[a] += s[a]; b = block(c[0], c[1], c[2]); }
        if (b == null) return 0;
        double x = px + DIR[0] * T, y = py + DIR[1] * T, z = pz + DIR[2] * T, u = a == 0 ? z : x, v = a == 1 ? z : -y; u -= Math.floor(u); v -= Math.floor(v);
        String n = b[a == 1 ? 1 : 0]; if (n.equals("furnace_front") && a == 0) n = "furnace_side";
        int q = tex(n).getRGB((int) (u * 16), (int) (v * 16)); return lit ? shade(q, (a == 1 ? s[1] < 0 ? 1 : .5 : a == 0 ? .62 : .82) * Math.max(.4, 1.1 - T * .04)) : q & 0xFFFFFF;
    }
    static int shade(int q, double l) { return (int) Math.min(255, (q >> 16 & 255) * l) << 16 | (int) Math.min(255, (q >> 8 & 255) * l) << 8 | (int) Math.min(255, (q & 255) * l); }

    /** The disguise: a cube, front half painted as a furnace, one side filled, the rest white. Or a small humanoid. */
    static FormMesh rest; static final Map<Integer, Canvas> PAINT = new HashMap<>();
    static List<FormMesh.Surface> box(float x, float y, float z, float X, float Y, float Z, int id) {
        float[][][] f = {{{X, Y, z}, {X, y, z}, {x, y, z}, {x, Y, z}}, {{x, Y, Z}, {x, y, Z}, {X, y, Z}, {X, Y, Z}}, {{x, Y, z}, {x, y, z}, {x, y, Z}, {x, Y, Z}}, {{X, Y, Z}, {X, y, Z}, {X, y, z}, {X, Y, z}}, {{x, Y, z}, {x, Y, Z}, {X, Y, Z}, {X, Y, z}}, {{x, y, Z}, {x, y, z}, {X, y, z}, {X, y, Z}}};
        float[][] n = {{0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}, {0, 1, 0}, {0, -1, 0}}; List<FormMesh.Surface> l = new ArrayList<>();
        for (int i = 0; i < 6; i++) { Vector3f a = v(f[i][0]), b = v(f[i][1]), d = v(f[i][3]); l.add(new FormMesh.Surface(id + i, "", Math.max(1, Math.round(64 * a.distance(d))), Math.max(1, Math.round(64 * a.distance(b))), a, b, v(f[i][2]), d, v(n[i]), false, null, null)); }
        return l;
    }
    static Vector3f v(float[] f) { return new Vector3f(f[0], f[1], f[2]); }
    static void furnace() {
        rest = new FormMesh(box(-.5f, 0, -.5f, .5f, 1, .5f, 1)); PAINT.clear(); Canvas c = new Canvas(64, 64); PAINT.put(2, c); BufferedImage t = tex("furnace_front");
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) if (y < 38 || x + (y - 38) * 2 < 42) c.set(x, y, t.getRGB(x / 4, y / 4) | 0xFF000000);
        Canvas top = new Canvas(64, 64); PAINT.put(5, top); new PaintOp.Fill(5, 64, 64, 0xFF9D9D9D).apply(top); new PaintOp.Stroke(5, 64, 64, 0xFF747474, 6, new int[]{8, 20, 30, 12, 52, 26, 40, 50, 14, 44}).apply(top);
    }
    static void human() {
        List<FormMesh.Surface> l = new ArrayList<>(box(-.12f, .7f, -.12f, .12f, .94f, .12f, 1)); l.addAll(box(-.12f, .35f, -.06f, .12f, .7f, .06f, 11)); l.addAll(box(.12f, .35f, -.06f, .24f, .7f, .06f, 21)); l.addAll(box(-.24f, .35f, -.06f, -.12f, .7f, .06f, 31)); l.addAll(box(-.12f, 0, -.06f, 0, .35f, .06f, 41)); l.addAll(box(0, 0, -.06f, .12f, .35f, .06f, 51));
        rest = new FormMesh(l); PAINT.clear(); for (int id : new int[]{12, 22, 32}) { FormMesh.Surface s = rest.byId(id); Canvas c = new Canvas(s.w(), s.h()); new PaintOp.Fill(id, s.w(), s.h(), 0xFF7E6237).apply(c); new PaintOp.Stroke(id, s.w(), s.h(), 0xFF5F4A2B, 2, new int[]{0, 7, s.w(), 7}).apply(c); PAINT.put(id, c); }
    }
    static int paint(FormMesh.Hit h) { Canvas c = PAINT.get(h.surface().id()); int v = c == null ? 0 : c.get(h.x(), h.y()); return v == 0 ? 0xFFFFFF : v & 0xFFFFFF; }

    static final class Stand extends Easel {
        FormMesh world; View cam;
        @Override boolean present() { return false; }
        @Override FormMesh trueMesh() { return world; }
        @Override boolean covered(double d) { return false; }
        @Override int sample(double x, double y) { FormMesh.Hit h = pick(x, y); if (h != null) return paint(h); cam.dir(x, y, DIR); return room(cam.x, cam.y, cam.z, false); }
    }

    record Scene(double yaw, double pitch, double turnX, double turnY, double zoom, Runnable form) {}
    static BufferedImage world(Stand e, Scene s, int w, int h, int gw, int gh) {
        s.form.run(); e.rest = rest; e.turn.box(-.5, 0, -.5, .5, rest.surfaces.size() > 6 ? .94 : 1, .5); if (rest.surfaces.size() > 6) e.turn.box(-.24, 0, -.12, .24, .94, .12); e.turn.place(.5, 0, .5, 0);
        List<FormMesh.Surface> l = new ArrayList<>(); for (FormMesh.Surface f : rest.surfaces) l.add(new FormMesh.Surface(f.id(), "", f.w(), f.h(), up(f.a()), up(f.b()), up(f.c()), up(f.d()), f.normal(), false, null, null)); e.world = new FormMesh(l);
        com.paintedprophunt.camera.Boom.Solids solids = (x0, y0, z0, x1, y1, z1, out) -> { for (int x = (int) Math.floor(x0); x <= x1; x++) for (int y = (int) Math.floor(y0); y <= y1; y++) for (int z = (int) Math.floor(z0); z <= z1; z++) if (block(x, y, z) != null) out.add(x, y, z, x + 1, y + 1, z + 1); };
        e.orbit.begin(s.yaw, s.pitch, 3, e.turn.radius(), 70); e.orbit.step(.01, solids, e.turn, 70, (double) w / h); e.orbit.zoom(s.zoom, e.turn);
        e.turn.drag(s.turnX, s.turnY, e.orbit.right(), e.orbit.up()); for (int i = 0; i < 200; i++) { e.turn.step(.05); e.orbit.step(.05, solids, e.turn, 70, (double) w / h); }
        Orbit o = e.orbit; Vec3 f = Vec3.directionFromRotation(o.pitch(), o.yaw()); double[] u = o.up();
        Matrix4f p = new Matrix4f().perspective((float) Math.toRadians(70), (float) w / h, .05f, 700), m = new Matrix4f().lookAlong((float) f.x, (float) f.y, (float) f.z, (float) u[0], (float) u[1], (float) u[2]);
        View cam = e.cam = new View(p, m, o.x, o.y, o.z, gw, gh); e.drawn(cam, 1, m); boolean turned = e.inspecting(); BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double sx = (x + .5) * gw / w, sy = (y + .5) * gh / h; cam.dir(sx, sy, DIR); int c = room(o.x, o.y, o.z, true); double t = T; FormMesh.Hit hit = e.pick(sx, sy);
            if (hit != null && (turned || hit.distance() < t)) { double[] n = {hit.surface().normal().x, hit.surface().normal().y, hit.surface().normal().z}; c = shade(paint(hit), n[1] > .5 ? 1 : n[1] < -.5 ? .55 : Math.abs(n[2]) > .5 ? .84 : .66); }
            out.setRGB(x, y, c);
        }
        return out;
    }
    static Vector3f up(Vector3f v) { return new Vector3f(v).add(.5f, 0, .5f); }

    record Shot(Scene scene, Runnable state, double mx, double my) {}
    static Stand easel; static EditorScreen screen;
    static final Scene FRONT = new Scene(158, 18, 0, 0, 0, EditorPreviews::furnace), UNDER = new Scene(158, 18, 25, -115, 0, EditorPreviews::furnace), CLOSE = new Scene(166, 12, 0, 0, 4, EditorPreviews::furnace), HUMAN = new Scene(150, 14, 0, 0, 0, EditorPreviews::human);
    static EditorState s() { return EditorScreen.S; }
    static void reset() {
        EditorState s = s(); s.tool = Tool.PENCIL; s.colour = 0x747474; s.size = 6; s.folded = s.turned = s.pasteTools = s.selection = s.clip = s.mates = s.matesOpen = s.paused = false; s.undo = true; s.redo = false; s.partners = List.of(); s.painting = ""; EditorScreen.clip = null;
        s.recent = List.of(0x747474, 0x3C3B3B, 0xB5B5B5, 0x505050, 0xC29D62, 0x5F4A2B, 0xDA062A, 0x9D9D9D, 0x664D28, 0xFF8F1C, 0x212121, 0xFFE47F); try { var f = EditorScreen.class.getDeclaredField("USED"); f.setAccessible(true); ((java.util.Set<?>) f.get(null)).clear(); ((java.util.Set<EditorState.Hint>) f.get(null)).addAll(List.of(EditorState.Hint.values())); } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
    }
    static void hints() { try { var f = EditorScreen.class.getDeclaredField("USED"); f.setAccessible(true); ((java.util.Set<?>) f.get(null)).clear(); } catch (ReflectiveOperationException e) { throw new RuntimeException(e); } }
    static Map<String, Shot> all() {
        Map<String, Shot> m = new LinkedHashMap<>();
        m.put("pencil", new Shot(FRONT, () -> {}, .5, .55));
        m.put("first-time", new Shot(FRONT, () -> { hints(); s().undo = false; s().recent = List.of(); }, .5, .55));
        m.put("close-big-brush", new Shot(CLOSE, () -> { s().size = 24; s().tool = Tool.ERASER; }, .56, .42));
        m.put("underside", new Shot(UNDER, () -> { s().turned = true; s().tool = Tool.FILL; s().colour = 0xC29D62; }, .5, .52));
        m.put("eyedropper", new Shot(FRONT, () -> s().tool = Tool.DROPPER, .305, .6));
        m.put("select", new Shot(CLOSE, () -> { s().pasteTools = s().selection = true; s().tool = Tool.SELECT; screen.select(2, 12, 8, 51, 27); }, .5, .7));
        m.put("paste", new Shot(CLOSE, () -> { s().pasteTools = s().clip = true; s().tool = Tool.PASTE; int[] px = new int[40 * 20]; Canvas c = PAINT.get(2); for (int i = 0; i < px.length; i++) px[i] = c == null ? 0xFF808080 : c.get(12 + i % 40, 8 + i / 40); EditorScreen.clip = new Clip(40, 20, px).rotate(); }, .55, .62));
        m.put("mates", new Shot(HUMAN, () -> { s().mates = s().matesOpen = true; s().partners = List.of(new EditorState.Partner("PixelPia", EditorState.Mate.ASKS_ME, false), new EditorState.Partner("Ada", EditorState.Mate.MAY_PAINT, false), new EditorState.Partner("Ben_the_Builder", EditorState.Mate.WAITING, false), new EditorState.Partner("Mo", EditorState.Mate.ASK, false)); }, .5, .6));
        m.put("painting-mate", new Shot(HUMAN, () -> { s().mates = true; s().painting = "PixelPia"; }, .5, .52));
        m.put("folded", new Shot(FRONT, () -> { s().folded = true; s().tool = Tool.FILL; s().colour = 0xDA062A; }, .49, .3));
        m.put("tooltip", new Shot(FRONT, () -> {}, .02, .42));
        return m;
    }
    /** Where the HUD draws clock and taunt warning, to judge the whole picture. */
    static void hud(GuiGraphics g, int w, int h) { Ui.tag(g, new com.paintedprophunt.client.UiBox(w / 2 - 28, 3, 56, 24), Ui.CREAM); Ui.centred(g, "7:42", w / 2f, 9, Ui.Type.MARKER, Ui.INK); Ui.tag(g, new com.paintedprophunt.client.UiBox(w / 2 - 46, h - 48, 92, 24), Ui.PINK); Ui.centred(g, "Taunt in 7", w / 2f, h - 40, Ui.Type.BOLD, Ui.INK); }

    public static void main(String[] a) throws Exception {
        System.setProperty("java.awt.headless", "true"); net.minecraft.SharedConstants.tryDetectVersion(); Headless out = new Headless();
        easel = new Stand(); screen = new EditorScreen(easel, new UUID(1, 1));
        File dir = new File(a.length > 0 ? a[0] : "out/editor-preview"); dir.mkdirs(); String only = a.length > 1 ? a[1] : "";
        int[][] sizes = {{1280, 720, 2}, {1280, 720, 3}, {854, 480, 2}, {1920, 1080, 4}, {3840, 2160, 4}, {1280, 720, 4}};
        for (var e : all().entrySet()) if (e.getKey().startsWith(only)) for (int[] z : sizes) {
            if (z[0] == 3840 && !e.getKey().equals("pencil") || z[0] == 1280 && z[2] == 4 && !e.getKey().equals("pencil")) continue;
            Shot shot = e.getValue(); int w = z[0] / z[2], h = z[1] / z[2]; reset(); easel.turn.reset(); easel.turn.snap(); screen.select(0, 0, 0, 0, 0);
            BufferedImage back = world(easel, shot.scene, z[0], z[1], w, h); GuiGraphics g = out.begin(back, z[0], z[1], z[2]); shot.state.run(); hud(g, w, h);
            screen.layOut(w, h); screen.mouse(shot.mx * w, shot.my * h); screen.paint(g, (int) (shot.mx * w), (int) (shot.my * h)); 
            if (e.getKey().equals("tooltip")) { g = out.begin(back, z[0], z[1], z[2]); hud(g, w, h); out.now += 1000; screen.paint(g, (int) (shot.mx * w), (int) (shot.my * h)); }
            ImageIO.write(out.out, "png", new File(dir, e.getKey() + "-" + z[0] + "x" + z[1] + "@" + z[2] + ".png"));
        }
        System.exit(0);
    }
}
