package com.paintedprophunt.ui.client;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.*;
import com.paintedprophunt.client.*;
import com.paintedprophunt.core.*;
import com.paintedprophunt.ui.UiActions;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;

/** Pictures of every screen and HUD state, drawn by the shipped code. Usage: tools/ui_preview.sh [folder] [name prefix] */
public final class Previews {
    static final String[] NAMES = {"Derelictive", "Ada", "Ben_the_Builder", "Mo", "PixelPia", "Quentin99", "Zoe", "LongestNameEver_", "Kim", "Oskar", "Tilda", "Finn", "Rosa", "Yuki", "Hank", "Vera", "Ines", "Paul", "Lou", "Nils"};
    static Headless screen; static Scene.Forms forms; static Own own = new Own(); static boolean loading; static PaperScreen last;
    static final class Own implements UiActions.Hider {
        float progress; boolean locking, surface = true; String problem, reason, target, disguise = "Furnace";
        @Override public float lockProgress() { return progress; } @Override public boolean locking() { return locking; } @Override public boolean surface() { return surface; } @Override public String lockProblem() { return problem; }
        @Override public String reason() { return reason; } @Override public String target() { return target; } @Override public String disguise() { return disguise; }
    }
    static UUID id(int i) { return new UUID(7, i); }

    static void setup() throws Exception {
        System.setProperty("java.awt.headless", "true");
        net.minecraft.SharedConstants.tryDetectVersion();
        screen = new Headless(); forms = new Scene.Forms(screen); ClientServices.forms = forms;
        UiActions.Link.hider = own; UiActions.Link.actions = new UiActions() { @Override public boolean loading() { return loading; } };
        Map<InputContext.Action, String> keys = Map.of(InputContext.Action.PAINT, "F", InputContext.Action.USE, "RMB", InputContext.Action.ATTACK, "LMB", InputContext.Action.SHIFT, "Shift", InputContext.Action.REVERT, "R", InputContext.Action.TAUNT, "G", InputContext.Action.PANEL, "H", InputContext.Action.HUD, "J", InputContext.Action.FORWARD, "W", InputContext.Action.JUMP, "Space"); keys = new HashMap<>(keys); keys.put(InputContext.Action.BACK, "S"); keys.put(InputContext.Action.TURN_LEFT, "Q"); keys.put(InputContext.Action.TURN_RIGHT, "E"); keys.put(InputContext.Action.FREE_CAMERA, "Alt"); keys.put(InputContext.Action.WATCH, "Tab"); Map<InputContext.Action, String> all = keys;
        Inputs.keyName = a -> all.getOrDefault(a, a == InputContext.Action.LEFT ? "A" : a == InputContext.Action.RIGHT ? "D" : a.name());
        BodyView.CLIENT = e -> null;
    }
    static BodyView view(int i, Role r, boolean alive, boolean lock) { return new BodyView(id(i), NAMES[i % NAMES.length], i, r, alive, Appearance.HUMANOID, lock ? Optional.of(new Lock(BlockPos.ZERO, Direction.DOWN, 0)) : Optional.empty(), false, i != 5); }
    static void people(int n, Role me, boolean alive, boolean lock) { ClientState.bodies.clear(); for (int i = 0; i < n; i++) ClientState.bodies.put(id(i), i == 0 ? view(0, me, alive, lock) : view(i, i == n - 1 ? Role.SEEKER : Role.HIDER, true, false)); }
    static void reset() {
        ClientState.reset(); Hud.clear(); Moments.clear(); Hud.minimal = false; loading = false; own = new Own(); UiActions.Link.hider = own;
        ClientState.open = true; ClientState.matchId = 3; Hud.self = () -> ClientState.bodies.get(id(0));
        ClientServices.editor = new ClientServices.Editor() {}; ClientServices.cameras = new ClientServices.Cameras() {};
    }
    static void maps(int n) {
        String[][] m = {{"Test Arena", "A small workshop with crawlspaces, ledges and one very suspicious furnace.", "2", "8"}, {"Grandma's House", "Three floors of wallpaper, china and things nobody has moved since 1962.", "4", "12"}, {"Closing Time", "A supermarket after hours. Shelves as far as the eye can see.", "4", "16"}, {"Detention", "Lockers, desks and a very long corridor.", "3", "10"}, {"Harbour", "Crates.", "2", "8"}, {"Old Mill", "The release door has no closed state in this file, so seekers could walk out at once.", "2", "6"}};
        List<ClientState.MapCard> l = new ArrayList<>();
        for (int i = 0; i < n; i++) { String[] c = m[i % m.length]; byte[] key = {(byte) i}; String id = i == 0 ? MatchSettings.DEFAULT.map() : "x:" + i;
            l.add(new ClientState.MapCard(id, c[0] + (i >= m.length ? " " + (i / m.length + 1) : ""), c[1], Integer.parseInt(c[2]), Integer.parseInt(c[3]), key, i % m.length == 5 ? "The release door has no closed state." : null));
            if (i % 6 != 4) { var rl = PaintedPropHunt.id("p" + i % 3); MapPictures.CACHE.put(id, new MapPictures.Pic(rl, 640, 360, key)); if (screen.paint) screen.pictures.computeIfAbsent(rl, k -> Headless.argb(Scene.room(640, 360))); } else MapPictures.CACHE.put(id, new MapPictures.Pic(null, 0, 0, key)); }
        ClientState.maps = l;
    }
    static void results(int n) {
        List<Snapshot> l = new ArrayList<>(); Random r = new Random(4);
        for (int i = 0; i < n; i++) { forms.kinds.put(id(i), i % 8); long s = i % 3 == 0 ? 12000 : 400 + r.nextInt(9000); l.add(new Snapshot(id(i), NAMES[i % NAMES.length], Appearance.HUMANOID, null, 0, s, Math.min(s, r.nextInt(3000)), i % 3 == 0)); }
        ClientState.results = l; ClientState.phase = Phase.RESULTS; ClientState.remainingTicks = 470;
    }

    interface Draw { void go(GuiGraphics g, int w, int h); }
    static Draw hud(int ticks) { return (g, w, h) -> { for (int i = 0; i < ticks; i++) { Hud.tick(); screen.now += 50; } Hud.draw(g, w, h, 0, false); }; }
    static Draw paper(PaperScreen s, double fx, double fy) { return (g, w, h) -> { Hud.tick(); screen.now += 1000; Ui.clearToasts(); open(s, w, h); last = s; int mx = (int) (fx * w), my = (int) (fy * h); if (s instanceof ResultsScreen) s.render(Headless.graphics(), mx, my, 0); s.render(g, mx, my, 0); show(g, s, mx, my); }; }
    static void show(GuiGraphics g, PaperScreen s, int mx, int my) {}
    static void open(PaperScreen s, int w, int h) { s.width = w; s.height = h; s.init(); try { var f = PaperScreen.class.getDeclaredField("opened"); f.setAccessible(true); f.setFloat(s, Ui.time() - 5); } catch (ReflectiveOperationException e) { throw new RuntimeException(e); } }

    /** name to (prepare state, draw). */
    static Map<String, Map.Entry<Runnable, Draw>> all() {
        Map<String, Map.Entry<Runnable, Draw>> m = new LinkedHashMap<>();
        put(m, "hud-hider-prepare", () -> { match(Phase.PREPARE, Role.HIDER, false); own.target = "Furnace"; own.disguise = "Little white figure"; }, hud(20));
        put(m, "hud-hider-locking", () -> { match(Phase.HUNT, Role.HIDER, false); own.locking = true; own.progress = .62f; ClientState.tauntTicks = 131; }, hud(140));
        put(m, "hud-hider-refused", () -> { match(Phase.HUNT, Role.HIDER, false); own.reason = "Not enough room for that shape here"; own.target = "Waxed Weathered Cut Copper Stairs"; own.disguise = "Waxed Weathered Cut Copper Stairs"; ClientState.testing = true; ClientState.tauntTicks = 60; }, hud(140));
        put(m, "hud-hider-locked", () -> match(Phase.HUNT, Role.HIDER, true), hud(140));
        put(m, "hud-hider-minimal", () -> { match(Phase.HUNT, Role.HIDER, true); Hud.minimal = true; ClientState.tauntTicks = 88; }, hud(140));
        put(m, "hud-hider-editor", () -> { match(Phase.HUNT, Role.HIDER, true); ClientState.tauntTicks = 88; ClientServices.editor = new ClientServices.Editor() { @Override public boolean isOpen() { return true; } }; }, hud(140));
        put(m, "hud-seeker", () -> { match(Phase.HUNT, Role.SEEKER, false); ClientState.cooldown = 14; }, (g, w, h) -> { hud(140).go(Headless.graphics(), w, h); ClientState.bodies.put(id(1), view(1, Role.HIDER, false, false)); ClientState.bodies.put(id(2), view(2, Role.HIDER, false, false)); hud(10).go(clear(g, w, h), w, h); });
        put(m, "hud-seeker-limited", () -> { match(Phase.HUNT, Role.SEEKER, false); ClientState.ammo = 5; ClientState.remainingTicks = 150; }, hud(140));
        put(m, "hud-seeker-prepare", () -> match(Phase.PREPARE, Role.SEEKER, false), hud(20));
        put(m, "hud-spectator", () -> { match(Phase.HUNT, Role.HIDER, false); ClientState.bodies.put(id(0), view(0, Role.SPECTATOR, false, false)); ClientServices.cameras = new ClientServices.Cameras() { @Override public UUID followed() { return id(2); } }; }, hud(150));
        for (boolean roam : new boolean[]{false, true}) put(m, roam ? "hud-hider-free-camera" : "hud-hider-watching", () -> { match(Phase.HUNT, Role.HIDER, true); ClientState.tauntTicks = 88; ClientServices.cameras = new ClientServices.Cameras() { @Override public UUID watched() { return roam ? null : id(2); } @Override public boolean roaming() { return roam; } }; }, hud(140));
        put(m, "hud-found", () -> match(Phase.HUNT, Role.HIDER, false), (g, w, h) -> { hud(140).go(Headless.graphics(), w, h); ClientState.bodies.put(id(0), view(0, Role.HIDER, false, false)); hud(12).go(clear(g, w, h), w, h); });
        put(m, "hud-paused", () -> { match(Phase.HUNT, Role.HIDER, false); ClientState.paused = true; ClientState.pauseReason = "The seeker lost connection, waiting 42 s"; }, hud(140));
        for (int n = 3; n >= 1; n--) { int k = n; put(m, "countdown-" + n, () -> { match(Phase.RELEASE, Role.HIDER, false); ClientState.remainingTicks = k * 20 - 9; }, hud(140)); }
        put(m, "released", () -> match(Phase.RELEASE, Role.HIDER, false), (g, w, h) -> { hud(140).go(Headless.graphics(), w, h); ClientState.phase = Phase.HUNT; ClientState.remainingTicks = 11980; hud(12).go(clear(g, w, h), w, h); });
        put(m, "lobby", () -> { lobby(5, true); ClientState.practice = false; loading = true; }, hud(14));
        put(m, "panel-host", () -> lobby(5, true), paper(new HostScreen(), .62, .885));
        put(m, "panel-problem", () -> { lobby(1, true); ClientState.startProblems = List.of("At least 2 players are needed, 1 here now."); ClientState.settings = new MatchSettings(MatchSettings.DEFAULT.map(), 2, 185, 900, 5, false, 45, 48, ElimMode.INFECTION, IdentMode.NAMES, true, true); }, paper(new HostScreen(), .1, .1));
        put(m, "panel-guest", () -> lobby(9, false), paper(new HostScreen(), .1, .1));
        put(m, "panel-running", () -> { match(Phase.HUNT, Role.SEEKER, false); maps(6); ClientState.host = true; }, paper(new HostScreen(), .1, .1));
        put(m, "panel-taunt", () -> { match(Phase.HUNT, Role.HIDER, false); maps(6); ClientState.host = true; ClientState.tauntTicks = 131; }, paper(new HostScreen(), .1, .1));
        put(m, "players-taunt", () -> { match(Phase.HUNT, Role.HIDER, false); ClientState.tauntTicks = 60; }, paper(new PlayersScreen(), .1, .4));
        put(m, "maps", () -> { lobby(5, true); maps(6); }, paper(new MapScreen(), .5, .4));
        put(m, "maps-many", () -> { lobby(5, true); maps(17); }, paper(new MapScreen(), .1, .4));
        put(m, "players", () -> lobby(7, true), paper(new PlayersScreen(), .1, .4));
        for (int n : new int[]{1, 3, 5, 8, 16, 40}) { put(m, "results-" + n, () -> { lobby(5, n != 5); ClientState.winner = n % 2 == 0 ? Role.HIDER : Role.SEEKER; results(n); }, paper(new ResultsScreen(), .02, .02)); }
        put(m, "board", () -> lobby(5, true), (g, w, h) -> SettingsSheet.board(g, new UiBox(w / 2 - 110, h / 2 - 105, 220, 210)));
        return m;
    }
    static GuiGraphics clear(GuiGraphics g, int w, int h) { screen.out.createGraphics().drawImage(room(w * screen.scale, h * screen.scale), 0, 0, null); return g; }
    static void put(Map<String, Map.Entry<Runnable, Draw>> m, String n, Runnable r, Draw d) { m.put(n, Map.entry(r, d)); }
    static void match(Phase p, Role me, boolean lock) { ClientState.phase = p; ClientState.remainingTicks = p == Phase.PREPARE ? 2300 : 9240; people(6, me, true, lock); }
    static void lobby(int n, boolean host) { ClientState.phase = Phase.LOBBY; people(n, Role.SPECTATOR, false, false); ClientState.host = host; maps(3); }

    private static final Map<String, BufferedImage> ROOMS = new HashMap<>();
    static BufferedImage room(int w, int h) { return !screen.paint ? new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB) : ROOMS.computeIfAbsent(w + "x" + h, k -> Scene.room(w, h)); }
    static void run(Map.Entry<Runnable, Draw> e, int w, int h, int s) { reset(); e.getKey().run(); GuiGraphics g = screen.begin(room(w, h), w, h, s); e.getValue().go(g, w / s, h / s); }

    public static void main(String[] a) throws Exception {
        setup(); File dir = new File(a.length > 0 ? a[0] : "out/preview"); dir.mkdirs(); String only = a.length > 1 ? a[1] : "";
        int[][] sizes = {{1280, 720, 2}, {854, 480, 2}, {1920, 1080, 4}, {2560, 1080, 3}, {640, 480, 2}};
        for (var e : all().entrySet()) if (e.getKey().startsWith(only)) for (int[] s : sizes) { run(e.getValue(), s[0], s[1], s[2]); ImageIO.write(screen.out, "png", new File(dir, e.getKey() + "-" + s[0] + "x" + s[1] + "@" + s[2] + ".png")); }
        System.exit(0);
    }
}
