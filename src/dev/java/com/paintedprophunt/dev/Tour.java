package com.paintedprophunt.dev;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Participant;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;

/**
 * Framework of the scripted tours for real clients. "Actor" plays, "Camera" is the second player and films, "Third" exists in some tours.
 * A tour is a Scenario in its own file and runs as its own job. Every step is independent: a failure is logged and the tour goes on, a
 * missing module is a SKIP. Tours use what a player and an operator can do (keys, mouse, /paint) and read results through Services.
 */
public final class Tour {
    interface Body { void run() throws Exception; }
    interface Scenario { void run(Tour o) throws Exception; }
    /** Where to stand and what to look at. */
    record View(Vec3 feet, Vec3 target, Direction face) {}
    private static final Map<String, Scenario> TOURS = new LinkedHashMap<>();

    final TestCtx t;
    private final List<String> failed = new ArrayList<>();
    /** a = Actor, b = Camera, c = Third or null. In tour/solo only a. */
    RealClient a, b, c;
    final List<Bot> bots = new ArrayList<>();
    private int ok, skipped;

    private Tour(TestCtx t) { this.t = t; }
    /** For HarnessTests: the helpers without real clients behind them. */
    static Tour fake(TestCtx t, RealClient a, RealClient b) { Tour o = new Tour(t); o.a = a; o.b = b; return o; }

    public static void register() {
        TOURS.put("smoke", new TourSmoke()); TOURS.put("core", new TourCore()); TOURS.put("forms", new TourForms()); TOURS.put("editor", new TourEditor());
        TOURS.put("hud", new TourHud()); TOURS.put("seeker", new TourSeeker()); TOURS.put("spectate", new TourSpectate()); TOURS.put("solo", new TourSolo()); TOURS.put("play", new TourPlay()); TOURS.put("reconnect", new TourReconnect()); TOURS.put("scenery", new TourScenery()); TOURS.put("canvas", new TourCanvas()); TOURS.put("watch", new TourWatch()); TOURS.put("museum-play", new TourMuseumPlay()); TOURS.put("lobby", new TourLobby());
        for (String m : new String[]{"closing_time", "detention", "grandmas_house", "museum", "last_ride"}) TOURS.put("map-" + m.replace('_', '-'), new TourMap(m));
        TOURS.forEach((name, s) -> DevMod.addManual("tour/" + name, t -> new Tour(t).run(s)));
    }

    /** Those who are connected right now. */
    List<RealClient> clients() { return java.util.stream.Stream.of(a, b, c).filter(x -> x != null && DevNet.CLIENTS.containsValue(x)).distinct().toList(); }
    private ServerPlayer anyone() { return p(clients().getFirst()); }

    void step(String name, Body body) throws InterruptedException {
        long t0 = System.nanoTime();
        try { body.run(); if (!name.equals("cleanup") && !name.equals("gl-errors")) ok++; t.log("STEP OK " + name + " " + (System.nanoTime() - t0) / 1_000_000 + " ms"); }
        catch (DevMod.Skip s) { skipped++; t.log("STEP SKIP " + name + ": " + s.getMessage()); }
        catch (InterruptedException e) { throw e; }
        catch (Throwable e) { failed.add(name); t.log("STEP FAIL " + name + ": " + e.getMessage()); PaintedPropHunt.LOG.info("tour step {}", name, e); }
        pace(20);
        for (RealClient x : clients()) try { x.op("cam", "off"); x.op("hud", "on"); x.op("fov", 0); } catch (Throwable e) { t.log("client lost: " + e.getMessage()); }
    }

    private void run(Scenario s) throws Exception {
        boolean solo = !t.server.isDedicatedServer();
        int want = Integer.getInteger("paintedprophunt.clients", solo ? 1 : 2);
        long end = System.nanoTime() + 420_000_000_000L;
        while ((a = client("Actor")) == null | (b = client("Camera")) == null & want > 1 | (c = client("Third")) == null & want > 2) {
            if (System.nanoTime() > end) throw new AssertionError("real clients did not join: " + DevNet.CLIENTS.values().stream().map(RealClient::name).toList());
            Thread.sleep(500);
        }
        t.log(want + " clients joined, renderer " + a.state("renderer") + ", " + (solo ? "integrated" : "dedicated") + " server");
        try {
            for (RealClient x : clients()) x.op("settle", 40000);
            s.run(this);
            step("gl-errors", () -> { for (RealClient x : clients()) { var m = x.state(); t.log(x.name() + " glErrors=" + m.get("glErrors") + " heapMb=" + m.get("heapMb")); t.check("{}".equals(m.get("glErrors")), "OpenGL errors: " + m.get("glErrors")); } });
        } finally {
            if (!solo) { for (RealClient x : clients()) x.quit(); Thread.sleep(4000); } // an integrated server ends with its client, see DevMod
        }
        t.log("TOUR ok=" + ok + " skipped=" + skipped + " failed=" + failed);
        t.check(failed.isEmpty(), "tour steps failed: " + failed);
        if (skipped > 0) throw new DevMod.Skip(skipped + " of " + (ok + skipped) + " steps skipped, " + ok + " fine");
    }

    // ---- client processes, started and killed by tools/client_run.sh on request

    private void ctl(String what, String label) { PaintedPropHunt.LOG.info("[PPCTL] {} {}", what, label); }
    private static java.io.File file(String label, String end) { return new java.io.File(System.getProperty("paintedprophunt.control", "."), label + end); }
    /** Loads another process of a player ("Actor2") up to the title screen; it joins on enter(). */
    void prepare(String label) throws Exception { ctl("prepare", label); long end = System.nanoTime() + 240_000_000_000L; while (!file(label, ".ready").exists()) { if (System.nanoTime() > end) throw new AssertionError(label + " did not reach the title screen"); Thread.sleep(500); } }
    RealClient enter(String label) throws Exception {
        String name = label.replaceAll("[0-9]", ""); file(label, ".go").createNewFile(); long end = System.nanoTime() + 60_000_000_000L; RealClient x;
        while ((x = client(name)) == null) { if (System.nanoTime() > end) throw new AssertionError(label + " did not join"); Thread.sleep(200); }
        t.ticks(10); x.op("settle", 40000); return x;
    }
    /** The process dies on the spot, without a goodbye. */
    void kill(String label, RealClient x) throws Exception { java.util.UUID id = x.player.getUUID(); ctl("kill", label); long end = System.nanoTime() + 60_000_000_000L; while (t.get(() -> t.server.getPlayerList().getPlayer(id) != null)) { if (System.nanoTime() > end) throw new AssertionError(label + " is still online"); Thread.sleep(200); } t.ticks(3); }
    /** The player quits the game normally. */
    void leave(String label, RealClient x) throws Exception { java.util.UUID id = x.player.getUUID(); ctl("expect", label); x.quit(); long end = System.nanoTime() + 60_000_000_000L; while (t.get(() -> t.server.getPlayerList().getPlayer(id) != null)) { if (System.nanoTime() > end) throw new AssertionError(label + " is still online"); Thread.sleep(200); } t.ticks(3); }

    private static RealClient client(String name) { return DevNet.CLIENTS.values().stream().filter(x -> x.name().equals(name)).findFirst().orElse(null); }

    // ---- filming

    void shot(RealClient x, String name) { t.log("shot " + name + " " + x.op("shot", name)); }
    void film(RealClient x, Vec3 eye, Vec3 target, String shot) {
        x.op("hud", "off"); x.op("cam", eye.x, eye.y, eye.z, target.x, target.y, target.z);
        String s = x.op("settle", 12000);
        t.log("shot " + shot + " " + x.op("shot", shot) + (s.startsWith("ok") ? "" : " (world still loading)"));
    }
    void track(RealClient x, Entity e, double dist, double height, double side) { x.op("hud", "off"); x.op("track", e.getId(), dist, height, side); }
    /** One picture on both clients at the same moment. */
    void both(String nameA, String nameB) { var x = a.go("shot", nameA); var y = b.go("shot", nameB); t.log("shot " + nameA + " " + x.done()); t.log("shot " + nameB + " " + y.done()); }
    /** Slow motion: software rendering manages a few pictures a second, so fast things are played slower. 20 is normal. */
    void pace(double ticksPerSecond) { t.run(() -> t.server.tickRateManager().setTickRate((float) ticksPerSecond)); }
    void tap(RealClient x, String key) throws InterruptedException { x.op("key", "key.keyboard." + key, "hold", 2); t.ticks(5); }

    // ---- session and match, through the operator commands

    /** Runs a command as this player with operator rights and returns what it answered. */
    String cmd(RealClient x, String line) {
        return t.get(() -> {
            if (t.server.getCommands().getDispatcher().getRoot().getChild(line.split(" ")[0]) == null) throw new DevMod.Skip("/" + line.split(" ")[0] + " does not exist yet");
            StringBuilder s = new StringBuilder();
            CommandSource out = new CommandSource() {
                @Override public void sendSystemMessage(Component m) { s.append(m.getString()).append(' '); }
                @Override public boolean acceptsSuccess() { return true; }
                @Override public boolean acceptsFailure() { return true; }
                @Override public boolean shouldInformAdmins() { return false; }
            };
            t.server.getCommands().performPrefixedCommand((t.server.getPlayerList().getPlayer(x.player.getUUID()) == null ? anyone() : p(x)).createCommandSourceStack().withSource(out).withPermission(4), line);
            t.log("/" + line + " -> " + s.toString().trim());
            return s.toString().trim();
        });
    }

    static boolean inert(Object service) { return service.getClass().getName().startsWith("com.paintedprophunt.api.") || service.getClass().getName().startsWith("com.paintedprophunt.client.ClientServices"); }
    void need(Object service, String module) { if (inert(service)) throw new DevMod.Skip(module + " module is still the inert default"); }
    void needPhase(Phase p) { need(Services.game, "game"); if (t.get(() -> Services.game.phase()) != p) throw new DevMod.Skip("the match is not in " + p); }

    /** Everybody is in the lobby of an open session. */
    void lobby() throws Exception {
        need(Services.game, "game");
        if (!t.get(() -> Services.game.open()) || t.get(() -> Services.game.phase()) != Phase.LOBBY) cmd(a, "paint lobby");
        t.until(600, "an open lobby", () -> Services.game.open() && Services.game.phase() == Phase.LOBBY);
        t.until(200, "every client is a participant", () -> clients().stream().allMatch(x -> of(x) != null));
    }

    /** Participant record; the server object of a client is replaced when it changes dimension, so always ask by id. Server thread. */
    Participant of(RealClient x) { return Services.game.get(x.player.getUUID()); }
    ServerPlayer p(RealClient x) { ServerPlayer p = t.server.getPlayerList().getPlayer(x.player.getUUID()); if (p == null) throw new AssertionError(x.name() + " left"); return p; }
    ServerLevel level() { MapService.Arena m = Services.maps.arena(); return m != null ? m.level() : anyone().serverLevel(); }

    /** Starts a match and gives these clients their roles while preparing. Bots are the remaining hiders. */
    /* With seeker null every client hides and the first bot seeks. */
    void match(RealClient seeker, int extraHiders) throws Exception {
        lobby();
        while (bots.size() < extraHiders) bots.add(t.bot("Bot" + bots.size()));
        t.ticks(10);
        String said = cmd(a, "paint start");
        try { t.until(1200, "preparation", () -> Services.game.phase() == Phase.PREPARE); } catch (AssertionError e) { throw new AssertionError("no match after /paint start: " + said + "; problems shown: " + a.state("problems")); }
        t.ticks(10);
        role(seeker != null ? seeker.name() : bots.getFirst().player.getScoreboardName(), Role.SEEKER);
        for (RealClient x : clients()) if (x != seeker) role(x.name(), Role.HIDER);
        for (Bot x : bots) if (seeker != null || x != bots.getFirst()) role(x.player.getScoreboardName(), Role.HIDER);
        t.check(t.get(() -> Services.game.phase()) == Phase.PREPARE, "still preparing after the roles were set");
        cmd(a, "paint time set 600");
        for (RealClient x : clients()) { x.op("settle", 40000); String role = x.state("body." + x.name()); t.check(role.startsWith((x == seeker ? "SEEKER" : "HIDER") + ",true"), x.name() + " shows as " + role); }
    }
    private void role(String name, Role r) throws InterruptedException {
        if (t.get(() -> Services.game.all().stream().anyMatch(p -> p.name.equals(name) && p.role == r && p.alive))) return;
        cmd(a, "paint role " + name + " " + r.name().toLowerCase());
        t.until(40, name + " becomes " + r, () -> Services.game.all().stream().anyMatch(p -> p.name.equals(name) && p.role == r && p.alive));
        t.ticks(5);
    }

    /** From preparation through the countdown to the hunt. */
    void hunt() throws Exception {
        needPhase(Phase.PREPARE);
        cmd(a, "paint skip");
        t.until(400, "hunt", () -> Services.game.phase() == Phase.HUNT);
        t.ticks(5);
    }

    void end() throws Exception {
        if (!inert(Services.game) && t.get(() -> Services.game.phase().inMatch())) { cmd(a, "paint stop"); t.until(600, "lobby after /paint stop", () -> Services.game.phase() == Phase.LOBBY); }
        t.run(() -> bots.forEach(Bot::disconnect)); bots.clear(); t.ticks(5);
    }

    // ---- places in the arena, found by what stands there

    /** Free standing place for a body, feet at the cell's floor. Server thread. */
    boolean free(ServerLevel l, BlockPos feet, int height) {
        for (int y = 0; y < height; y++) if (!l.getBlockState(feet.above(y)).getCollisionShape(l, feet.above(y)).isEmpty() || !l.getFluidState(feet.above(y)).isEmpty()) return false;
        return l.getBlockState(feet.below()).isFaceSturdy(l, feet.below(), Direction.UP) && Services.maps.arena().play().contains(Vec3.atBottomCenterOf(feet));
    }

    private static boolean empty(ServerLevel l, BlockPos p) { for (int y = 0; y < 3; y++) if (!l.getBlockState(p.above(y)).isAir()) return false; return true; }

    interface Sided { boolean test(ServerLevel l, BlockPos p, Direction side); }
    /** Like find, but the wanted side of the block itself must be the one in sight, for example a furnace's front. */
    View findSide(String what, Sided want) {
        AssertionError none = null;
        for (Direction d : Direction.Plane.HORIZONTAL) try { return find(what, (l, p) -> want.test(l, p, d), d).getFirst(); } catch (AssertionError e) { none = e; }
        throw none;
    }

    /** Placed blocks of the arena that match and can be seen from a reachable standing place, best view first. */
    List<View> find(String what, BiPredicate<ServerLevel, BlockPos> want, Direction only) {
        need(Services.maps, "map");
        List<View> out = t.get(() -> {
            var m = Services.maps.arena(); List<View> l = new ArrayList<>();
            if (m == null) throw new DevMod.Skip("no arena");
            var box = m.play();
            for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX - .01, box.maxY - .01, box.maxZ - .01))) {
                if (!want.test(m.level(), p) || !Services.maps.copyable(m.level(), p) || m.waiting().contains(Vec3.atCenterOf(p))) continue;
                View v = stand(m.level(), p.immutable(), only);
                if (v != null) l.add(v);
            }
            Vec3 near = m.hiders().getFirst().pos(); l.removeIf(v -> Math.abs(v.feet.y - near.y) > 5); // wall tops and roofs are out of bounds
            l.sort(Comparator.comparingDouble(v -> v.feet.distanceTo(near)));
            return l;
        });
        t.check(!out.isEmpty(), "the arena has a visible " + what);
        return out;
    }
    View find(String what, BiPredicate<ServerLevel, BlockPos> want) { return find(what, want, null).getFirst(); }
    View block(String what, Class<?> block) { return find(what, (l, p) -> block.isInstance(l.getBlockState(p).getBlock())); }

    /** A place within reach of a block whose outline is in clear sight from a half-size body's eyes. */
    private View stand(ServerLevel l, BlockPos target, Direction only) {
        var shape = l.getBlockState(target).getShape(l, target);
        return shape.isEmpty() ? null : stand(l, target, shape.bounds().getCenter().add(Vec3.atLowerCornerOf(target)), only, .81);
    }
    /** The same for one point of a block and any eye height. */
    View stand(ServerLevel l, BlockPos target, Vec3 mid, Direction only, double eyes) {
        List<BlockPos> spots = new ArrayList<>();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int y = -3; y <= 1; y++) if (x != 0 || z != 0) spots.add(target.offset(x, y, z));
        spots.sort(Comparator.comparingDouble(q -> Math.abs(Vec3.atBottomCenterOf(q).distanceTo(mid) - 2.4)));
        for (BlockPos q : spots) {
            Vec3 feet = Vec3.atBottomCenterOf(q), eye = feet.add(0, eyes, 0);
            if (eye.distanceTo(mid) > 3.6 || !free(l, q, 2)) continue;
            var hit = l.clip(new ClipContext(eye, eye.lerp(mid, 1.02), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, anyone()));
            if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(target) && (only == null || hit.getDirection() == only)) return new View(feet, mid, hit.getDirection());
        }
        return null;
    }

    /** Open floor of w x d cells, three high, so that nothing disturbs a picture. Returns the low corner. */
    BlockPos open(int w, int d) {
        need(Services.maps, "map");
        BlockPos r = t.get(() -> {
            var m = Services.maps.arena(); if (m == null) throw new DevMod.Skip("no arena");
            var box = m.play(); Vec3 near = m.hiders().getFirst().pos(); BlockPos best = null; double far = 1e9;
            for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX + 1, Math.max(box.minY, near.y - 2), box.minZ + 1), BlockPos.containing(box.maxX - w - 1, Math.min(box.maxY - 3, near.y + 2), box.maxZ - d - 1))) {
                double away = Vec3.atCenterOf(p).distanceTo(near); if (away >= far) continue; // roofs and corners behind the walls are out of bounds
                boolean good = true;
                for (int x = 0; x < w && good; x++) for (int z = 0; z < d && good; z++) good = empty(m.level(), p.offset(x, 0, z)) && free(m.level(), p.offset(x, 0, z), 3) && !m.waiting().contains(Vec3.atCenterOf(p.offset(x, 0, z)));
                if (good) { best = p.immutable(); far = away; }
            }
            return best;
        });
        t.check(r != null, "the arena has an open floor of " + w + "x" + d);
        return r;
    }

    /** A camera position that sees the target clearly, as near to the preferred direction as walls allow. */
    Vec3 see(Vec3 target, Vec3 prefer, double dist) {
        Vec3 dir = prefer.normalize();
        return t.get(() -> {
            Vec3 best = target.add(dir.scale(dist)); double score = -99;
            for (int turn = 0; turn <= 180; turn += 15) for (int side = -1; side <= 1; side += 2) for (double up : new double[]{.35, .15, .6}) {
                Vec3 d = new Vec3(dir.x, 0, dir.z).normalize().yRot((float) Math.toRadians(turn * side)).add(0, up, 0).normalize();
                Vec3 from = target.add(d.scale(.9)), to = target.add(d.scale(dist + .3));
                if (!level().getBlockState(BlockPos.containing(from)).getVisualShape(level(), BlockPos.containing(from), net.minecraft.world.phys.shapes.CollisionContext.empty()).isEmpty()) continue;
                double free = level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, anyone())).getLocation().distanceTo(target) - .3, v = free * 1.5 - turn / 25.0;
                if (v > score) { score = v; best = target.add(d.scale(free)); }
            }
            return best;
        });
    }

    void place(ServerPlayer who, Vec3 feet, Vec3 lookAt) {
        Vec3 v = lookAt.subtract(feet.add(0, .81, 0));
        who.connection.teleport(feet.x, feet.y, feet.z, (float) Math.toDegrees(Math.atan2(-v.x, v.z)), (float) -Math.toDegrees(Math.atan2(v.y, Math.hypot(v.x, v.z))));
    }
    void place(RealClient x, Vec3 feet, Vec3 lookAt) throws InterruptedException { t.run(() -> { Participant q = of(x); if (q != null && q.lock.isPresent()) Services.forms.unlock(q); place(p(x), feet, lookAt); }); t.ticks(6); }
    void aim(RealClient x, Vec3 at) throws InterruptedException { x.op("aim", at.x, at.y, at.z); t.ticks(3); }

    /** Walks up to a block or creature and right-clicks it, as a player does. Returns the form key now worn. */
    String copy(RealClient x, View v) throws InterruptedException { if (!form(x).equals("humanoid")) { t.run(() -> Services.forms.unlock(of(x))); tap(x, "r"); } place(x, v.feet, v.target); return copyAt(x, v.target); }
    String copyAt(RealClient x, Vec3 target) throws InterruptedException { aim(x, target); x.op("mouse", 1, "hold", 2); t.ticks(8); return form(x); }
    String form(RealClient x) { return t.get(() -> of(x).appearance.formKey()); }
    boolean locked(RealClient x) { return t.get(() -> of(x).lock.isPresent()); }

    /** Holds Shift until the server accepts a lock. The aim must already be right. */
    void lock(RealClient x, String what) throws InterruptedException {
        x.op("key", "key.keyboard.left.shift", "down");
        try { t.until(90, what, () -> of(x).lock.isPresent()); } finally { x.op("key", "key.keyboard.left.shift", "up"); }
        t.ticks(5); t.check(locked(x), "releasing Shift keeps the lock");
    }

    void editor(RealClient x, boolean open) throws InterruptedException {
        if (x.state("editor").equals("true") != open) tap(x, open ? "f" : "escape");
        for (int i = 0; i < 20 && x.state("editor").equals("true") != open; i++) t.ticks(3);
        t.check(x.state("editor").equals("true") == open, "the editor is " + (open ? "open after F" : "closed after Escape"));
    }

    /** Puts the seeker where nothing stands between its eyes and the hider, looking at it. Returns the middle of the form. */
    Vec3 opposite(RealClient seeker, RealClient hider, double dist) throws InterruptedException {
        return opposite(seeker, dist, () -> p(hider));
    }
    Vec3 opposite(RealClient seeker, double dist, java.util.function.Supplier<Entity> body) throws InterruptedException {
        Vec3 target = t.get(() -> body.get().position().add(0, Services.forms.height(BodyView.of(body.get())) / 2, 0));
        Vec3 from = t.get(() -> {
            for (int i = 0; i < 32; i++) for (double d : new double[]{dist, dist - 1.5, dist + 1.5}) {
                double g = Math.PI * i / 16; BlockPos q = BlockPos.containing(target.x + Math.sin(g) * d, target.y, target.z + Math.cos(g) * d);
                Vec3 eye = Vec3.atBottomCenterOf(q).add(0, 2.43, 0);
                if (free(level(), q, 4) && level().clip(new ClipContext(eye, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p(seeker))).getLocation().distanceTo(target) < .9) return Vec3.atBottomCenterOf(q);
            }
            return null;
        });
        t.check(from != null, "a free place for the seeker");
        place(seeker, from, target); return target;
    }

    /** Shoots from different places until the hider is out, as a player would. */
    void eliminate(RealClient seeker, RealClient hider) throws InterruptedException { eliminate(seeker, hider, null); }
    /** film: a third client that films the burst and the flight from the side, in slow motion. */
    void eliminate(RealClient seeker, RealClient hider, RealClient film) throws InterruptedException {
        for (double dist : new double[]{4, 3, 6, 5}) {
            Vec3 at = opposite(seeker, hider, dist);
            if (film != null) {
                Vec3 d = at.subtract(t.get(() -> p(seeker).getEyePosition())).multiply(1, 0, 1).normalize(), eye = see(at.add(0, .4, 0), new Vec3(-d.z, 0, d.x).subtract(d.scale(.5)), 5.5), look = at.add(d.scale(1.5)).add(0, .3, 0);
                film.op("hud", "off"); film.op("cam", eye.x, eye.y, eye.z, look.x, look.y, look.z); film.op("settle", 8000);
                t.ticks(42); aim(seeker, at); pace(5);
                try { var f = film.go("burst", "flight-" + (int) dist, "0,1,2,3,4,5,6,8,10,12,14,17,20,25,30,40"); seeker.op("mouse", 0, "hold", 1); f.done(); } finally { pace(20); }
            } else shoot(seeker, at);
            for (int i = 0; i < 10; i++) { if (!t.get(() -> of(hider).livingHider())) return; t.ticks(1); }
            shot(seeker, "missed-from-" + (int) dist);
        }
        throw new AssertionError("four aimed shots did not hit " + hider.name());
    }
    /** One aimed left click after the rifle is ready. */
    void shoot(RealClient seeker, Vec3 at) throws InterruptedException { t.ticks(42); aim(seeker, at); seeker.op("mouse", 0, "hold", 2); t.ticks(4); }

    /** Every control must be inside the window and none may lie on another, unless it contains it. */
    void layout(RealClient x, String where) {
        var s = x.state(); String[] w = s.get("window").split("x"); double g = Double.parseDouble(s.get("guiScale")), W = Double.parseDouble(w[0]) / g, H = Double.parseDouble(w[1]) / g;
        List<String> bad = new ArrayList<>(), names = new ArrayList<>(); List<double[]> r = new ArrayList<>();
        for (String l : x.op("widgets").split("\n")) { String[] f = l.split(";"); if (f.length < 3) continue; names.add(f[0]); r.add(java.util.Arrays.stream(f[f.length - 2].split(",")).mapToDouble(Double::parseDouble).toArray()); }
        for (int i = 0; i < r.size(); i++) {
            double[] p = r.get(i); if (p[0] < -1 || p[1] < -1 || p[0] + p[2] > W + 1 || p[1] + p[3] > H + 1) bad.add(names.get(i) + " leaves the window");
            for (int j = 0; j < i; j++) {
                double[] q = r.get(j); double ox = Math.min(p[0] + p[2], q[0] + q[2]) - Math.max(p[0], q[0]), oy = Math.min(p[1] + p[3], q[1] + q[3]) - Math.max(p[1], q[1]);
                if (ox > 1 && oy > 1 && ox * oy < .95 * Math.min(p[2] * p[3], q[2] * q[3])) bad.add(names.get(i) + " overlaps " + names.get(j));
            }
        }
        t.log("LAYOUT " + where + ": " + r.size() + " controls, " + (bad.isEmpty() ? "clean" : bad));
        t.check(bad.isEmpty(), where + ": " + bad);
    }

    /** The open screen at GUI scales 1 to 4 and in a small window, one picture and one layout check each. */
    void scales(RealClient x, String name) throws InterruptedException {
        List<String> bad = new ArrayList<>();
        try {
            for (int[] v : new int[][]{{1, 1280, 720}, {2, 1280, 720}, {3, 1280, 720}, {4, 1920, 1000}, {4, 2560, 1440}, {2, 854, 480}, {0, 640, 480}}) {
                x.op("size", v[1], v[2]); x.op("gui", v[0]); t.ticks(6);
                String n = name + "-" + v[1] + "-gui" + (v[0] == 0 ? "auto" : v[0]); shot(x, n);
                try { layout(x, n); } catch (AssertionError e) { bad.add(e.getMessage()); }
            }
        } finally { x.op("size", 1280, 720); x.op("gui", 2); t.ticks(4); }
        t.check(bad.isEmpty(), String.join(" / ", bad));
    }

    /** A face as the client draws it. normal and centre are in the world, rest is the normal in the unturned form, so it does not depend on where the body looks. */
    record Face(int id, String name, int w, int h, Vec3 normal, Vec3 centre, Vec3 rest) {}
    List<Face> faces(RealClient viewer, RealClient body) {
        int id = t.get(() -> p(body).getId()); List<Face> l = new ArrayList<>();
        for (String r : viewer.op("faces", id).split("\n")) { String[] f = r.split(";"); if (f.length == 7) l.add(new Face(Integer.parseInt(f[0]), f[1], Integer.parseInt(f[2]), Integer.parseInt(f[3]), vec(f[4]), vec(f[5]), vec(f[6]))); }
        if (l.isEmpty()) throw new DevMod.Skip("render module draws no mesh yet");
        return l;
    }
    static Vec3 vec(String s) { String[] v = s.split(","); return new Vec3(Double.parseDouble(v[0]), Double.parseDouble(v[1]), Double.parseDouble(v[2])); }
    /** Largest face that looks this way in the unturned form. */
    Face face(List<Face> l, Direction d) {
        return l.stream().filter(f -> f.rest.dot(Vec3.atLowerCornerOf(d.getNormal())) > .9).max(Comparator.comparingInt(f -> f.w * f.h)).orElseThrow(() -> new AssertionError("no face looks " + d));
    }
    /** Server truth of the current painting, as PaintSum. */
    String painting(RealClient x) { return t.get(() -> PaintSum.of(Services.paint.get(x.player.getUUID(), of(x).appearance.formKey()))); }
    int revision(RealClient x) { return t.get(() -> { var g = Services.paint.get(x.player.getUUID(), of(x).appearance.formKey()); return g == null ? 0 : g.revision; }); }
    /** Picture of a player's current form as another client holds it: "revision|PaintSum". */
    String seen(RealClient viewer, RealClient body) { return viewer.op("paintsum", body.player.getUUID(), form(body)); }
    /** Waits until a client holds exactly the server's picture. */
    void synced(RealClient viewer, RealClient body) throws InterruptedException {
        String got = "", want = "";
        for (int i = 0; i < 25; i++) { want = revision(body) + "|" + painting(body); got = seen(viewer, body); if (got.equals(want)) return; t.ticks(4); }
        throw new AssertionError(viewer.name() + " holds " + got + " but the server has " + want);
    }
    /** Clicks the first control whose name matches one of these expressions; false when there is none. */
    boolean click(RealClient x, String... names) throws InterruptedException {
        for (String n : names) { String r = x.op("click", n); if (!r.equals("absent")) { t.ticks(3); return true; } }
        return false;
    }
    /** Clicks the palette's nearest swatch and returns its colour. */
    int swatch(RealClient x, int rgb) throws InterruptedException { int c = nearest(palette(x), rgb); mustClick(x, String.format("#%06x", c)); return c; }
    int[] palette(RealClient x) { return java.util.Arrays.stream(x.op("widgets").split("\n")).filter(l -> l.matches("#[0-9a-f]{6};.*")).mapToInt(l -> Integer.parseInt(l.substring(1, 7), 16)).toArray(); }
    static int nearest(int[] all, int c) {
        int best = c; double d = 1e9;
        for (int p : all) { double r = (p >> 16 & 255) - (c >> 16 & 255), g = (p >> 8 & 255) - (c >> 8 & 255), b = (p & 255) - (c & 255), e = 2 * r * r + 4 * g * g + 3 * b * b; if (e < d) { d = e; best = p; } }
        return best;
    }
    /** width, height, colours of a texture as the client has it loaded. */
    int[] texels(RealClient x, String texture) { String[] s = x.op("texels", texture).split(" "); int[] r = new int[s.length]; for (int i = 0; i < s.length; i++) r[i] = i < 2 ? Integer.parseInt(s[i]) : Integer.parseInt(s[i], 16); return r; }
    /** Screen colours at world points, -1 outside the window. */
    int[] pixels(RealClient x, List<Vec3> at) {
        int[] out = new int[at.size()];
        for (int from = 0; from < at.size(); from += 600) { // one request has to fit into a 32 KB string
            StringBuilder s = new StringBuilder(); for (Vec3 p : at.subList(from, Math.min(at.size(), from + 600))) s.append(s.isEmpty() ? "" : ";").append(String.format(java.util.Locale.ROOT, "%.3f,%.3f,%.3f", p.x, p.y, p.z));
            int i = from; for (String v : x.op("pixels", s).split(" ")) out[i++] = v.equals("none") ? -1 : Integer.parseInt(v, 16);
        }
        return out;
    }
    static double luma(int c) { return .299 * (c >> 16 & 255) + .587 * (c >> 8 & 255) + .114 * (c & 255); }

    /** Paints a 16 x 16 texture onto a full face with the ordinary tools: fill, then one drag per run of equal texels. Brush size must be 4. */
    void copyPicture(RealClient x, int entity, Face f, String texture) throws InterruptedException {
        int[] tex = texels(x, texture), pal = palette(x), c = new int[256];
        java.util.Map<Integer, List<String>> runs = new LinkedHashMap<>(); java.util.Map<Integer, Integer> count = new java.util.HashMap<>();
        for (int i = 0; i < 256; i++) { c[i] = nearest(pal, tex[i + 2]); count.merge(c[i], 1, Integer::sum); }
        int ground = count.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
        for (int row = 0; row < 16; row++) for (int col = 0, from; col < 16; ) {
            from = col; int v = c[row * 16 + col]; while (++col < 16 && c[row * 16 + col] == v) {}
            if (v != ground) runs.computeIfAbsent(v, k -> new ArrayList<>()).add((from * 4 + 2.5) / 64 + "," + (row * 4 + 2.5) / 64 + (col - from == 1 ? "" : ";" + ((col - 1) * 4 + 2.5) / 64 + "," + (row * 4 + 2.5) / 64));
        }
        mustClick(x, String.format("#%06x", ground)); mustClick(x, "fill"); x.op("point", entity, f.id, .5, .5); x.op("mouse", 0, "hold", 1); t.ticks(3); mustClick(x, "pencil");
        for (var e : runs.entrySet()) { mustClick(x, String.format("#%06x", e.getKey())); for (int i = 0; i < e.getValue().size(); i += 40) x.op("stroke", entity, f.id, String.join("/", e.getValue().subList(i, Math.min(e.getValue().size(), i + 40))), 1); }
        t.ticks(10);
        // every texel must have arrived exactly where the cursor was
        int wrong = t.get(() -> { var q = of(x); var g = Services.paint.get(q.id, q.appearance.formKey()).get(f.id); int n = 0; for (int i = 0; i < 4096; i++) if ((g.px[i] & 0xFFFFFF) != c[i / 64 / 4 * 16 + i % 64 / 4]) n++; return n; });
        t.log(texture + " painted with " + runs.values().stream().mapToInt(List::size).sum() + " drags in " + (runs.size() + 1) + " colours, wrong pixels " + wrong);
        t.check(wrong == 0, wrong + " of 4096 pixels are not what the cursor painted");
    }
    void mustClick(RealClient x, String... names) throws InterruptedException { if (!click(x, names)) throw new AssertionError("no control called " + String.join(" or ", names) + "; the screen offers: " + x.op("widgets").replace('\n', ' ')); }
    void wait(int ticks, String what, BooleanSupplier c) throws InterruptedException { t.until(ticks, what, c); }

    static LivingEntity creature(ServerLevel l, net.minecraft.world.phys.AABB box, String type) {
        return l.getEntitiesOfClass(LivingEntity.class, box, e -> !(e instanceof net.minecraft.world.entity.player.Player) && e.isAlive() && net.minecraft.world.entity.EntityType.getKey(e.getType()).getPath().equals(type)).stream().findFirst().orElse(null);
    }
}
