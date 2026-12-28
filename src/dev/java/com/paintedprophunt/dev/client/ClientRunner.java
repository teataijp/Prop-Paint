package com.paintedprophunt.dev.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.client.InputContext;
import com.paintedprophunt.client.Inputs;
import com.paintedprophunt.dev.DevNet;
import com.paintedprophunt.dev.PaintSum;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Executes the operations a tour step asks for (see Tour on the server). Keys, buttons, cursor and wheel go through Minecraft's own GLFW
 * handlers, so key mappings, screens and mod input routing see exactly what a player produces. Inert unless -Dpaintedprophunt.dev=true.
 * Pictures are captured on the render thread and compressed on another one. The operations are the cases of start().
 */
@Mod(value = "paintedprophunt_dev", dist = Dist.CLIENT)
public final class ClientRunner {
    private interface Job { /** Null while running, otherwise the answer. Called once per rendered frame. */ String poll() throws Exception; }
    private record Pending(DevNet.Op op, Job job) {}
    private record Control(String name, double x, double y, double w, double h, boolean active) {}

    private final Minecraft mc = Minecraft.getInstance();
    private final List<Pending> jobs = new ArrayList<>();
    private final List<Long> frames = new ArrayList<>();
    private final TreeMap<String, Integer> glErrors = new TreeMap<>();
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "pph-pictures"); t.setDaemon(true); return t; });
    private final Matrix4f clip = new Matrix4f();
    private Vec3 eye = Vec3.ZERO;
    private boolean hello, perf, creating;
    private long lastFrame, clientTicks, frameNo;
    private int fov;
    private String label = "boot";
    private final Map<String, NativeImage> kept = new java.util.HashMap<>();

    public ClientRunner(IEventBus bus) {
        if (!Boolean.getBoolean("paintedprophunt.dev")) return;
        DevNet.clientHandler = op -> mc.execute(() -> begin(op));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post e) -> frame());
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderPlayerEvent.Pre e) -> { if (Film.hides(e.getEntity().getId())) e.setCanceled(true); });
        NeoForge.EVENT_BUS.addListener((RenderHandEvent e) -> { if (Film.on()) e.setCanceled(true); });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ViewportEvent.ComputeFov e) -> { if (fov > 0 && e.usedConfiguredFov()) e.setFOV(fov); });
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
            clip.set(e.getProjectionMatrix()).mul(e.getModelViewMatrix()); eye = e.getCamera().getPosition();
        });
    }

    /** The free camera sees the same light every time: no flicker of lamps, no dark corners that follow the light slowly. */
    private void calm() {
        mc.gui.vignetteBrightness = 0;
        try { Field f = net.minecraft.client.renderer.LightTexture.class.getDeclaredField("blockLightRedFlicker"); f.setAccessible(true); f.setFloat(mc.gameRenderer.lightTexture(), 0); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
    private void tick() {
        clientTicks++; if (Film.on()) calm();
        if (Boolean.getBoolean("paintedprophunt.solo") && !creating && mc.screen instanceof TitleScreen && mc.getOverlay() == null) { creating = true; createWorld(); return; }
        String wait = System.getProperty("paintedprophunt.wait");
        if (wait != null && !creating && mc.screen instanceof TitleScreen && mc.getOverlay() == null) { // a second process of a player, loaded and waiting for its turn
            File go = new File(wait + ".go"), ready = new File(wait + ".ready");
            if (!go.exists()) { try { ready.createNewFile(); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); } return; }
            creating = true; String at = System.getProperty("paintedprophunt.address");
            net.minecraft.client.gui.screens.ConnectScreen.startConnecting(mc.screen, mc, net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(at), new net.minecraft.client.multiplayer.ServerData("tour", at, net.minecraft.client.multiplayer.ServerData.Type.OTHER), false, null);
            return;
        }
        if (mc.player == null || mc.getConnection() == null) { hello = false; Film.off(); return; }
        if (!hello && !(mc.screen instanceof ReceivingLevelScreen) && mc.getOverlay() == null) {
            hello = true;
            mc.setWindowActive(true);
            mc.options.pauseOnLostFocus = false;
            answer(0, true, "ready");
        }
    }

    /** Singleplayer on an integrated server: a fresh world from our preset, or a flat one while the preset does not exist. */
    private void createWorld() {
        var ours = ResourceKey.create(Registries.WORLD_PRESET, PaintedPropHunt.id("painted_prop_hunt"));
        PaintedPropHunt.LOG.info("[PPCLIENT] creating a singleplayer world");
        mc.createWorldOpenFlows().createFreshLevel("tour", new LevelSettings("tour", GameType.SURVIVAL, false, Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(1, false, false), r -> {
            var presets = r.registryOrThrow(Registries.WORLD_PRESET);
            return presets.getHolder(ours).orElseGet(() -> presets.getHolderOrThrow(WorldPresets.FLAT)).value().createWorldDimensions();
        }, mc.screen);
    }

    private void begin(DevNet.Op op) {
        try { jobs.add(new Pending(op, start(op.name(), op.args().split("\\|", -1)))); }
        catch (Throwable t) { PaintedPropHunt.LOG.error("[PPCLIENT] {} {}", op.name(), op.args(), t); answer(op.id(), false, t.toString()); }
    }

    private void frame() {
        frameNo++;
        long now = System.nanoTime();
        if (perf && lastFrame != 0) frames.add(now - lastFrame);
        lastFrame = now;
        int err;
        for (int i = 0; i < 8 && (err = GL11.glGetError()) != 0; i++) glErrors.merge(label + ":0x" + Integer.toHexString(err), 1, Integer::sum);
        for (Pending p : List.copyOf(jobs)) {
            try {
                String r = p.job.poll();
                if (r != null) { jobs.remove(p); if (p.op.id() != 0) answer(p.op.id(), true, r); }
            } catch (Throwable t) { jobs.remove(p); PaintedPropHunt.LOG.error("[PPCLIENT] {}", p.op, t); answer(p.op.id(), false, t.toString()); }
        }
    }

    private void answer(int id, boolean ok, String text) {
        if (mc.getConnection() != null) PacketDistributor.sendToServer(new DevNet.Ack(id, ok, text.length() > 30000 ? text.substring(0, 30000) : text));
    }

    private Job afterTicks(int n, Runnable then) { long end = clientTicks + n; return () -> { if (clientTicks < end) return null; then.run(); return "ok"; }; }
    /** One step per rendered frame, because vanilla hands the mouse movement of a frame to a screen as one event. */
    private Job steps(List<Runnable> steps, java.util.function.Supplier<String> result) {
        int[] i = {0};
        return () -> { if (i[0] < steps.size()) { steps.get(i[0]++).run(); return null; } return result.get(); };
    }
    private static Job done(String s) { return () -> s; }
    private static double d(String s) { return Double.parseDouble(s); }
    private static int n(String s) { return Integer.parseInt(s); }

    // ---- raw input

    private static Object call(Object on, Class<?> c, String name, Class<?>[] types, Object... args) {
        try { Method m = c.getDeclaredMethod(name, types); m.setAccessible(true); return m.invoke(on, args); }
        catch (java.lang.reflect.InvocationTargetException e) { throw new RuntimeException(e.getCause()); }
        catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
    }
    private long window() { return mc.getWindow().getWindow(); }
    /** Keys a tour holds right now, also for code that polls the keyboard (HeldKeysMixin). */
    public static final java.util.Set<Integer> HELD = new java.util.HashSet<>();
    private static int modifiers;

    private void key(int code, boolean down) {
        int bit = switch (code) { case GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT -> 1; case GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL -> 2; case GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT -> 4; default -> 0; };
        if (down) HELD.add(code); else HELD.remove(code);
        modifiers = down ? modifiers | bit : modifiers & ~bit;
        mc.keyboardHandler.keyPress(window(), code, GLFW.glfwGetKeyScancode(code), down ? 1 : 0, modifiers);
    }
    private void button(int b, boolean down) { call(mc.mouseHandler, MouseHandler.class, "onPress", new Class<?>[]{long.class, int.class, int.class, int.class}, window(), b, down ? 1 : 0, modifiers); }
    private void move(double x, double y) { call(mc.mouseHandler, MouseHandler.class, "onMove", new Class<?>[]{long.class, double.class, double.class}, window(), x, y); }
    /** Window fractions. */
    private void cursor(double fx, double fy) { move(fx * mc.getWindow().getScreenWidth(), fy * mc.getWindow().getScreenHeight()); }

    // ---- where things are on screen

    /** Window fractions of a world position in the last drawn frame, or null behind the camera. */
    private double[] project(Vec3 p) {
        Vector4f v = clip.transform(new Vector4f((float) (p.x - eye.x), (float) (p.y - eye.y), (float) (p.z - eye.z), 1));
        return v.w <= 0 ? null : new double[]{(v.x / v.w + 1) / 2, (1 - v.y / v.w) / 2};
    }

    private FormMesh mesh(String entity) {
        Entity e = mc.level.getEntity(n(entity)); BodyView v = BodyView.of(e);
        if (v == null) throw new IllegalStateException("no participant with entity " + entity + " here");
        return ClientServices.forms.posed(e, v, mc.getTimer().getGameTimeDeltaPartialTick(true));
    }

    private static Vec3 point(FormMesh.Surface s, double u, double v) {
        Vector3f p = new Vector3f(s.d()).sub(s.a()).mul((float) u).add(new Vector3f(s.b()).sub(s.a()).mul((float) v)).add(s.a());
        return new Vec3(p.x, p.y, p.z);
    }

    /** Window fractions of a point on a painted face; refuses points the player could not see. */
    private double[] facePoint(String entity, int id, double u, double v) {
        FormMesh m = mesh(entity); FormMesh.Surface s = m.byId(id);
        if (s == null) throw new IllegalStateException("no surface " + id);
        Vec3 p = point(s, u, v); FormMesh.Hit h = m.trace(eye, p.subtract(eye), 64);
        if (h == null || h.surface().id() != id) throw new IllegalStateException("point " + u + "," + v + " of " + s.name() + " is hidden from the camera by " + (h == null ? "nothing (faces away)" : h.surface().name()));
        double[] w = project(p);
        if (w == null || w[0] < 0 || w[1] < 0 || w[0] > 1 || w[1] > 1) throw new IllegalStateException("point is outside the window");
        double gx = w[0] * mc.getWindow().getGuiScaledWidth(), gy = w[1] * mc.getWindow().getGuiScaledHeight();
        for (Control c : controls()) if (gx > c.x - 10 && gx < c.x + c.w + 10 && gy > c.y - 10 && gy < c.y + c.h + 10) throw new IllegalStateException("point lies under the control " + c.name);
        return w;
    }

    /**
     * Everything clickable on the open screen. Vanilla widgets are found through children(). A screen that draws its own controls can add
     * a method "Map<String, int[]> controls()" (name to x, y, width, height in GUI pixels); it is looked up by name, see docs/TESTING.md.
     */
    private List<Control> controls() {
        List<Control> out = new ArrayList<>();
        if (mc.screen == null) return out;
        collect(mc.screen, out);
        try {
            Method m = mc.screen.getClass().getMethod("controls"); m.setAccessible(true);
            if (m.invoke(mc.screen) instanceof Map<?, ?> all) all.forEach((k, v) -> { int[] r = (int[]) v; out.add(new Control(k.toString(), r[0], r[1], r[2], r[3], true)); });
        } catch (NoSuchMethodException ignored) {} catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
        return out;
    }
    /** Our own widgets in a scrolled area know the part that is visible in a field "clip" (a UiBox). */
    private static int[] clip(AbstractWidget w) {
        for (Class<?> k = w.getClass(); k != AbstractWidget.class && k != null; k = k.getSuperclass()) try {
            Field f = k.getDeclaredField("clip"); f.setAccessible(true);
            return f.get(w) instanceof com.paintedprophunt.client.UiBox b ? new int[]{b.x(), b.y(), b.w(), b.h()} : null;
        } catch (NoSuchFieldException ignored) {} catch (IllegalAccessException e) { throw new RuntimeException(e); }
        return null;
    }
    private static void collect(ContainerEventHandler c, List<Control> out) {
        for (GuiEventListener g : c.children()) {
            if (g instanceof AbstractWidget w && w.visible) {
                double x0 = w.getX(), y0 = w.getY(), x1 = x0 + w.getWidth(), y1 = y0 + w.getHeight(); int[] v = clip(w);
                if (v != null) { x0 = Math.max(x0, v[0]); y0 = Math.max(y0, v[1]); x1 = Math.min(x1, v[0] + v[2]); y1 = Math.min(y1, v[1] + v[3]); }
                if (x1 > x0 && y1 > y0) out.add(new Control(w.getMessage().getString(), x0, y0, x1 - x0, y1 - y0, w.active));
            }
            if (g instanceof ContainerEventHandler n) collect(n, out);
        }
    }
    /** Exact name first, then a regular expression found anywhere in it. Case does not matter. */
    private Control find(String text) {
        List<Control> all = controls(); Pattern p = Pattern.compile(text, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        return all.stream().filter(c -> c.name.equalsIgnoreCase(text)).findFirst().or(() -> all.stream().filter(c -> p.matcher(c.name).find()).findFirst()).orElse(null);
    }

    // ---- operations

    private Job start(String name, String[] a) throws Exception {
        switch (name) {
            case "key" -> { // key name | down, up or hold | ticks
                int code = InputConstants.getKey(a[0]).getValue();
                if (a[1].equals("repeat")) { mc.keyboardHandler.keyPress(window(), code, 0, GLFW.GLFW_REPEAT, 0); return done("ok"); } // what the system sends while it is held
                key(code, !a[1].equals("up"));
                return a[1].equals("hold") ? afterTicks(n(a[2]), () -> key(code, false)) : done("ok");
            }
            case "type" -> { a[0].codePoints().forEach(c -> call(mc.keyboardHandler, KeyboardHandler.class, "charTyped", new Class<?>[]{long.class, int.class, int.class}, window(), c, 0)); return done("ok"); }
            case "mouse" -> { // button | down, up or hold | ticks
                int b = n(a[0]);
                if (mc.screen == null) mc.mouseHandler.grabMouse();
                button(b, !a[1].equals("up"));
                return a[1].equals("hold") ? afterTicks(n(a[2]), () -> button(b, false)) : done("ok");
            }
            case "cursor" -> { cursor(d(a[0]), d(a[1])); return done("ok"); } // window fractions
            case "swing" -> { // pixels x | pixels y | frames: moves the mouse, for looking around or orbiting
                int k = n(a[2]); List<Runnable> s = new ArrayList<>();
                for (int i = 0; i < k; i++) s.add(() -> move(mc.mouseHandler.xpos() + d(a[0]) / k, mc.mouseHandler.ypos() + d(a[1]) / k));
                return steps(s, () -> "ok");
            }
            case "scroll" -> { call(mc.mouseHandler, MouseHandler.class, "onScroll", new Class<?>[]{long.class, double.class, double.class}, window(), 0.0, d(a[0])); return done("ok"); }
            case "drag" -> { // button | x,y;x,y;... window fractions | frames per segment
                double[][] p = points(a[1]); int b = n(a[0]), k = n(a[2]); List<Runnable> s = new ArrayList<>();
                s.add(() -> cursor(p[0][0], p[0][1])); s.add(() -> button(b, true));
                for (int i = 1; i < p.length; i++) for (int j = 1; j <= k; j++) { double f = (double) j / k; int q = i; s.add(() -> cursor(Mth.lerp(f, p[q - 1][0], p[q][0]), Mth.lerp(f, p[q - 1][1], p[q][1]))); }
                s.add(() -> {}); s.add(() -> button(b, false));
                return steps(s, () -> "ok");
            }
            case "ctx" -> { // action | ticks: drives the input contexts directly, for modules whose key is not bound yet
                var act = InputContext.Action.valueOf(a[0]);
                for (InputContext c : List.copyOf(Inputs.contexts())) if (c.active() && c.press(act)) return afterTicks(n(a[1]), () -> c.release(act, n(a[1])));
                return done("unhandled");
            }
            case "look" -> { turn((float) d(a[0]), (float) d(a[1])); return done("ok"); }
            case "glance" -> { // yaw | pitch | client ticks: looks there and then exactly back
                float y = mc.player.getYRot(), p = mc.player.getXRot(); turn((float) d(a[0]), (float) d(a[1]));
                return afterTicks(n(a[2]), () -> turn(y, p));
            }
            case "aim" -> { // x|y|z: turns until the crosshair of the current gameplay camera is on this point, also in third person
                Vec3 to = new Vec3(d(a[0]), d(a[1]), d(a[2])); List<Runnable> s = new ArrayList<>();
                turn(Film.aim(mc.player.getEyePosition(), to));
                s.add(() -> {}); s.add(() -> {});
                for (int i = 0; i < 6; i++) { s.add(() -> turn(Film.aim(eye, to))); s.add(() -> {}); }
                return steps(s, () -> { double[] w = project(to); return w == null ? "behind" : String.format(Locale.ROOT, "%.3f,%.3f", w[0], w[1]); });
            }
            case "project" -> { double[] w = project(new Vec3(d(a[0]), d(a[1]), d(a[2]))); return done(w == null ? "behind" : w[0] + "," + w[1]); }
            case "faces" -> { // entity: id;name;w;h;normal;centre of every paintable face
                StringBuilder s = new StringBuilder();
                BodyView v = BodyView.of(mc.level.getEntity(n(a[0]))); FormMesh rest = v == null ? FormMesh.EMPTY : ClientServices.forms.mesh(v.appearance(), v.id());
                for (var f : mesh(a[0]).surfaces) { Vec3 c = point(f, .5, .5); var r = rest.byId(f.id()); var q = r == null ? f.normal() : r.normal(); s.append(String.format(Locale.ROOT, "%d;%s;%d;%d;%.3f,%.3f,%.3f;%.3f,%.3f,%.3f;%.3f,%.3f,%.3f\n", f.id(), f.name(), f.w(), f.h(), f.normal().x, f.normal().y, f.normal().z, c.x, c.y, c.z, q.x, q.y, q.z)); }
                return done(s.toString());
            }
            case "stroke" -> { // entity | surface | u,v;u,v;.../next drag... | frames per segment: left drags over a face, u and v from 0 to 1. Coarse on purpose.
                int id = n(a[1]), k = n(a[3]); List<Runnable> s = new ArrayList<>();
                Consumer<double[]> go = q -> { double[] w = facePoint(a[0], id, q[0], q[1]); cursor(w[0], w[1]); };
                for (String one : a[2].split("/")) {
                double[][] p = points(one);
                for (double[] q : p) facePoint(a[0], id, q[0], q[1]);
                s.add(() -> go.accept(p[0])); s.add(() -> button(0, true));
                for (int i = 1; i < p.length; i++) for (int j = 1; j <= k; j++) { double f = (double) j / k; int q = i; s.add(() -> go.accept(new double[]{Mth.lerp(f, p[q - 1][0], p[q][0]), Mth.lerp(f, p[q - 1][1], p[q][1])})); }
                if (k > 1) s.add(() -> {});
                s.add(() -> button(0, false));
                }
                return steps(s, () -> "ok");
            }
            case "texels" -> { // texture such as minecraft:block/furnace_front: "width height rrggbb rrggbb ..." of its first square frame
                var id = net.minecraft.resources.ResourceLocation.parse(a[0]);
                try (var in = mc.getResourceManager().open(id.withPath("textures/" + id.getPath() + ".png")); NativeImage t = NativeImage.read(in)) {
                    int w = t.getWidth(), h = Math.min(t.getHeight(), w); StringBuilder o = new StringBuilder(w + " " + h);
                    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { int c = t.getPixelRGBA(x, y); o.append(String.format(" %02x%02x%02x", c & 255, c >> 8 & 255, c >> 16 & 255)); }
                    return done(o.toString());
                }
            }
            case "pixels" -> { // x,y,z;x,y,z;... what is on screen at these world points: rrggbb rrggbb ...
                double[][] p = points(a[0]); long at = frameNo + 2;
                return () -> {
                    if (frameNo < at) return null;
                    StringBuilder o = new StringBuilder();
                    try (NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                        for (double[] q : p) { double[] w = project(new Vec3(q[0], q[1], q[2])); if (w == null || w[0] < 0 || w[0] >= 1 || w[1] < 0 || w[1] >= 1) { o.append("none "); continue; } int c = img.getPixelRGBA((int) (w[0] * img.getWidth()), (int) (w[1] * img.getHeight())); o.append(String.format("%02x%02x%02x ", c & 255, c >> 8 & 255, c >> 16 & 255)); }
                    }
                    return o.toString().trim();
                };
            }
            case "fit" -> { // entity | texture | corner x,y,z | right x,z | w,h: paints a sunk body with the texels of the picture behind it, run by run with the smallest pencil. The editor must be open.
                double[] c = points(a[2])[0], r = points(a[3])[0], size = points(a[4])[0]; NativeImage tex; var id = net.minecraft.resources.ResourceLocation.parse(a[1]);
                try (var in = mc.getResourceManager().open(id.withPath("textures/" + id.getPath() + ".png"))) { tex = NativeImage.read(in); }
                List<Runnable> all = new ArrayList<>(); int[] refused = {0};
                for (FormMesh.Surface s : mesh(a[0]).surfaces) {
                    if (s.normal().x * -r[1] + s.normal().z * r[0] < .2) continue; // out of the wall is right turned by a quarter; the thin sides take their colours by themselves
                    for (int y = 0; y < s.h(); y++) for (int x = 0, from = 0, was = -2; x <= s.w(); x++) {
                        int now = -1;
                        if (x < s.w() && s.opaque(x, y)) { Vec3 p = point(s, (x + .5) / s.w(), (y + .5) / s.h()); int u = (int) (((p.x - c[0]) * r[0] + (p.z - c[2]) * r[1]) / size[0] * tex.getWidth()), v = (int) ((1 - (p.y - c[1]) / size[1]) * tex.getHeight());
                            int q = tex.getPixelRGBA(Math.clamp(u, 0, tex.getWidth() - 1), Math.clamp(v, 0, tex.getHeight() - 1)); now = (q & 255) << 16 | q & 0xFF00 | q >> 16 & 255; }
                        if (now == was) continue;
                        if (was >= 0) { int x0 = from, x1 = x - 1, yy = y, rgb = was; all.add(() -> { com.paintedprophunt.client.PaintActions.liftBrush(); if (!com.paintedprophunt.client.PaintActions.stroke(s.id(), s.w(), s.h(), com.paintedprophunt.client.PaintActions.Tool.PENCIL, rgb, 1, x0, yy, x1, yy)) refused[0]++; }); }
                        from = x; was = now;
                    }
                    all.add(com.paintedprophunt.client.PaintActions::endGesture);
                }
                tex.close(); int[] i = {0};
                return () -> { for (int k = 0; k < 60 && i[0] < all.size(); k++) all.get(i[0]++).run(); return i[0] < all.size() ? null : all.size() + " strokes, " + refused[0] + " refused"; };
            }
            case "white" -> { // entity | corner x,y,z | right x,z: faces of a body in a picture that are drawn, sides and backs of parts with two sides included, with texels that show plain white: how many, then each with its place in pixels of the picture and out of it
                double[] c = points(a[1])[0], r = points(a[2])[0]; Entity e = mc.level.getEntity(n(a[0])); BodyView v = BodyView.of(e); StringBuilder o = new StringBuilder(); int faces = 0;
                for (FormMesh.Surface s : mesh(a[0]).surfaces) {
                    double out = s.normal().x * -r[1] + s.normal().z * r[0]; int white = 0; String first = "";
                    for (int y = 0; y < s.h(); y++) for (int x = 0; x < s.w(); x++) if (s.opaque(x, y) && ClientServices.forms.colour(e, v, s, x, y) == 0xFFFFFF) { if (white++ == 0) first = x + "/" + y; }
                    if (white == 0 || out < -1e-3 && !s.twoSided()) continue;
                    faces++;
                    o.append(String.format(Locale.ROOT, "\n%s %dx%d white=%d first=%s two=%s out=%.4f", s.name(), s.w(), s.h(), white, first, s.twoSided(), out));
                    for (Vector3f q : new Vector3f[]{s.a(), s.b(), s.c(), s.d()}) o.append(String.format(Locale.ROOT, " (%.2f %.2f %.4f)", ((q.x - c[0]) * r[0] + (q.z - c[2]) * r[1]) * 16, (q.y - c[1]) * 16, ((q.x - c[0]) * -r[1] + (q.z - c[2]) * r[0]) * 16));
                }
                return done(faces + " faces" + o);
            }
            case "keep" -> { long at = frameNo + 3; return () -> { if (frameNo < at) return null; NativeImage old = kept.put(a[0], Screenshot.takeScreenshot(mc.getMainRenderTarget())); if (old != null) old.close(); return "ok"; }; } // name: remembers the screen
            case "diff" -> { // name | name | world points around the part to compare | picture: largest, mean, share above 3, and near: the largest when the same colour may be found up to two pixels away (parallax of paint before a picture); the picture shows the difference 20 times stronger
                NativeImage p = kept.get(a[0]), q = kept.get(a[1]); double x0 = 1, y0 = 1, x1 = 0, y1 = 0;
                for (double[] v : points(a[2])) { double[] w = project(new Vec3(v[0], v[1], v[2])); if (w == null) throw new IllegalStateException("behind the camera"); x0 = Math.min(x0, w[0]); x1 = Math.max(x1, w[0]); y0 = Math.min(y0, w[1]); y1 = Math.max(y1, w[1]); }
                int l = Math.max(0, (int) (x0 * p.getWidth())), u = Math.max(0, (int) (y0 * p.getHeight())), w = Math.min(p.getWidth(), (int) (x1 * p.getWidth())) - l, h = Math.min(p.getHeight(), (int) (y1 * p.getHeight())) - u, max = 0, near = 0; long sum = 0, over = 0;
                NativeImage out = new NativeImage(w, h, false);
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    int m = p.getPixelRGBA(l + x, u + y), n = q.getPixelRGBA(l + x, u + y), e = 0, c = 0xFF000000;
                    for (int k = 0; k < 24; k += 8) { int g = Math.abs((m >> k & 255) - (n >> k & 255)); e = Math.max(e, g); c |= Math.min(255, g * 20) << k; }
                    max = Math.max(max, e); sum += e; if (e > 3) over++;
                    if (e > 3) {
                        int best = e;
                        for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) { int px = l + x + dx, py = u + y + dy; if (px < 0 || py < 0 || px >= p.getWidth() || py >= p.getHeight()) continue; int s = p.getPixelRGBA(px, py), g = 0; for (int k = 0; k < 24; k += 8) g = Math.max(g, Math.abs((s >> k & 255) - (n >> k & 255))); best = Math.min(best, g); }
                        near = Math.max(near, best);
                    } else near = Math.max(near, e); out.setPixelRGBA(x, y, c);
                }
                writer.execute(() -> { try (out) { out.writeToFile(new File(new File(mc.gameDirectory, "screenshots"), a[3] + ".png")); } catch (java.io.IOException e) { PaintedPropHunt.LOG.error("[PPCLIENT] diff", e); } });
                return done(String.format(Locale.ROOT, "max=%d mean=%.3f over=%.5f near=%d size=%dx%d", max, (double) sum / (w * h), (double) over / (w * h), near, w, h));
            }
            case "point" -> { double[] w = facePoint(a[0], n(a[1]), d(a[2]), d(a[3])); cursor(w[0], w[1]); return done("ok"); } // entity | surface | u | v: cursor only
            case "paintsum" -> { var p = ClientServices.paints.get(UUID.fromString(a[0]), a[1]); return done((p == null ? 0 : p.revision) + "|" + PaintSum.of(p)); }
            case "resultsum" -> { // player: painting of that hider on the results screen
                return done(ClientState.results.stream().filter(r -> r.player().equals(UUID.fromString(a[0]))).map(r -> r.appearance().formKey() + "|" + PaintSum.of(r.painting()) + "|" + r.survivedTicks() + "|" + r.viewTicks()).findFirst().orElse("absent"));
            }
            case "sample" -> { var p = ClientServices.forms.sample(eye, new Vec3(d(a[0]), d(a[1]), d(a[2])).subtract(eye).normalize(), 64, 1); return done(p < 0 ? "none" : String.format("%06x", p)); }
            case "scenery" -> { return done(com.paintedprophunt.scenery.client.SceneryClient.stats()); }
            case "reload" -> { var f = mc.reloadResourcePacks(); return () -> f.isDone() && mc.getOverlay() == null ? "ok" : null; } // what F3+T does
            case "widgets" -> { StringBuilder s = new StringBuilder(); for (Control c : controls()) s.append(String.format(Locale.ROOT, "%s;%.0f,%.0f,%.0f,%.0f;%s\n", c.name.replace('\n', ' '), c.x, c.y, c.w, c.h, c.active)); return done(s.toString()); }
            case "click" -> { // text | button: real click on the centre of the control with that name; "absent" when there is none
                Control c = find(a[0]);
                if (c == null) return done("absent");
                int b = a.length > 1 ? n(a[1]) : 0; double x = (c.x + c.w / 2) / mc.getWindow().getGuiScaledWidth(), y = (c.y + c.h / 2) / mc.getWindow().getGuiScaledHeight();
                return steps(List.of(() -> cursor(x, y), () -> {}, () -> button(b, true), () -> {}, () -> button(b, false), () -> {}), () -> c.active ? "ok" : "inactive");
            }
            case "gui" -> { mc.options.guiScale().set(n(a[0])); mc.resizeDisplay(); return done("scale=" + mc.getWindow().getGuiScale()); }
            case "size" -> { // width | height of the window
                int w = n(a[0]), h = n(a[1]); GLFW.glfwSetWindowSize(window(), w, h); long end = System.nanoTime() + 5_000_000_000L;
                return () -> { boolean ok = mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h; if (!ok && System.nanoTime() > end) throw new IllegalStateException("window stayed " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight()); return ok ? "ok" : null; };
            }
            case "cam" -> { // off, or eye x|y|z and target x|y|z
                if (a[0].equals("off")) Film.off(); else Film.fixed(new Vec3(d(a[0]), d(a[1]), d(a[2])), new Vec3(d(a[3]), d(a[4]), d(a[5])));
                return done("ok");
            }
            case "track" -> { Film.track(n(a[0]), d(a[1]), d(a[2]), d(a[3])); return done("ok"); } // entity | distance | height | side angle
            case "eyes" -> { Film.eyes(n(a[0])); return done("ok"); } // entity: what that player sees
            case "view" -> { mc.options.setCameraType(a[0].equals("back") ? CameraType.THIRD_PERSON_BACK : a[0].equals("front") ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON); return done("ok"); }
            case "hud" -> { mc.options.hideGui = a[0].equals("off"); return done("ok"); }
            case "fov" -> { fov = n(a[0]); return done("ok"); } // 0 = the game's own
            case "settle" -> { // max milliseconds: waits until the visible world is meshed and stays so
                long limit = System.nanoTime() + Long.parseLong(a[0]) * 1_000_000L, first = frameNo;
                int[] calm = {0};
                return () -> {
                    boolean ready = !(mc.screen instanceof ReceivingLevelScreen) && chunksHere() && mc.levelRenderer.hasRenderedAllSections() && mc.levelRenderer.countRenderedSections() > 0;
                    calm[0] = ready ? calm[0] + 1 : 0;
                    if (calm[0] >= 6 && frameNo - first >= 10) return "ok sections=" + mc.levelRenderer.countRenderedSections();
                    return System.nanoTime() > limit ? "timeout" : null;
                };
            }
            case "shot" -> {
                label = a[0]; mc.getToasts().clear();
                long at = frameNo + 2; // two complete frames after the request
                return () -> frameNo < at ? null : shoot(a[0], writer::execute);
            }
            case "burst" -> { // name | comma-separated client ticks from now: one picture at each
                int[] at = Arrays.stream(a[1].split(",")).mapToInt(Integer::parseInt).toArray(), next = {0};
                long begin = clientTicks;
                label = a[0]; mc.getToasts().clear();
                StringBuilder log = new StringBuilder();
                List<Runnable> save = new ArrayList<>(); // compressing in between would cost frames
                return () -> {
                    if (clientTicks - begin < at[next[0]]) return null;
                    shoot(a[0] + "-" + (char) ('a' + next[0]), save::add);
                    log.append(clientTicks - begin).append(' ');
                    while (next[0] < at.length && at[next[0]] <= clientTicks - begin) next[0]++; // a slow frame may swallow a slot
                    if (next[0] < at.length) return null;
                    save.forEach(writer::execute);
                    return "at ticks " + log;
                };
            }
            case "where" -> { Entity e = mc.level.getEntity(n(a[0])); return done(e == null ? "none" : e.getX() + "," + e.getY() + "," + e.getZ()); }
            case "perf" -> {
                if (a[0].equals("start")) { frames.clear(); perf = true; return done("ok"); }
                perf = false; return done(stats());
            }
            case "close" -> { mc.setScreen(null); return done("ok"); }
            case "state" -> { return done(state()); }
            case "quit" -> { writer.shutdown(); writer.awaitTermination(60, TimeUnit.SECONDS); mc.stop(); return done("bye"); }
            default -> throw new IllegalArgumentException("unknown operation " + name);
        }
    }

    private static double[][] points(String s) { return Arrays.stream(s.split(";")).map(p -> Arrays.stream(p.split(",")).mapToDouble(Double::parseDouble).toArray()).toArray(double[][]::new); }
    private void turn(Film.Shot s) { turn(s.yaw(), s.pitch()); }
    private void turn(float yaw, float pitch) { var p = mc.player; p.setYRot(p.getYRot() + Mth.wrapDegrees(yaw - p.getYRot())); p.setXRot(Mth.clamp(pitch, -90, 90)); p.yRotO = p.getYRot(); p.xRotO = p.getXRot(); }

    private String shoot(String name, Consumer<Runnable> save) {
        File dir = new File(mc.gameDirectory, "screenshots"); dir.mkdirs();
        NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        long sum = 0; int n = 0, first = img.getPixelRGBA(0, 0), distinct = 0;
        for (int x = 0; x < img.getWidth(); x += 16) for (int y = 0; y < img.getHeight(); y += 16) {
            int c = img.getPixelRGBA(x, y); sum += (c & 255) + (c >> 8 & 255) + (c >> 16 & 255); n++; if (c != first) distinct++;
        }
        String r = "brightness=" + sum / (3 * n) + " varied=" + 100 * distinct / n + "%";
        PaintedPropHunt.LOG.info("[PPCLIENT] shot {} {}", name, r);
        save.accept(() -> { try (img) { img.writeToFile(new File(dir, name + ".png")); } catch (java.io.IOException e) { PaintedPropHunt.LOG.error("[PPCLIENT] picture {}", name, e); } });
        return r;
    }

    /** Every chunk within four of the viewer has arrived. */
    private boolean chunksHere() {
        Film.Shot f = Film.now(1); Vec3 p = f != null ? f.eye() : mc.player.position();
        int cx = Mth.floor(p.x) >> 4, cz = Mth.floor(p.z) >> 4, view = mc.options.getEffectiveRenderDistance() - 1;
        int px = mc.player.chunkPosition().x, pz = mc.player.chunkPosition().z;
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++)
            if (Math.max(Math.abs(cx + x - px), Math.abs(cz + z - pz)) < view && !mc.level.getChunkSource().hasChunk(cx + x, cz + z)) return false;
        return true;
    }

    private String stats() {
        if (frames.isEmpty()) return "frames=0";
        long[] f = frames.stream().mapToLong(Long::longValue).sorted().toArray();
        return String.format(Locale.ROOT, "frames=%d avgMs=%.1f p50Ms=%.1f p95Ms=%.1f p99Ms=%.1f maxMs=%.1f", f.length, Arrays.stream(f).average().orElse(0) / 1e6,
                f[f.length / 2] / 1e6, f[(int) (f.length * .95)] / 1e6, f[(int) (f.length * .99)] / 1e6, f[f.length - 1] / 1e6);
    }

    /** All of ClientState (collections by size) plus what this client shows. One key=value per line. */
    private String state() throws IllegalAccessException {
        Map<String, Object> s = new LinkedHashMap<>();
        for (Field f : ClientState.class.getFields()) if (Modifier.isStatic(f.getModifiers())) {
            Object v = f.get(null);
            s.put(f.getName(), v instanceof Collection<?> c ? c.size() : v instanceof Map<?, ?> m ? m.size() : v);
        }
        s.put("problems", String.join("; ", ClientState.startProblems));
        s.put("editor", ClientServices.editor.isOpen()); s.put("firstPerson", ClientServices.cameras.firstPerson()); s.put("followed", ClientServices.cameras.followed()); s.put("watched", ClientServices.cameras.watched()); s.put("roaming", ClientServices.cameras.roaming()); s.put("playerList", mc.options.keyPlayerList.isDown());
        s.put("contexts", Inputs.contexts().stream().filter(InputContext::active).map(c -> c.getClass().getName()).toList());
        s.put("screen", mc.screen == null ? "none" : mc.screen.getClass().getName()); s.put("title", mc.screen == null ? "" : mc.screen.getTitle().getString());
        s.put("dimension", mc.level.dimension().location()); s.put("eyeHeight", mc.player.getEyeHeight()); s.put("camera", eye); s.put("cameraDistance", eye.distanceTo(mc.player.getEyePosition()));
        s.put("yaw", mc.player.getYRot()); s.put("pitch", mc.player.getXRot());
        s.put("entities", mc.level.getEntityCount()); s.put("fps", mc.getFps()); s.put("sections", mc.levelRenderer.countRenderedSections());
        s.put("window", mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight()); s.put("guiScale", mc.getWindow().getGuiScale());
        s.put("heapMb", (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20); s.put("renderer", GL11.glGetString(GL11.GL_RENDERER)); s.put("glErrors", glErrors);
        StringBuilder o = new StringBuilder();
        s.forEach((k, v) -> o.append(k).append('=').append(String.valueOf(v).replace('\n', ' ')).append('\n'));
        for (BodyView v : ClientState.bodies.values()) o.append("body=").append(v.name()).append(',').append(v.role()).append(',').append(v.alive()).append(',').append(v.appearance().formKey()).append(',').append(v.entityId()).append(',').append(v.lock().isPresent()).append(',').append(v.prone()).append(',').append(v.connected()).append('\n');
        return o.toString();
    }
}
