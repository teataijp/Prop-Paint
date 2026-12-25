package com.paintedprophunt.dev;

import com.paintedprophunt.api.*;
import com.paintedprophunt.core.*;
import com.paintedprophunt.dev.ScenarioTests.Pal;
import com.paintedprophunt.dev.ScenarioTests.Play;
import com.paintedprophunt.form.FormNet;
import com.paintedprophunt.form.Placement;
import com.paintedprophunt.game.GameNet.Act;
import com.paintedprophunt.map.Dims;
import com.paintedprophunt.scenery.Scenery;
import com.paintedprophunt.taunt.TauntNet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.*;
import java.util.function.Consumer;

/**
 * match/&lt;map&gt;: one whole match on each of the five maps by players who only send packets, then the next map on top of it.
 * roam/&lt;map&gt;: bodies with vanilla's own movement wander about for minutes; whoever leaves the map or cannot get away is written down. Not part of "all".
 */
public final class MatchTests {
    static final String[] MAPS = {"museum", "closing_time", "detention", "grandmas_house", "last_ride"};
    private static final MatchSettings D = MatchSettings.DEFAULT;
    /** What stood on each map the first time it was built here. Every later time has to look the same, whatever was there before. */
    private static final Map<String, String> SEEN = new HashMap<>();

    public static void register() {
        for (int i = 0; i < MAPS.length; i++) { int k = i; add("match/" + MAPS[i], false, (t, g) -> match(t, g, k)); add("roam/" + MAPS[i], true, (t, g) -> roam(t, g, MAPS[k])); }
    }

    private static void add(String name, boolean manual, ScenarioTests.Body body) {
        DevMod.Test test = t -> {
            Play g = new Play(t); t.run(() -> NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ServerTickEvent.Post.class, g.tick));
            try { body.run(t, g); }
            finally { t.run(() -> { t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint close"); for (String n : t.server.getPlayerList().getOps().getUserList()) t.server.getProfileCache().get(n).ifPresent(t.server.getPlayerList()::deop); NeoForge.EVENT_BUS.unregister(g.tick); t.server.tickRateManager().setTickRate(20); }); }
        };
        if (manual) DevMod.addManual(name, test); else DevMod.add(name, test);
    }

    private static MatchSettings rules(String map, ElimMode mode) { return new MatchSettings("paintedprophunt:" + map, 1, 180, 600, 0, true, 15, 32, mode, IdentMode.OFF, false, false); }
    private static String at(Vec3 v) { return String.format(Locale.ROOT, "%.1f,%.1f,%.1f", v.x - off.x, v.y - off.y, v.z - off.z); }
    /** World minus map coordinates, so that messages name places as map.json does. */
    private static Vec3 off = Vec3.ZERO;
    private static void offset(TestCtx t, String map) throws Exception {
        try (var in = t.server.getResourceManager().open(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("paintedprophunt", "paintedprophunt_maps/" + map + "/map.json"))) {
            var p = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("bounds").getAsJsonArray("from");
            off = Vec3.atLowerCornerOf(Dims.ORIGIN).subtract(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble());
        }
    }

    /** Longest tick and heap after a collection. */
    private static final class Clock { long begin, worst, ticks; final Consumer<ServerTickEvent.Pre> pre = e -> begin = System.nanoTime(); final Consumer<ServerTickEvent.Post> post = e -> { if (begin != 0) { worst = Math.max(worst, System.nanoTime() - begin); ticks++; } };
        void on(TestCtx t) { t.run(() -> { begin = worst = ticks = 0; NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ServerTickEvent.Pre.class, pre); NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ServerTickEvent.Post.class, post); }); }
        long off(TestCtx t) { t.run(() -> { NeoForge.EVENT_BUS.unregister(pre); NeoForge.EVENT_BUS.unregister(post); }); return worst / 1_000_000; }
    }
    private static long heap() { for (int i = 0; i < 3; i++) System.gc(); Runtime r = Runtime.getRuntime(); return (r.totalMemory() - r.freeMemory()) >> 20; }

    private static void match(TestCtx t, Play g, int index) throws Exception {
        String map = MAPS[index]; ElimMode mode = index % 2 == 0 ? ElimMode.INFECTION : ElimMode.FOLLOW;
        List<Pal> all = ScenarioTests.open(g, rules(map, mode), "Ada", "Ben", "Cid", "Dot", "Eve", "Fay"); Pal host = all.getFirst(); offset(t, map); t.ticks(40); long before = heap();
        begin(t, g, host, map); Pal s = g.one(Role.SEEKER); MapService.Arena a = Services.maps.arena();
        t.check(a.info().id().equals("paintedprophunt:" + map), "the chosen map: " + a.info().id());
        t.run(() -> { for (Pal p : all) t.check(p.sp().level() == a.level() && a.play().contains(p.sp().position()) && a.waiting().contains(p.sp().position()) == (p == s), p.me().name + " in the right room"); });
        t.run(() -> t.server.tickRateManager().setTickRate(100));
        // the waiting room holds in every direction
        for (int d = 0; d < 4; d++) { int k = d; t.run(() -> s.bot.walk = Vec3.atLowerCornerOf(Direction.from2DDataValue(k).getNormal()).scale(.3)); t.ticks(40); t.check(a.waiting().contains(s.sp().position()), "nobody leaves the waiting room"); }
        t.run(() -> { s.bot.walk = Vec3.ZERO; a.level().getAllEntities(); });
        // hiders try all the places where hiders start: copy what stands there, lock onto something near
        List<Pal> h = g.hiders(); int places = 0, copies = 0, locks = 0; Set<String> kinds = new TreeSet<>(); StringBuilder no = new StringBuilder();
        for (int i = 0; i < a.hiders().size(); i++) {
            Pal p = h.get(i % h.size()); Vec3 at = a.hiders().get(i).pos(); places++;
            t.run(() -> { if (p.me().lock.isPresent()) p.form(FormNet.Op.UNLOCK, Vec3.ZERO); }); t.ticks(5); t.run(() -> { p.form(FormNet.Op.REVERT, Vec3.ZERO); Vec3 was = p.sp().position(); for (Pal q : h) if (q != p && q.me().lock.isEmpty() && q.sp().position().distanceTo(at) < 2) q.sp().connection.teleport(was.x, was.y, was.z, 0, 0); }); t.ticks(5); t.run(() -> p.sp().connection.teleport(at.x, at.y, at.z, 0, 0)); t.ticks(4);
            if (!become(t, p)) { no.append(" nothing to copy at ").append(at(at)).append(';'); continue; }
            copies++; kinds.add(p.me().appearance.anchor().getBlock().builtInRegistryHolder().key().location().getPath()); t.run(() -> p.sp().connection.teleport(at.x, at.y, at.z, 0, 0)); t.ticks(4);
            if (settle(t, p)) locks++; else no.append(" no place to lock at ").append(at(at)).append(" as ").append(p.me().appearance.anchor().getBlock().getDescriptionId()).append(';');
        }
        t.log(map + ": " + places + " places, " + copies + " copies, " + locks + " locks, as " + kinds + no);
        t.check(copies == places && locks >= places - 1 && kinds.size() >= 4, "hiders become blocks everywhere:" + no);
        t.check(h.stream().filter(p -> p.me().lock.isPresent()).count() >= 4, "hiders sit");
        g.console("paint time set 1"); g.phase(Phase.HUNT); t.ticks(90); t.run(() -> all.forEach(p -> p.heard.clear()));
        // out of the release on foot, to a hider who sits somewhere on the map
        Pal prey = null; List<Vec3> way = null; for (Pal p : h) if (p.me().lock.isPresent()) { List<Vec3> w = t.get(() -> path(s.sp(), s.sp().position(), v -> sees(s.sp(), v, p))); if (w != null && (way == null || w.size() > way.size())) { way = w; prey = p; } }
        t.check(way != null, "a way from the release to a hider"); int steps = walk(t, s, way, map); t.check(!a.waiting().contains(s.sp().position()), "outside");
        List<Vec3> way0 = way; Pal x = prey; Vec3 spot = x.sp().position(); t.log(map + ": seeker walked " + way.size() + " blocks in " + steps / 20 + " s of play to a locked " + x.me().appearance.anchor().getBlock().getDescriptionId() + " at " + at(spot));
        t.run(() -> s.heard.clear()); t.until(400, "a forced taunt", () -> !s.got(TauntNet.Play.class).isEmpty()); TauntNet.Play loud = s.got(TauntNet.Play.class).getFirst(); long due = g.game().huntTicks() % 300; t.check(Math.min(due, 300 - due) <= 6 && !loud.notes().isEmpty(), "on time with somebody near: " + loud);
        t.run(() -> { Vec3 end = way0.getLast(); t.check(end.distanceTo(s.sp().position()) < .8, "at the end of the way"); s.sp().connection.teleport(end.x, end.y + .01, end.z, 0, 0); }); t.ticks(4); // the last hand's breadth
        Vec3 aim = t.get(() -> target(s.sp(), s.sp().getEyePosition(), x)); t.check(aim != null, "in sight at the end of the way: " + at(s.sp().position()) + " wanted " + at(way0.getLast()) + ", " + x.me().lock + ", planned " + t.get(() -> sees(s.sp(), way0.getLast(), x)) + ", eye " + s.sp().getEyeHeight() + " prone " + s.me().prone); t.run(() -> s.fire(aim, 0)); t.ticks(4);
        if (mode == ElimMode.INFECTION) { t.check(x.me().livingSeeker(), "converted"); t.run(() -> t.check(a.conversions().stream().anyMatch(c -> c.pos().distanceTo(x.sp().position()) < 1.5), "at a conversion spot: " + at(x.sp().position()))); }
        else t.check(!x.me().alive && x.sp().isSpectator(), "out");
        t.check(g.game().phase() == Phase.HUNT && g.hiders().size() == h.size() - 1, "the hunt goes on");
        Clock play = new Clock(); play.on(t); t.ticks(200); long slow = play.off(t);
        g.console("paint time set 1"); g.phase(Phase.RESULTS); t.check(host.state.winner().orElse(null) == Role.HIDER, "time ran out, hiders win"); t.check(!g.results(host).isEmpty(), "the reveal has pictures");
        g.act(host, Act.CONTINUE); t.until(1200, "back in the lobby", () -> g.game().phase() == Phase.LOBBY); t.run(() -> { t.server.tickRateManager().setTickRate(20); for (Pal p : all) t.check(p.sp().level() == Services.maps.desk().level(), "at the desk"); });
        gone(t, a.level(), map); for (Pal p : all) g.ordinary(p, "lobby"); t.ticks(100); long after = heap();
        // the next map right after it
        String next = MAPS[(index + 1) % MAPS.length]; g.set(host, rules(next, ElimMode.FOLLOW)); begin(t, g, host, next); g.console("paint stop"); t.until(600, "lobby again", () -> g.game().phase() == Phase.LOBBY); gone(t, a.level(), next); t.ticks(100);
        t.log("MATCH " + map + ": heap " + before + " MB before, " + after + " after, " + heap() + " after the next map too; slowest tick of 200 while hunting " + slow + " ms");
    }

    /** Start to spawns at ordinary speed, then the fingerprint of what stands there. */
    private static void begin(TestCtx t, Play g, Pal host, String map) throws Exception {
        t.run(() -> t.server.tickRateManager().setTickRate(20)); Clock c = new Clock(); c.on(t); long n = System.nanoTime(); g.act(host, Act.START);
        t.until(1500, "preparation", () -> g.game().phase() == Phase.PREPARE); long ms = (System.nanoTime() - n) / 1_000_000; t.ticks(20); long worst = c.off(t);
        t.log("MATCH " + map + ": start to spawns " + ms + " ms, slowest tick " + worst + " ms"); t.check(worst < 1000, "nobody notices a frozen server: " + worst + " ms");
        t.until(400, "arena around everybody", () -> g.pals.stream().allMatch(p -> p.sp().serverLevel().isPositionEntityTicking(p.sp().blockPosition())));
        String now = t.get(() -> print(Services.maps.arena())), old = SEEN.putIfAbsent(map, now); t.log(map + (old == null ? " first " : " again ") + now); t.check(old == null || old.equals(now), map + " looks different the second time: " + old + " / " + now);
    }

    private static String print(MapService.Arena a) {
        ServerLevel l = a.level(); long blocks = 0, hash = 0, tiles = 0, light = 0; AABB b = a.play().inflate(20, 30, 20);
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(b.minX, b.minY, b.minZ), BlockPos.containing(b.maxX, b.maxY, b.maxZ))) {
            if (!l.hasChunk(p.getX() >> 4, p.getZ() >> 4)) continue;
            BlockState s = l.getBlockState(p); if ((p.getX() + p.getY() * 3 + p.getZ() * 7) % 5 == 0) light = light * 31 + l.getBrightness(LightLayer.BLOCK, p) * 16L + l.getBrightness(LightLayer.SKY, p);
            if (s.isAir()) continue; blocks++; hash = hash * 31 + s.toString().hashCode() + p.hashCode(); if (l.getBlockEntity(p) != null) tiles++;
        }
        Map<String, Integer> e = new TreeMap<>(); for (Entity x : l.getAllEntities()) if (!(x instanceof ServerPlayer)) e.merge(x.getType().toShortString(), 1, Integer::sum);
        Scenery.Placed d = Scenery.at(Scenery.ARENA, false);
        return blocks + " blocks #" + Long.toHexString(hash) + ", " + tiles + " block entities, light #" + Long.toHexString(light) + ", " + e + ", " + d.decor().pieces().size() + " pieces, " + d.solids().count() + " boxes, " + d.decor().canvases().size() + " pictures, " + d.decor().ropes().size() + " ropes";
    }

    /** Nothing stands, lives or shines in the arena any more, and its chunks go away. */
    private static void gone(TestCtx t, ServerLevel l, String map) throws Exception {
        t.check(Services.maps.arena() == null, "no arena"); long[] n = {0};
        t.until(400, "an empty arena after " + map, () -> {
            n[0] = 0; for (int cx = -4; cx < 14; cx++) for (int cz = -4; cz < 14; cz++) { LevelChunk c = l.getChunkSource().getChunkNow(cx, cz); if (c != null) for (var s : c.getSections()) if (!s.hasOnlyAir()) n[0]++; }
            int e = 0; for (Entity x : l.getAllEntities()) if (!(x instanceof ServerPlayer)) e++;
            return n[0] == 0 && e == 0 && Scenery.at(Scenery.ARENA, false).decor().pieces().isEmpty();
        });
        t.until(1200, "arena chunks go away after " + map, () -> l.getChunkSource().getLoadedChunksCount() == 0);
    }

    // ---- what a hider does

    private static Vec3 visible(ServerPlayer p, BlockPos c, BlockState s) {
        ServerLevel l = p.serverLevel(); Vec3 eye = p.getEyePosition();
        for (AABB b : s.getShape(l, c).toAabbs()) for (double u : new double[]{.5, .2, .8}) for (double v : new double[]{.5, .2, .8}) for (double w : new double[]{.5, .95, .05}) {
            Vec3 q = new Vec3(c.getX() + b.minX + u * b.getXsize(), c.getY() + b.minY + v * b.getYsize(), c.getZ() + b.minZ + w * b.getZsize()); BlockHitResult h = l.clip(new ClipContext(eye, eye.add(q.subtract(eye).scale(1.3)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
            if (h.getBlockPos().equals(c) && h.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && h.getLocation().distanceTo(eye) < 4.3 && Services.maps.solidHit(l, eye, h.getLocation()) == null) return h.getLocation();
        }
        return null;
    }

    /** Copies the most prop-like block in reach, like somebody who looks around first. */
    private static boolean become(TestCtx t, Pal p) throws Exception {
        record Pick(BlockPos cell, Vec3 aim, double rank) {}
        List<Pick> l = t.get(() -> {
            List<Pick> o = new ArrayList<>(); ServerPlayer sp = p.sp(); ServerLevel w = sp.serverLevel(); BlockPos at = sp.blockPosition();
            for (BlockPos q : BlockPos.betweenClosed(at.offset(-4, -1, -4), at.offset(4, 4, 4))) {
                BlockState s = w.getBlockState(q); if (s.isAir() || s.getShape(w, q).isEmpty() || !Services.maps.copyable(w, q)) continue; Vec3 v = visible(sp, q, s); if (v == null) continue;
                int same = 0; for (Direction d : Direction.values()) if (w.getBlockState(q.relative(d)).is(s.getBlock())) same++;
                o.add(new Pick(q.immutable(), v, same + (s.isCollisionShapeFullBlock(w, q) ? 0 : 1) + (q.getY() < sp.getY() ? 3 : 0) + v.distanceTo(sp.getEyePosition()) / 20));
            }
            o.sort(Comparator.comparingDouble(Pick::rank)); return o;
        });
        StringBuilder why = new StringBuilder();
        for (Pick c : l.subList(0, Math.min(8, l.size()))) { t.run(() -> p.copy(c.cell, c.aim)); t.ticks(5); if (p.me().appearance.kind() == Appearance.Kind.BLOCK) return true; why.append(at(Vec3.atLowerCornerOf(c.cell))).append(' ').append(t.get(() -> p.sp().level().getBlockState(c.cell).getBlock().getDescriptionId())).append(' ').append(p.refused).append("; "); }
        t.log("could not copy from " + at(p.sp().position()) + ": " + why);
        return false;
    }

    /** Looks for a free place in reach and holds the key there. */
    private static boolean settle(TestCtx t, Pal p) throws Exception {
        List<Vec3> l = t.get(() -> {
            List<Vec3> o = new ArrayList<>(); ServerPlayer sp = p.sp(); Placement place = new Placement(sp.serverLevel(), sp); Vec3 eye = sp.getEyePosition();
            for (int pitch = 80; pitch >= -30 && o.size() < 6; pitch -= 10) for (int yaw = 0; yaw < 360 && o.size() < 6; yaw += 20) {
                Vec3 d = Vec3.directionFromRotation(pitch, yaw); BlockHitResult h = sp.serverLevel().clip(new ClipContext(eye, eye.add(d.scale(4.4)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp)); if (h.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) continue;
                if (place.aim(p.me().appearance, eye, h.getLocation(), sp.blockInteractionRange(), sp.getYRot()).ok()) o.add(h.getLocation());
            }
            return o;
        });
        for (Vec3 v : l) { t.run(() -> { p.bot.look(v.x, v.y, v.z); p.form(FormNet.Op.HOLD, v); }); for (int i = 0; i < 60 && t.get(() -> p.me().lock.isEmpty()); i++) t.ticks(1); if (p.me().lock.isPresent()) { t.ticks(3); return true; } t.run(() -> p.form(FormNet.Op.LET_GO, v)); }
        return false;
    }

    // ---- what a seeker does

    /** A point of this hider a bullet from the eye arrives at, or null. */
    private static Vec3 target(ServerPlayer s, Vec3 eye, Pal p) {
        AABB b = p.me().appearance.kind() == Appearance.Kind.BLOCK && p.me().lock.isPresent() ? new AABB(p.me().lock.get().cell()) : p.sp().getBoundingBox();
        for (double x : new double[]{.5, .15, .85}) for (double y : new double[]{.5, .15, .85, .05}) for (double z : new double[]{.5, .15, .85}) {
            Vec3 v = new Vec3(b.minX + x * b.getXsize(), b.minY + y * b.getYsize(), b.minZ + z * b.getZsize());
            Vec3 d = v.subtract(eye).normalize(); float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.asin(d.y));
            var i = com.paintedprophunt.seeker.Ballistics.solve(new com.paintedprophunt.seeker.WorldScene(s.serverLevel(), s), eye, eye, yaw, pitch, false).impact(); if (i != null && i.body() != null && i.body().body() == p.sp()) return v;
        }
        return null;
    }
    private static boolean sees(ServerPlayer s, Vec3 feet, Pal p) { Vec3 e = feet.add(0, s.getEyeHeight(), 0); double d = e.distanceTo(p.sp().position()); return d < 10 && d > 2 && target(s, e, p) != null; }

    /** Shortest way on foot, block by block, with vanilla's own collision. */
    static List<Vec3> path(ServerPlayer s, Vec3 from, java.util.function.Predicate<Vec3> goal) {
        ServerLevel l = s.serverLevel(); double w = s.getBbWidth() / 2 - 1e-3, h = s.getBbHeight() - 1e-3; Vec3 a = new Vec3(Math.floor(from.x) + .5, from.y, Math.floor(from.z) + .5);
        Map<Long, Vec3> spot = new HashMap<>(); Map<Long, Long> came = new HashMap<>(); ArrayDeque<Long> open = new ArrayDeque<>(); long k0 = key(a); spot.put(k0, a); came.put(k0, k0); open.add(k0);
        while (!open.isEmpty()) {
            long k = open.poll(); Vec3 v = spot.get(k);
            if (k != k0 && goal.test(v)) { LinkedList<Vec3> out = new LinkedList<>(); for (long q = k; q != k0; q = came.get(q)) out.addFirst(spot.get(q)); return out; }
            for (Vec3 n : next(s, l, v, w, h)) { long q = key(n); if (came.putIfAbsent(q, k) == null) { spot.put(q, n); open.add(q); } }
        }
        return null;
    }
    private static long key(Vec3 v) { return BlockPos.asLong((int) Math.floor(v.x), (int) Math.floor(v.y * 4), (int) Math.floor(v.z)); }
    private static List<Vec3> next(ServerPlayer s, ServerLevel l, Vec3 v, double w, double h) {
        List<Vec3> out = new ArrayList<>(4); AABB b = new AABB(v.x - w, v.y + 1e-3, v.z - w, v.x + w, v.y + h, v.z + w); double up = Entity.collideBoundingBox(s, new Vec3(0, 1.2, 0), b, l, List.of()).y;
        for (Direction d : Direction.Plane.HORIZONTAL) for (double r : up > .6 ? new double[]{0, .5, up} : new double[]{0, up}) {
            AABB c = b.move(0, r, 0); Vec3 m = Entity.collideBoundingBox(s, Vec3.atLowerCornerOf(d.getNormal()), c, l, List.of()); if (Math.abs(m.x) + Math.abs(m.z) < .999) continue;
            double fall = Entity.collideBoundingBox(s, new Vec3(0, -6, 0), c.move(m), l, List.of()).y; if (fall <= -5.99) continue; Vec3 n = new Vec3(v.x + m.x, v.y + 1e-3 + r + fall, v.z + m.z); if (Services.maps.arena().play().inflate(.3).contains(n)) out.add(n); break;
        }
        return out;
    }

    /** Walks it with real steps and jumps. Returns the ticks it took. */
    private static int walk(TestCtx t, Pal s, List<Vec3> way, String map) throws Exception {
        int[] st = {0, 0, 0}; t.run(() -> { s.bot.physics = false; s.bot.real = true; });
        for (int i = 0; i < way.size() * 40 + 200; i++) {
            boolean done = t.get(() -> {
                Vec3 at = s.sp().position(), to = way.get(st[0]); if (Math.hypot(to.x - at.x, to.z - at.z) < .3 && Math.abs(at.y - to.y) < .7) { st[1] = 0; if (++st[0] >= way.size()) return true; to = way.get(st[0]); }
                s.sp().setYRot((float) Math.toDegrees(Math.atan2(at.x - to.x, to.z - at.z))); s.bot.forward = 1; s.bot.jump = to.y > at.y + .55 && Math.hypot(to.x - at.x, to.z - at.z) < 1.3; st[1]++; st[2]++; return false;
            });
            if (done) break; t.check(st[1] < 120, map + ": the seeker is stuck at " + at(s.sp().position()) + " on the way to " + at(way.get(st[0]))); t.ticks(1);
        }
        t.run(() -> { s.bot.forward = 0; s.bot.jump = false; s.sp().zza = 0; s.sp().setJumping(false); s.bot.real = false; s.bot.physics = true; s.sp().setDeltaMovement(Vec3.ZERO); }); t.ticks(10); t.check(st[0] >= way.size(), map + ": arrived"); return st[2];
    }

    // ---- roaming

    private static final class Mind { Vec3 last, base; int age, left, quiet; Vec3 start; }

    /** Seekers and hiders wander with vanilla's movement. minutes: -Droam.minutes, default 4 of real time at whatever speed the machine has. */
    private static void roam(TestCtx t, Play g, String map) throws Exception {
        String[] names = new String[14]; for (int i = 0; i < names.length; i++) names[i] = "Roam" + (char) ('A' + i); MatchSettings r = rules(map, ElimMode.FOLLOW);
        List<Pal> all = ScenarioTests.open(g, new MatchSettings(r.map(), 6, 180, 3600, 0, false, 600, 32, ElimMode.FOLLOW, IdentMode.OFF, false, false), names); offset(t, map);
        g.act(all.getFirst(), Act.START); t.until(1500, "preparation", () -> g.game().phase() == Phase.PREPARE); t.run(() -> t.server.tickRateManager().setTickRate(100)); g.console("paint time set 1"); g.phase(Phase.HUNT); t.ticks(100); MapService.Arena a = Services.maps.arena();
        // every place a body of each size can walk to
        Map<Role, List<Vec3>> floor = new EnumMap<>(Role.class); for (Role x : List.of(Role.SEEKER, Role.HIDER)) { ServerPlayer sp = g.one(x).sp(); List<Vec3> l = new ArrayList<>(); t.run(() -> path(sp, (x == Role.SEEKER ? a.conversions() : a.hiders()).getFirst().pos(), v -> { l.add(v); return false; })); floor.put(x, l); }
        if (Boolean.getBoolean("roam.dump")) for (Role x : floor.keySet()) java.nio.file.Files.write(java.nio.file.Path.of("floor_" + map + "_" + x + ".txt"), floor.get(x).stream().map(MatchTests::at).toList());
        t.log(map + ": floor for seekers " + floor.get(Role.SEEKER).size() + ", for hiders " + floor.get(Role.HIDER).size());
        Map<Role, Vec3> home = Map.of(Role.SEEKER, a.conversions().getFirst().pos(), Role.HIDER, a.hiders().getFirst().pos());
        t.run(() -> t.server.tickRateManager().setTickRate(400)); Random rnd = new Random(7); Map<Pal, Mind> minds = new HashMap<>(); Map<String, Integer> out = new TreeMap<>(), stuck = new TreeMap<>(); int[] n = {0, 0};
        boolean hop = !Boolean.getBoolean("roam.walk"); // -Droam.walk=true: nobody jumps, so edges that hold a walker stay out of the count
        Consumer<ServerTickEvent.Post> think = e -> { for (Pal p : all) {
            p.log.clear(); p.heard.clear(); // hours of packets
            Mind m = minds.computeIfAbsent(p, k -> new Mind()); ServerPlayer sp = p.sp(); if (p.me() == null || !p.me().alive) continue; n[1]++; List<Vec3> l = floor.get(p.me().role); Vec3 at = sp.position();
            if (m.last != null && at.distanceTo(m.last) > 2.5 && m.age > 3) { out.merge(p.me().role + " near " + at(new Vec3(Math.floor((m.last.x - off.x) / 8) * 8 + 4 + off.x, Math.round(m.last.y), Math.floor((m.last.z - off.z) / 8) * 8 + 4 + off.z)), 1, Integer::sum); m.age = 9999; }
            if (m.base == null || at.distanceTo(m.base) > 2) { m.base = at; m.quiet = 0; } else if (++m.quiet == 500) stuck.merge(p.me().role + " " + at(at) + (path(sp, at.add(0, .01, 0), v -> v.distanceTo(home.get(p.me().role)) < 2) == null ? " NO WAY OUT on foot" : " slow") + " (from " + at(m.start) + ")", 1, Integer::sum);
            if (m.age == 0 || m.age > 700 && m.quiet < 100 || m.age > 1200) { Vec3 to = l.get(rnd.nextInt(l.size())); sp.connection.teleport(to.x, to.y, to.z, rnd.nextInt(360), 0); sp.setDeltaMovement(Vec3.ZERO); m.start = to; m.base = null; m.quiet = 0; m.age = 0; m.last = null; n[0]++; p.bot.real = true; p.bot.physics = false; } else m.last = at;
            m.age++; if (--m.left <= 0) { m.left = 5 + rnd.nextInt(m.quiet > 150 ? 25 : 60); sp.setYRot(rnd.nextInt(360)); p.bot.jump = hop && rnd.nextInt(m.quiet > 150 ? 2 : 4) == 0; p.bot.forward = 1; } else if (hop && sp.horizontalCollision && rnd.nextInt(6) == 0) p.bot.jump = true;
        } };
        t.run(() -> NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ServerTickEvent.Post.class, think)); long end = System.nanoTime() + Long.getLong("roam.minutes", 4) * 60_000_000_000L + 1;
        while (System.nanoTime() < end) { Thread.sleep(2000); t.run(() -> { if (Services.game.remainingTicks() < 8000) t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint time set 3600"); }); }
        t.run(() -> NeoForge.EVENT_BUS.unregister(think)); t.log("ROAM " + map + " heap " + heap() + " MB: " + n[0] + " starts, " + n[1] / 1200 + " minutes of walking");
        out.forEach((k, v) -> t.log("ROAM " + map + " PUT BACK " + v + "x " + k)); stuck.forEach((k, v) -> t.log("ROAM " + map + " STUCK " + v + "x " + k));
    }
}
