package com.paintedprophunt.dev;

import com.paintedprophunt.api.*;
import com.paintedprophunt.core.*;
import com.paintedprophunt.core.paint.*;
import com.paintedprophunt.form.FormNet;
import com.paintedprophunt.game.GameNet;
import com.paintedprophunt.game.GameNet.Act;
import com.paintedprophunt.game.SnapshotIO;
import com.paintedprophunt.game.StandIn;
import com.paintedprophunt.lobby.Gallery;
import com.paintedprophunt.lobby.Lobby;
import com.paintedprophunt.paint.PaintNet;
import com.paintedprophunt.remains.RemainsNet;
import com.paintedprophunt.seeker.SeekerNet;
import com.paintedprophunt.taunt.TauntNet;
import com.paintedprophunt.view.SightLog;
import com.paintedprophunt.view.ViewNet;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Whole matches on the real Test Arena: every module is the real one, and players only do what their packets can do. Coordinates are those of the map file. */
public final class ScenarioTests {
    static final int RED = 0xFFE03020, BLUE = 0xFF2040E0, GREEN = 0xFF30A040;
    static final int FRONT = SurfaceId.of("b/0,0,0/south/0,0,16,16@16"), BACK = SurfaceId.of("b/0,0,0/north/0,0,16,16@16"), HEAD = SurfaceId.of("head/0/north");
    private static final MatchSettings D = MatchSettings.DEFAULT;
    static MatchSettings rules(int seekers, int ammo, ElimMode mode) { return new MatchSettings(D.map(), seekers, 120, 600, ammo, true, 60, 32, mode, IdentMode.OFF, false, false); }

    /** A player's client without pictures: the real paint replica, the roster it was told, answers to teleports and chunks. */
    static final class Pal implements PaintReplica.Out {
        final Play g; final Bot bot; final PaintReplica paint = new PaintReplica(this);
        GameNet.State state; GameNet.Settings settings; SeekerNet.Own rifle; int progress, refusals, seq; FormNet.Refused refused;
        final Map<UUID, BodyView> bodies = new HashMap<>(); final List<Object> log = new ArrayList<>(); final List<CustomPacketPayload> heard = new ArrayList<>(); final List<GameNet.Result> results = new ArrayList<>();
        Pal(Play g, Bot b) { this.g = g; bot = b; }
        ServerPlayer sp() { return bot.player; }
        Participant me() { return Services.game.get(bot.id()); }
        @Override public void dirty(UUID p, String f, int s, Rect r) {}
        @Override public void resync(int[] h) { bot.send(new PaintNet.Resync(h)); }
        @Override public void send(int session, int first, List<PaintAction> a) { bot.send(new PaintNet.Edit(session, state.matchId(), first, a)); }
        /** Lowest place on the desk since it was reset, seen every tick: whoever falls through is lifted back soon. */
        double low = 1e9;
        void pump() {
            if (Services.maps.isGameLevel(sp().level()) && sp().level().dimension() == com.paintedprophunt.map.Dims.DESK) low = Math.min(low, sp().getY());
            for (Object o : bot.received(Object.class)) {
                if (!(o instanceof CustomPacketPayload)) log.add(o);
                switch (o) {
                    case GameNet.State s -> state = s;
                    case GameNet.Settings s -> settings = s;
                    case GameNet.Bodies b -> { if (b.fresh()) bodies.clear(); b.gone().forEach(bodies::remove); for (BodyView v : b.bodies()) bodies.put(v.id(), v); }
                    case GameNet.Result r -> results.add(r);
                    case PaintNet.Live l -> { for (var b : l.batches()) paint.live(b.handle(), b.player(), b.form(), b.first(), b.ops()); }
                    case PaintNet.Ack a -> paint.ack(a.session(), a.seq(), a.undo(), a.redo());
                    case PaintNet.Closed c -> paint.closed(c.session());
                    case PaintNet.Index i -> paint.index(i.defs());
                    case PaintNet.Chunk c -> paint.snapshot(c.handle(), c.revision(), c.first(), c.last(), Unpooled.wrappedBuffer(c.tiles()));
                    case PaintNet.Drop d -> paint.drop(d.handles());
                    case SeekerNet.Own w -> rifle = w;
                    case TauntNet.Play p -> heard.add(p);
                    case TauntNet.Warn w -> heard.add(w);
                    case RemainsNet.Fall r -> heard.add(r);
                    case RemainsNet.Bodies r -> heard.add(r);
                    case FormNet.Progress p -> progress = p.ticks();
                    case FormNet.Refused r -> { refusals++; refused = r; }
                    case ClientboundPlayerPositionPacket p -> sp().connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(p.getId()));
                    case ClientboundChunkBatchFinishedPacket p -> sp().connection.chunkSender.onChunkBatchReceivedByClient(64);
                    default -> {}
                }
            }
            bot.clearInbox();
            paint.tick();
        }
        // what a player does
        void form(FormNet.Op op, Vec3 aim) { bot.send(new FormNet.Act(Services.game.matchId(), op, aim, sp().getYRot())); }
        void copy(BlockPos cell, Vec3 aim) { bot.look(aim.x, aim.y, aim.z); bot.send(new FormNet.Act(Services.game.matchId(), FormNet.Op.COPY_BLOCK, aim, sp().getYRot(), cell, -1)); }
        void edit() { Participant p = me(); String f = p.appearance.formKey(); bot.send(new PaintNet.Open(paint.open(p.id, f), Services.game.matchId(), p.id, f)); }
        void shut() { int s = paint.session(); paint.close(); bot.send(new PaintNet.Close(s)); }
        void lie(boolean down) { bot.send(new SeekerNet.Lie(Services.game.matchId(), down)); }
        /** Pulls the trigger with the crosshair of a camera behind the shoulder on this point. */
        void fire(Vec3 at, double boom) {
            Vec3 pivot = sp().getEyePosition(), d = at.subtract(pivot).normalize(), cam = pivot.add(d.scale(-boom));
            float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.asin(d.y));
            sp().setYRot(yaw); sp().setXRot(pitch); sp().setYHeadRot(yaw);
            bot.send(new SeekerNet.Fire(Services.game.matchId(), ++seq, cam, yaw, pitch));
        }
        int undo() { return paint.undoSteps(); }
        <T> List<T> got(Class<T> c) { return heard.stream().filter(c::isInstance).map(c::cast).toList(); }
    }

    static final class Play {
        final TestCtx t; final List<Pal> pals = new CopyOnWriteArrayList<>(); final Consumer<ServerTickEvent.Post> tick = e -> pals.forEach(Pal::pump);
        Play(TestCtx t) { this.t = t; }
        GameService game() { return Services.game; }
        Pal join(String name) { Bot b = t.bot(name); return t.get(() -> { Pal p = new Pal(this, b); pals.add(p); return p; }); }
        void quit(Pal p) { t.run(() -> { p.pump(); pals.remove(p); p.bot.disconnect(); }); }
        void cmd(Pal p, String c) { t.run(() -> t.server.getCommands().performPrefixedCommand(p.sp().createCommandSourceStack(), c)); }
        void console(String c) { t.run(() -> t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), c)); }
        void act(Pal p, Act a) { t.run(() -> p.bot.send(new GameNet.Action(game().matchId(), a, GameNet.NOBODY))); }
        void set(Pal host, MatchSettings s) { t.run(() -> host.bot.send(new GameNet.Choose(game().matchId(), s))); t.check(game().settings().equals(s), "settings taken"); }
        void phase(Phase p) throws Exception { t.until(400, "phase " + p, () -> game().phase() == p); t.ticks(2); }
        void start(Pal host) throws Exception { act(host, Act.START); phase(Phase.PREPARE); t.until(400, "arena around everybody", () -> pals.stream().allMatch(p -> p.sp().serverLevel().isPositionEntityTicking(p.sp().blockPosition()))); }
        void hunt(Pal host) throws Exception { cmd(host, "paint time set 1"); phase(Phase.HUNT); }
        Pal one(Role r) { return pals.stream().filter(p -> p.me() != null && p.me().alive && p.me().role == r).findFirst().orElseThrow(); }
        List<Pal> hiders() { return pals.stream().filter(p -> p.me() != null && p.me().livingHider()).toList(); }
        ServerLevel arena() { return Services.maps.arena().level(); }
        /** Test shortcut for a walk. */
        void put(Pal p, double x, double y, double z) throws Exception { t.run(() -> p.sp().connection.teleport(x, y + 80, z, p.sp().getYRot(), 0)); t.ticks(3); }
        /** Walks up to the kitchen furnace and becomes it, then goes to the free place. */
        void furnace(Pal p) throws Exception { put(p, 10.5, 5, 8.7); t.run(() -> p.copy(new BlockPos(10, 85, 6), v(10.5, 5.5, 6.98))); t.ticks(4); t.check(p.me().appearance.kind() == Appearance.Kind.BLOCK && p.me().appearance.anchor().is(Blocks.FURNACE), p.bot.player.getScoreboardName() + " is a furnace"); }
        void lock(Pal p, Vec3 aim) throws Exception { t.run(() -> { p.bot.look(aim.x, aim.y, aim.z); p.form(FormNet.Op.HOLD, aim); }); t.ticks(12); t.check(p.me().lock.isEmpty(), "no early lock"); t.until(60, "lock at " + aim, () -> p.me().lock.isPresent()); t.run(() -> p.form(FormNet.Op.LET_GO, aim)); t.ticks(2); }
        /** Locks a furnace into the cell at the east wall of the kitchen. */
        void wall(Pal p) throws Exception { put(p, 24.5, 5, 12.5); lock(p, v(26.99, 5.5, 12.5)); t.check(p.me().lock.get().cell().equals(new BlockPos(26, 85, 12)) && p.me().lock.get().support() == Direction.EAST, "flush with the wall: " + p.me().lock); }
        /** Everybody is told, and shows, the same as the server knows. */
        void same(String what) throws Exception {
            t.ticks(8);
            t.run(() -> { for (Pal v : pals) for (Participant p : game().all()) {
                BodyView b = v.bodies.get(p.id), is = BodyView.of(p.body());
                t.check(b != null && b.equals(is), what + ": " + v.sp().getScoreboardName() + " knows " + b + " but it is " + is);
                String f = p.appearance.formKey(); Painting a = Services.paint.get(p.id, f), c = v.paint.get(p.id, f);
                t.check((a == null ? Map.of() : a.faces()).equals(c == null ? Map.of() : c.faces()), what + ": " + v.sp().getScoreboardName() + " sees other paint on " + p.name);
            } });
        }
        Map<UUID, Snapshot> results(Pal p) throws Exception {
            t.until(2000, "results", () -> !p.results.isEmpty() && p.results.stream().map(GameNet.Result::entry).distinct().count() == p.results.getFirst().entries() && p.results.stream().filter(r -> r.piece() == 0).mapToInt(GameNet.Result::pieces).sum() == p.results.size());
            return t.get(() -> {
                Map<Integer, java.io.ByteArrayOutputStream> m = new TreeMap<>(); for (GameNet.Result r : p.results) m.computeIfAbsent(r.entry(), k -> new java.io.ByteArrayOutputStream()).writeBytes(r.data());
                Map<UUID, Snapshot> out = new LinkedHashMap<>(); for (var x : m.values()) { Snapshot s = SnapshotIO.read(x.toByteArray(), t.server.registryAccess()); out.put(s.player(), s); }
                p.results.clear();
                return out;
            });
        }
        /** Nothing of a match is left on anybody. */
        void ordinary(Pal p, String what) {
            t.run(() -> {
                ServerPlayer s = p.sp(); String n = what + ": " + s.getScoreboardName() + " ";
                t.check(Math.abs(s.getBbWidth() - .6) < 1e-4 && Math.abs(s.getBbHeight() - 1.8) < 1e-4, n + "has ordinary size, not " + s.getBbWidth() + " x " + s.getBbHeight());
                t.check(s.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().isEmpty() && s.getAttribute(Attributes.SCALE).getModifiers().isEmpty(), n + "has no modifiers"); t.check(s.getInventory().isEmpty(), n + "has empty hands");
                Participant x = p.me(); t.check(x == null || !x.prone && x.lock.isEmpty(), n + "stands and is not locked");
            });
        }
        int standins() { int n = 0; for (ServerLevel l : t.server.getAllLevels()) for (Entity e : l.getAllEntities()) if (e instanceof StandIn && !e.isRemoved()) n++; return n; }
    }
    static Vec3 v(double x, double y, double z) { return new Vec3(x, y + 80, z); }

    interface Body { void run(TestCtx t, Play g) throws Exception; }
    private static void add(String name, Body body) {
        DevMod.add("scenario/" + name, t -> {
            Play g = new Play(t);
            t.run(() -> { NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ServerTickEvent.Post.class, g.tick); t.server.tickRateManager().setTickRate(100); });
            try { body.run(t, g); }
            finally {
                t.run(() -> { t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint close"); for (String n : t.server.getPlayerList().getOps().getUserList()) t.server.getProfileCache().get(n).ifPresent(t.server.getPlayerList()::deop); NeoForge.EVENT_BUS.unregister(g.tick); t.server.tickRateManager().setTickRate(20); });
                t.check(!Services.game.open(), "closed");
            }
        });
    }
    /** The first name is operator and host. */
    static List<Pal> open(Play g, MatchSettings s, String... names) throws Exception {
        List<Pal> l = new ArrayList<>(); for (String n : names) l.add(g.join(n));
        g.t.run(() -> g.t.server.getPlayerList().op(l.getFirst().sp().getGameProfile()));
        g.cmd(l.getFirst(), "paint lobby"); g.t.until(1500, "the desk is open", () -> Services.game.open()); g.t.ticks(3); g.set(l.getFirst(), s); g.t.ticks(25);
        return l;
    }

    public static void register() {
        add("furnace", ScenarioTests::furnace);
        add("infection", ScenarioTests::infection);
        add("away", ScenarioTests::away);
        add("phases", ScenarioTests::phases);
        add("practice", ScenarioTests::practice);
        add("stacking", ScenarioTests::stacking);
        add("solo", ScenarioTests::solo);
        add("maps", ScenarioTests::maps);
        add("fairness", ScenarioTests::fairness);
        add("sources", ScenarioTests::sources);
        add("restart", ScenarioTests::restart);
        add("remains", ScenarioTests::remains);
        add("dead", ScenarioTests::dead);
        add("taunts", ScenarioTests::taunts);
        add("pose", ScenarioTests::pose);
        add("config", ScenarioTests::config);
    }

    /** Copy, paint the front, lock, blocked shot, hit in the middle of a stroke, results, gallery, and a clean second match. */
    private static void furnace(TestCtx t, Play g) throws Exception {
        List<Pal> all = open(g, rules(1, 0, ElimMode.FOLLOW), "Ada", "Ben", "Cid"); Pal host = all.getFirst();
        for (Pal p : all) t.check(p.sp().level() == Services.maps.desk().level(), "at the desk");
        int shows = t.get(() -> Lobby.INSTANCE.gallery().serial);
        g.start(host);
        Pal s = g.one(Role.SEEKER), h = g.hiders().get(0), o = g.hiders().get(1);
        t.near(h.sp().getBbHeight(), .9, .01, "half a player"); t.near(s.sp().getBbHeight(), 2.7, .01, "one and a half players");
        t.check(Services.maps.arena().waiting().contains(s.sp().position()) && !Services.maps.arena().waiting().contains(h.sp().position()), "separate rooms");
        t.run(() -> s.bot.walk = new Vec3(0, 0, .25)); t.ticks(60); t.check(Services.maps.arena().waiting().contains(s.sp().position()), "the waiting room holds"); t.run(() -> s.bot.walk = Vec3.ZERO);
        t.run(() -> { h.edit(); h.paint.fill(HEAD, 32, 32, GREEN); }); g.same("humanoid painted");
        g.furnace(h); t.check(g.arena().getBlockState(new BlockPos(10, 85, 6)).is(Blocks.FURNACE), "the original stays"); t.check(h.paint.session() == 0, "a new form closes the editor");
        t.run(() -> { h.edit(); h.paint.stroke(FRONT, 64, 64, RED, 8, 4, 4, 60, 30, 20, 60); h.paint.endGesture(); }); g.same("front painted");
        t.run(() -> t.check(s.paint.get(h.bot.id(), "block/minecraft:furnace").get(FRONT).get(60, 30) == RED && s.paint.get(h.bot.id(), "block/minecraft:furnace").get(BACK) == null, "white back for the seeker"));
        t.run(() -> h.form(FormNet.Op.REVERT, Vec3.ZERO)); t.ticks(4); t.check(h.me().appearance.equals(Appearance.HUMANOID) && Services.paint.get(h.bot.id(), "humanoid").get(HEAD).get(3, 3) == GREEN, "old paint is still on the humanoid");
        g.furnace(h); g.wall(h);
        int turns = h.me().appearance.turns(); t.run(() -> h.form(FormNet.Op.RIGHT, Vec3.ZERO)); t.ticks(4); t.check(Math.floorMod(h.me().appearance.turns() - turns, 4) == 1 && h.me().lock.isPresent(), "one quarter turn"); t.run(() -> h.form(FormNet.Op.LEFT, Vec3.ZERO)); t.ticks(4); t.check(h.me().appearance.turns() == turns, "and back");
        var look = h.me().appearance; t.run(() -> h.bot.look(0, 90, 0)); t.ticks(3); t.check(h.me().appearance.equals(look), "looking around turns nothing"); g.same("locked");
        t.run(() -> s.fire(h.sp().position(), 1)); t.ticks(3); t.check(h.me().alive, "no shots before release");
        g.hunt(host);
        t.near(g.game().remainingTicks(), 12000, 40, "a full hunt");
        // from outside, straight at it: the wall is in the way
        g.put(s, 29.4, 4, 12.5); int log = t.get(() -> { o.log.clear(); return 0; });
        t.run(() -> s.fire(v(26.5, 5.5, 12.5), .3)); t.ticks(4); t.check(h.me().alive && s.rifle.fired(), "a shot, stopped by the wall");
        // inside, watching for two seconds before pulling the trigger
        g.put(s, 18.5, 5, 12.5);
        t.run(() -> { long now = g.game().huntTicks(); s.bot.look(26, 85.5, 12.5); });
        long from = t.get(() -> g.game().huntTicks());
        for (int i = 0; i < 25; i++) { t.ticks(2); int k = i; t.run(() -> { long now = g.game().huntTicks() * 16; Vec3 e = s.sp().getEyePosition(); long a = Math.max(from * 16, reported[0]); reported[0] = now; s.bot.send(new ViewNet.Report(g.game().matchId(), k, a, now, List.of(new SightLog.Entry(new SightLog.Glimpse(h.bot.id(), (float) e.x, (float) e.y, (float) e.z, 26.01f, 85.5f, 12.5f), a, now, true)))); }); }
        t.run(() -> t.check(Services.view.viewTicks(h.bot.id()) >= 48, "seen for " + Services.view.viewTicks(h.bot.id())));
        Painting[] last = new Painting[1]; long[] at = new long[1]; double[] seen = new double[1];
        t.run(() -> {
            h.edit(); h.paint.stroke(BACK, 64, 64, BLUE, 5, 10, 10, 50, 12); h.paint.tick(); // half a drag
            last[0] = Services.paint.get(h.bot.id(), "block/minecraft:furnace").copy(); t.check(last[0].get(BACK) != null, "the stroke was accepted");
            at[0] = g.game().huntTicks(); seen[0] = Services.view.viewTicks(h.bot.id());
            s.fire(v(26.5, 5.5, 12.5), 1.5);
            t.check(!h.me().alive, "hit"); h.paint.stroke(BACK, 64, 64, RED, 9, 50, 40); h.paint.tick();
        });
        t.ticks(5);
        t.check(h.sp().isSpectator() && h.me().lock.isEmpty() && h.paint.session() == 0, "out, editor closed"); t.near(h.sp().getBbHeight(), 1.8, .01, "a spectator has an ordinary body");
        t.check(g.game().phase() == Phase.HUNT && o.me().alive, "one left"); g.same("after the hit");
        t.check(t.get(() -> h.sp().distanceTo(s.sp()) < .5 || h.sp().distanceTo(o.sp()) < .5), "follows somebody");
        g.cmd(host, "paint time set 1"); g.phase(Phase.RESULTS);
        for (Pal p : List.of(s, o)) {
            Map<UUID, Snapshot> r = g.results(p); Snapshot a = r.get(h.bot.id()), b = r.get(o.bot.id());
            t.check(r.size() == 2 && !a.survivor() && b.survivor() && p.state.winner().get() == Role.HIDER, "both hiders, hiders won");
            t.check(a.painting().faces().equals(last[0].faces()) && a.appearance().equals(look), "exactly the last accepted paint and shape"); t.check(a.survivedTicks() == at[0] && b.survivedTicks() == g.game().huntTicks(), "survival " + a.survivedTicks() + " / " + at[0]);
            t.check(a.pose().equals(FinalPose.NONE), "a locked block has no head or legs"); t.near(a.viewTicks(), seen[0], .01, "time in view"); t.near(b.viewTicks(), 0, 0, "never seen");
        }
        t.ticks(480); t.check(g.game().phase() == Phase.RESULTS, "results stay up"); t.until(200, "30 s fallback", () -> g.game().phase() == Phase.LOBBY);
        t.until(200, "gallery", () -> Lobby.INSTANCE.gallery().serial == shows + 1);
        t.run(() -> { Gallery.Work w = Lobby.INSTANCE.gallery().works.stream().filter(x -> x.player().equals(h.bot.id())).findFirst().orElseThrow(); t.check(Lobby.INSTANCE.gallery().works.size() == 2 && PaintCodec.decode(w.paint()).faces().equals(last[0].faces()) && w.look().equals(look), "the gallery shows the same"); });
        for (Pal p : all) g.ordinary(p, "lobby");
        // second match: the frozen painter paints again, on white
        t.check(!t.get(() -> t.server.getCommands().getDispatcher().getRoot().getChildren().isEmpty()), "commands"); g.cmd(host, "paint reload"); t.check(Services.maps.catalogue().stream().anyMatch(i -> i.problem() == null), "maps after a reload");
        g.start(host); t.check(t.get(() -> Services.paint.get(h.bot.id(), "block/minecraft:furnace") == null && all.stream().allMatch(p -> p.paint.get(h.bot.id(), "block/minecraft:furnace") == null)), "old paint is gone everywhere");
        if (!h.me().livingHider()) { g.cmd(host, "paint role " + o.me().name + " seeker"); g.cmd(host, "paint role " + h.me().name + " hider"); }
        t.check(h.me().livingHider(), "hides again"); g.furnace(h); t.run(() -> { h.edit(); h.paint.fill(BACK, 64, 64, GREEN); }); g.same("second match"); t.check(Services.paint.get(h.bot.id(), "block/minecraft:furnace").get(BACK).get(0, 0) == GREEN, "not frozen any more");
        g.act(host, Act.PAUSE); t.ticks(3); g.cmd(host, "paint reload"); t.check(g.game().phase() == Phase.PREPARE && Services.maps.arena() != null, "no reload during a match");
        t.run(() -> h.paint.fill(BACK, 64, 64, RED)); t.ticks(4); t.check(Services.paint.get(h.bot.id(), "block/minecraft:furnace").get(BACK).get(0, 0) == GREEN, "no paint while paused"); g.act(host, Act.RESUME);
        g.act(host, Act.STOP); g.phase(Phase.LOBBY); t.ticks(20); t.check(t.get(() -> Lobby.INSTANCE.gallery().serial) == shows + 1, "an aborted match changes no gallery");
        for (Pal p : all) g.ordinary(p, "after the second"); t.check(g.game().settings().equals(rules(1, 0, ElimMode.FOLLOW)), "settings survive");
        g.cmd(host, "paint close"); t.ticks(3); for (Pal p : all) { g.ordinary(p, "closed"); t.check(p.sp().level() == t.server.overworld() && !p.state.open(), "home"); }
    }
    private static final long[] reported = {0};

    /** One round each: conversion before the ammunition check, a fresh round, new body, own paint, prone put right. */
    private static void infection(TestCtx t, Play g) throws Exception {
        List<Pal> all = open(g, rules(1, 1, ElimMode.INFECTION), "Ada", "Ben", "Cid"); Pal host = all.getFirst();
        reported[0] = 0; g.start(host); Pal s = g.one(Role.SEEKER), h = g.hiders().get(0), o = g.hiders().get(1); g.furnace(h); g.wall(h); g.hunt(host);
        g.put(s, 18.5, 5, 12.5); t.run(() -> s.lie(true)); t.ticks(3); t.check(s.me().prone && s.sp().getBbHeight() < 1.2, "prone");
        t.run(() -> s.fire(v(26.5, 5.4, 12.5), .5)); t.ticks(3);
        t.check(g.game().phase() == Phase.HUNT && s.me().ammo == 0, "the last round was spent, the match goes on: " + g.game().phase() + ", rounds " + s.me().ammo + ", " + s.rifle + ", hider " + h.me().role + " " + h.me().ammo + ", seeker at " + s.sp().position() + " eye " + s.sp().getEyeHeight()); t.check(h.me().livingSeeker() && h.me().ammo == 1 && h.rifle.ammo() == 1, "converted with a fresh round");
        t.near(h.sp().getBbHeight(), 2.7, .01, "a seeker's body"); t.check(Services.maps.arena().conversions().stream().anyMatch(c -> c.pos().distanceTo(h.sp().position()) < 1), "at a conversion spot"); t.check(!h.sp().isSpectator() && h.me().appearance.equals(Appearance.SEEKER), "in control");
        t.run(() -> { h.edit(); h.paint.fill(HEAD, 32, 32, RED); }); g.same("a converted seeker paints");
        t.run(() -> { h.lie(true); }); t.ticks(4); t.check(h.me().prone, "lies down"); t.run(() -> h.lie(false)); t.ticks(4); t.check(!h.me().prone, "stands up");
        t.run(() -> h.fire(h.sp().getEyePosition().add(0, 30, 1), 1)); t.ticks(3); t.check(g.game().phase() == Phase.RESULTS && h.state.winner().get() == Role.HIDER, "everybody is out of rounds");
        Map<UUID, Snapshot> r = g.results(o); t.check(r.size() == 2 && r.get(h.bot.id()).appearance().anchor().is(Blocks.FURNACE) && !r.get(h.bot.id()).survivor() && r.get(o.bot.id()).survivor(), "the furnace keeps its place");
        g.act(host, Act.CONTINUE); g.phase(Phase.LOBBY); for (Pal p : all) g.ordinary(p, "lobby");
        g.start(host); for (Pal p : all) t.check(!p.me().prone && p.me().ammo == (p.me().role == Role.SEEKER ? 1 : -1), "fresh");
        t.near(g.one(Role.SEEKER).sp().getAttributeValue(Attributes.MOVEMENT_SPEED), g.hiders().get(0).sp().getAttributeValue(Attributes.MOVEMENT_SPEED), 1e-6, "equal speed");
    }

    /** A locked, painted hider disconnects: same solid body, same hits, same everything on return; shot while away the second time. */
    private static void away(TestCtx t, Play g) throws Exception {
        List<Pal> all = open(g, rules(1, 0, ElimMode.FOLLOW), "Ada", "Ben", "Cid"); Pal host = all.getFirst(); g.start(host);
        Pal s = g.one(Role.SEEKER), h = g.hiders().get(0), o = g.hiders().get(1); String name = h.me().name; g.furnace(h); t.run(() -> { h.edit(); h.paint.fill(FRONT, 64, 64, RED); h.paint.endGesture(); h.paint.fill(BACK, 64, 64, BLUE); h.paint.endGesture(); }); g.same("painted"); g.wall(h);
        if (h == host) { g.t.run(() -> g.t.server.getPlayerList().op(o.sp().getGameProfile())); }
        Pal boss = h == host ? o : host; g.hunt(boss);
        Participant p = h.me(); var look = p.appearance; var lock = p.lock; Vec3 pos = h.sp().position(); float yaw = h.sp().getYRot(), bh = h.sp().getBbHeight(), bw = h.sp().getBbWidth(); Painting paint = t.get(() -> Services.paint.get(p.id, look.formKey()).copy());
        g.quit(h); t.ticks(5); t.check(t.get(g::standins) == 1 && p.body() instanceof StandIn, "one stand-in"); g.same("away");
        t.check(p.lock.equals(lock) && p.appearance.equals(look) && p.body().position().equals(pos) && p.body().getBbHeight() == bh && p.body().getBbWidth() == bw, "same shape, lock and place");
        t.check(t.get(() -> !g.arena().noCollision(s.sp(), new net.minecraft.world.phys.AABB(26.2, 85.2, 12.2, 26.8, 85.8, 12.8))), "still solid"); t.check(t.get(() -> Services.forms.trace(g.arena(), v(18, 5.5, 12.5), v(26.9, 5.5, 12.5), BodyView::livingHider)) != null, "still a target");
        Pal b = g.join(name); t.ticks(6); t.check(b.me() == p && t.get(g::standins) == 0 && p.body() == b.sp(), "back in the same body"); t.check(p.lock.equals(lock) && p.appearance.equals(look) && b.sp().position().equals(pos) && Math.abs(b.sp().getYRot() - yaw) < .01, "exact state"); t.near(b.sp().getBbHeight(), bh, 1e-4, "exact size");
        t.until(200, "paint streamed", () -> b.paint.get(p.id, look.formKey()) != null && b.paint.get(p.id, look.formKey()).faces().equals(paint.faces())); g.same("returned"); t.run(b::edit); t.ticks(4); t.check(b.undo() == 2, "history survives, " + b.undo() + " steps");
        t.run(() -> b.paint.step(false)); t.ticks(4); t.check(Services.paint.get(p.id, look.formKey()).get(BACK).blank(), "undo works"); g.same("undone");
        t.run(() -> b.form(FormNet.Op.UNLOCK, Vec3.ZERO)); t.ticks(3); t.check(p.lock.isEmpty(), "in control"); g.wall(b);
        g.quit(b); t.ticks(4); g.put(s, 18.5, 5, 12.5); t.run(() -> s.fire(v(26.5, 5.5, 12.5), 1)); t.ticks(3); t.check(!p.alive && t.get(g::standins) == 0, "shot while away");
        Pal c = g.join(name); t.ticks(5); t.check(c.me() == p && !p.alive && c.sp().isSpectator() && p.lock.isEmpty(), "eliminated on return"); t.near(c.sp().getBbHeight(), 1.8, .01, "spectator size"); g.same("after all");
        // seekers too: prone, gone, paused, back
        t.run(() -> s.lie(true)); t.ticks(3); String sn = s.me().name; Participant sp = s.me(); if (s == boss) t.run(() -> t.server.getPlayerList().op(o.sp().getGameProfile())); g.quit(s); t.ticks(4); t.check(g.game().paused() && sp.prone && sp.body().getBbHeight() < 1.2, "the seeker's body lies there, the match waits"); long hunt = g.game().huntTicks(); t.ticks(100); t.check(g.game().huntTicks() == hunt, "clock stands");
        Pal sb = g.join(sn); t.ticks(6); t.check(!g.game().paused() && sb.me() == sp && !sp.prone && sb.rifle.ammo() == -1, "up again, rifle in hand"); t.near(sb.sp().getBbHeight(), 2.7, .01, "standing"); g.same("seeker returned");
    }

    /** Somebody drops out in every phase; nothing sticks to anybody. */
    private static void phases(TestCtx t, Play g) throws Exception {
        List<Pal> all = open(g, rules(1, 0, ElimMode.FOLLOW), "Ada", "Ben", "Cid", "Dot"); Pal host = all.getFirst(); t.run(() -> all.forEach(p -> t.server.getPlayerList().op(p.sp().getGameProfile())));
        g.quit(all.get(3)); t.ticks(3); t.check(g.game().all().size() == 3, "nobody waits in the lobby"); g.join("Dot"); t.ticks(5);
        g.start(host); Pal h = g.hiders().get(0), s = g.one(Role.SEEKER); String hn = h.me().name, sn = s.me().name;
        g.quit(h); t.ticks(3); t.check(!g.game().paused() && t.get(g::standins) == 1, "hider away in preparation"); g.quit(s); t.ticks(3); t.check(g.game().paused(), "seeker away in preparation"); int left = g.game().remainingTicks(); t.ticks(60); t.check(g.game().remainingTicks() == left, "clock stands in preparation");
        s = g.join(sn); h = g.join(hn); t.ticks(4); t.check(!g.game().paused() && g.game().remainingTicks() < left && t.get(g::standins) == 0, "goes on: paused " + g.game().paused() + ", " + left + " to " + g.game().remainingTicks() + ", stand-ins " + t.get(g::standins)); t.check(Services.maps.arena().waiting().contains(s.sp().position()), "back in the waiting room"); Pal boss = g.hiders().stream().filter(p -> !p.me().name.equals(hn)).findFirst().orElseThrow();
        g.cmd(boss, "paint time set 1"); g.phase(Phase.RELEASE); g.quit(s); t.ticks(70); t.check(g.game().phase() == Phase.RELEASE && g.game().paused(), "the countdown waits for the seeker"); s = g.join(sn); g.phase(Phase.HUNT);
        g.quit(h); t.until(1300, "the hider's slot runs out", () -> g.game().all().size() == 3); t.check(t.get(g::standins) == 0 && g.game().phase() == Phase.HUNT, "body gone"); h = g.join(hn); t.ticks(4); t.check(!h.me().alive && h.sp().isSpectator(), "too late: spectator"); g.ordinary(h, "spectator");
        g.cmd(boss, "paint time set 1"); g.phase(Phase.RESULTS); g.quit(s); t.ticks(3); t.check(!g.game().paused() && t.get(g::standins) == 0, "leaving during the results"); s = g.join(sn); t.check(g.results(s).size() == 3, "results for somebody who comes back, forfeit included");
        t.run(() -> g.pals.forEach(p -> p.low = 1e9)); g.act(boss, Act.CONTINUE); g.phase(Phase.LOBBY); for (Pal p : g.pals) g.ordinary(p, "lobby");
        t.ticks(15); double floor = Services.maps.desk().spawn().pos().y; for (Pal p : g.pals) { g.ordinary(p, "a moment later"); t.near(p.low, floor, .01, p.sp().getScoreboardName() + " never sinks into the table"); } t.check(g.game().all().size() == 4, "four at the desk");
        // away when it ends, then home in ordinary shape although the session is over
        g.start(boss); Pal x = g.one(Role.SEEKER); String xn = x.me().name; g.hunt(g.hiders().get(0)); t.run(() -> x.lie(true)); t.ticks(3); Pal y = g.hiders().get(0); g.furnace(y); String yn = y.me().name; g.quit(x); g.quit(y); g.cmd(g.hiders().get(0), "paint close"); t.ticks(5);
        for (String n : List.of(xn, yn)) { Pal back = g.join(n); t.ticks(5); g.ordinary(back, "after the session"); t.check(back.sp().level() == t.server.overworld() && back.sp().gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "home, in survival"); }
    }

    private static void practice(TestCtx t, Play g) throws Exception {
        List<Pal> all = open(g, rules(1, 0, ElimMode.FOLLOW), "Ada", "Ben"); Pal a = all.get(0), b = all.get(1); MapService.Desk d = Services.maps.desk();
        BlockPos f = t.get(() -> { for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(d.markers().get("practice_from").pos()), BlockPos.containing(d.markers().get("practice_to").pos()))) if (d.level().getBlockState(p).is(Blocks.FURNACE)) return p.immutable(); throw new AssertionError("no furnace"); });
        t.run(() -> a.copy(f, Vec3.atCenterOf(f))); t.ticks(3); t.check(a.me().appearance.kind() != Appearance.Kind.BLOCK, "not without practice mode");
        g.act(b, Act.PRACTICE_ON); g.act(a, Act.PRACTICE_ON); t.ticks(3); t.check(a.state.practice() && b.state.practice(), "a guest may practise too"); t.near(a.sp().getBbHeight(), .9, .01, "small");
        Direction side = t.get(() -> d.level().getBlockState(f).getValue(net.minecraft.world.level.block.FurnaceBlock.FACING)); Vec3 stand = Vec3.atBottomCenterOf(f.relative(side, 2));
        t.run(() -> a.sp().connection.teleport(stand.x, stand.y, stand.z, 0, 0)); t.ticks(4); Vec3 face = Vec3.atCenterOf(f).add(side.getStepX() * .52, 0, side.getStepZ() * .52);
        t.run(() -> a.copy(f, face)); t.ticks(4); t.check(a.me().appearance.kind() == Appearance.Kind.BLOCK, "copies the furnace on the mat, refused " + a.refusals);
        t.run(() -> { a.edit(); a.paint.fill(FRONT, 64, 64, RED); }); g.same("painted at the desk"); t.run(a::shut);
        Vec3 floor = a.sp().position(); Vec3 spot = floor.add(side.getStepZ(), 0, -side.getStepX()); t.run(() -> { a.bot.look(spot.x, spot.y, spot.z); a.form(FormNet.Op.HOLD, spot.add(0, -.02, 0)); }); t.until(60, "locks on the mat", () -> a.me().lock.isPresent()); g.same("locked at the desk");
        t.check(t.get(() -> a.bodies.get(a.bot.id()).livingHider()), "told like a hider"); g.act(a, Act.PRACTICE_OFF); t.ticks(3); g.ordinary(a, "practice over"); t.check(!Services.game.mayPaint(a.me()), "no more painting");
        g.act(a, Act.PRACTICE_ON); t.run(() -> a.copy(f, face)); t.ticks(3); g.start(a); t.run(() -> { t.check(Services.paint.get(a.bot.id(), "block/minecraft:furnace") == null && b.paint.get(a.bot.id(), "block/minecraft:furnace") == null, "practice paint is wiped"); for (Pal p : all) t.check(p.me().lock.isEmpty() && p.me().appearance.kind() != Appearance.Kind.BLOCK && !p.state.practice(), "nothing carried over"); });
        g.act(a, Act.STOP); g.phase(Phase.LOBBY); t.check(!a.state.practice(), "practice is off after a match");
    }

    /** Small, soft and stacked bodies; what does not fit changes nothing. */
    private static void stacking(TestCtx t, Play g) throws Exception {
        List<Pal> all = open(g, rules(1, 0, ElimMode.FOLLOW), "Ada", "Ben", "Cid", "Dot"); Pal host = all.getFirst(); g.start(host); Pal s = g.one(Role.SEEKER), a = g.hiders().get(0), b = g.hiders().get(1), c = g.hiders().get(2);
        g.furnace(a); g.wall(a); g.furnace(b); g.put(b, 26.3, 6.2, 12.5); t.ticks(20); t.near(b.sp().getY(), 86, .01, "stands on the painted furnace"); g.lock(b, v(26.6, 5.99, 12.5)); t.check(b.me().lock.get().cell().equals(new BlockPos(26, 86, 12)) && b.me().lock.get().support() == Direction.DOWN, "on top of the other: " + b.me().lock); g.same("stacked");
        // a dandelion: no volume to stand on, but a target
        g.put(c, 7.5, 4, 18.5); t.run(() -> c.copy(new BlockPos(6, 84, 18), v(6.5, 4.3, 18.5))); t.ticks(4); t.check(c.me().appearance.kind() == Appearance.Kind.BLOCK && c.me().appearance.anchor().is(Blocks.DANDELION), "a flower: " + c.me().appearance);
        g.put(c, 18.5, 5, 12.5); t.run(() -> c.edit()); g.hunt(host); g.put(s, 18.5, 5, 8.5);
        t.check(t.get(() -> s.sp().level().noCollision(s.sp(), c.sp().getBoundingBox())), "nobody bumps into a flower");
        t.run(() -> s.fire(c.sp().position().add(0, .9, 0), 1)); t.ticks(3); t.check(c.me().alive, "over its head is a miss"); t.ticks(42);
        t.run(() -> s.fire(c.sp().position().add(0, .3, 0), 1)); t.ticks(3); t.check(!c.me().alive, "a precise hit"); t.ticks(42);
        // shoot the lower furnace: the upper one falls
        g.put(s, 18.5, 5, 12.5); t.run(() -> s.fire(v(26.3, 5.4, 12.5), 1)); t.ticks(3); t.check(!a.me().alive && b.me().alive && b.me().lock.isEmpty(), "support gone, lock gone"); t.until(60, "falls", () -> b.sp().getY() < 85.05); g.same("fallen");
        // under a low ceiling the bigger form is refused and nothing changes
        t.run(() -> b.form(FormNet.Op.REVERT, Vec3.ZERO)); t.ticks(4); g.put(b, 21.5, 5, 11.5); t.run(() -> { for (BlockPos p : BlockPos.betweenClosed(20, 86, 10, 22, 86, 12)) g.arena().setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); });
        Entity critic = t.get(() -> g.arena().getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, Services.maps.arena().play()).getFirst()); Vec3 before = b.sp().position(); int no = b.refusals;
        t.run(() -> b.bot.send(new FormNet.Act(g.game().matchId(), FormNet.Op.COPY_MOB, critic.getBoundingBox().getCenter(), 0, BlockPos.ZERO, critic.getId()))); t.ticks(4);
        t.check(b.me().appearance.equals(Appearance.HUMANOID) && b.sp().position().distanceTo(before) < .01 && b.refusals == no + 1, "too tall for this place: " + b.me().appearance + ", " + (b.refusals - no) + " refusals");
        t.run(() -> { for (BlockPos p : BlockPos.betweenClosed(20, 86, 10, 22, 86, 12)) g.arena().setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); b.bot.send(new FormNet.Act(g.game().matchId(), FormNet.Op.COPY_MOB, critic.getBoundingBox().getCenter(), 0, BlockPos.ZERO, critic.getId())); }); t.ticks(4); t.check(b.me().appearance.kind() == Appearance.Kind.ENTITY, "with room it works");
        t.run(() -> s.fire(v(26.5, 25, 12.5), 1)); t.ticks(2); g.cmd(host, "paint stop"); g.phase(Phase.LOBBY); for (Pal p : all) g.ordinary(p, "lobby");
    }

    private static void solo(TestCtx t, Play g) throws Exception {
        Pal a = open(g, rules(1, 2, ElimMode.FOLLOW), "Ada").getFirst(); int shows = t.get(() -> Lobby.INSTANCE.gallery().serial);
        g.act(a, Act.START); t.ticks(5); t.check(g.game().phase() == Phase.LOBBY && !a.settings.problems().isEmpty(), "one player is too few, and the panel says so");
        g.act(a, Act.TEST); g.phase(Phase.PREPARE); t.check(a.state.testing() && a.me().livingHider(), "testing alone"); g.furnace(a); t.run(() -> { a.edit(); a.paint.fill(FRONT, 64, 64, RED); }); g.same("test paint"); g.wall(a);
        g.cmd(a, "paint role Ada seeker"); t.ticks(3); t.check(a.me().livingSeeker() && a.me().lock.isEmpty() && a.me().ammo == 2 && Services.maps.arena().waiting().contains(a.sp().position()), "seeker in the waiting room"); t.near(a.sp().getBbHeight(), 2.7, .01, "big"); g.same("role changed");
        g.cmd(a, "paint skip"); g.phase(Phase.RELEASE); g.phase(Phase.HUNT); t.run(() -> a.lie(true)); t.ticks(3); t.run(() -> a.fire(a.sp().getEyePosition().add(0, 3, 9), .5)); t.ticks(3); t.check(a.rifle.fired() && a.me().ammo == 1 && a.me().prone, "fires lying down");
        g.cmd(a, "paint role Ada hider"); t.ticks(3); t.check(a.me().livingHider() && !a.me().prone && a.me().ammo == -1, "hider again"); t.near(a.sp().getBbHeight(), .9, .01, "small"); t.check(a.sp().getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().isEmpty(), "full speed"); g.furnace(a); t.run(() -> { a.edit(); a.paint.fill(BACK, 64, 64, BLUE); }); g.same("a second life paints"); t.check(Services.paint.get(a.bot.id(), "block/minecraft:furnace").get(BACK) != null, "paint accepted");
        g.cmd(a, "paint role Ada spectator"); t.ticks(3); t.check(a.sp().isSpectator() && g.game().phase() == Phase.HUNT, "no victory check"); g.ordinary(a, "spectator"); g.cmd(a, "paint role Ada hider"); g.cmd(a, "paint skip"); g.phase(Phase.RESULTS); t.check(g.results(a).size() == 1 && a.state.winner().isEmpty(), "results without a winner");
        g.act(a, Act.CONTINUE); g.phase(Phase.LOBBY); t.ticks(20); t.check(t.get(() -> Lobby.INSTANCE.gallery().serial) == shows, "tests stay out of the gallery"); g.ordinary(a, "lobby");
    }

    /** A broken external map explains itself, a good one plays; sixty seconds and 600 seconds; the session survives a restart of the engine. */
    private static void maps(TestCtx t, Play g) throws Exception {
        List<Pal> all = open(g, rules(1, 0, ElimMode.FOLLOW), "Ada", "Ben"); Pal host = all.getFirst(); Path root = t.server.getServerDirectory().resolve("paintedprophunt").resolve("maps"), bad = root.resolve("scenario_bad"), good = root.resolve("scenario_good");
        String base = "data/paintedprophunt/paintedprophunt_maps/test_arena/";
        try {
            Files.createDirectories(bad); Files.writeString(bad.resolve("map.json"), "{\"format\": 1, \"id\": \"scenario:bad\", \"name\": \"Bad\"}"); Files.createDirectories(good.resolve("pieces"));
            var in = net.neoforged.fml.ModList.get().getModFileById("paintedprophunt").getFile();
            Files.writeString(good.resolve("map.json"), Files.readString(in.findResource((base + "map.json").split("/"))).replace("paintedprophunt:test_arena", "scenario:good")); for (String f : List.of("preview.png", "pieces/part_0_0.nbt")) Files.copy(in.findResource((base + f).split("/")), good.resolve(f), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            g.cmd(host, "paint reload"); t.run(() -> { t.check(Services.maps.info("scenario:good") != null && Services.maps.info("scenario:good").problem() == null, "external map: " + Services.maps.catalogue().stream().map(i -> i.id() + " " + i.problem()).toList()); });
            String badId = t.get(() -> Services.maps.catalogue().stream().filter(i -> i.problem() != null).map(MapService.Info::id).findFirst().orElseThrow());
            g.set(host, map(badId, 600)); t.ticks(3); g.act(host, Act.START); t.ticks(10); t.check(g.game().phase() == Phase.LOBBY && host.settings.problems().size() == 1, "a broken map does not start: " + host.settings.problems());
            g.set(host, map("scenario:good", 601)); t.check(g.game().settings().prepareSeconds() == 600, "601 is clamped"); g.start(host); t.near(g.game().remainingTicks(), 12000, 60, "600 s of preparation"); t.check(Services.maps.arena().info().id().equals("scenario:good"), "on the external map");
            Pal s = g.one(Role.SEEKER); g.hunt(host); t.near(g.game().remainingTicks(), 12000, 40, "untouched hunt"); t.run(() -> s.bot.walk = new Vec3(0, 0, .25)); t.until(300, "walks out of the open door", () -> s.sp().getZ() > 15.5);
            g.act(host, Act.STOP); g.phase(Phase.LOBBY); t.until(600, "the arena is taken down", () -> t.server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, com.paintedprophunt.PaintedPropHunt.id("arena"))).getBlockState(new BlockPos(10, 85, 6)).isAir());
        } finally { for (Path p : List.of(bad, good)) if (Files.exists(p)) try (var w = Files.walk(p)) { for (Path x : w.sorted(Comparator.reverseOrder()).toList()) Files.delete(x); } t.run(() -> Services.maps.reload()); }
    }
    private static MatchSettings map(String id, int prepare) { return new MatchSettings(id, 1, prepare, 600, 0, true, 60, 32, ElimMode.FOLLOW, IdentMode.OFF, false, false); }

    /** Placed lantern and cow yes; loose lantern, framed lantern and people no. Nothing disappears. */
    private static void sources(TestCtx t, Play g) throws Exception {
        List<Pal> all = open(g, rules(1, 0, ElimMode.FOLLOW), "Ada", "Ben", "Cid"); g.start(all.getFirst()); Pal h = g.hiders().get(0), o = g.hiders().get(1);
        g.put(h, 25.5, 5, 12.5); BlockPos lamp = new BlockPos(26, 86, 13); int things = t.get(() -> g.arena().getEntities((Entity) null, Services.maps.arena().play(), e -> !(e instanceof ServerPlayer)).size());
        t.run(() -> h.copy(new BlockPos(26, 86, 14), v(26.5, 6.1, 14.5))); t.ticks(5); t.check(h.me().appearance.equals(Appearance.HUMANOID), "a loose lantern is nothing: " + h.me().appearance);
        t.run(() -> h.copy(new BlockPos(26, 87, 14), v(26.9, 7.5, 14.5))); t.ticks(5); t.check(h.me().appearance.equals(Appearance.HUMANOID), "a framed lantern is nothing: " + h.me().appearance);
        g.put(o, 24.5, 5, 11.5); t.run(() -> h.bot.send(new FormNet.Act(g.game().matchId(), FormNet.Op.COPY_MOB, o.sp().getBoundingBox().getCenter(), 0, BlockPos.ZERO, o.sp().getId()))); t.ticks(5); t.check(h.me().appearance.equals(Appearance.HUMANOID), "nobody copies people");
        t.run(() -> h.copy(lamp, v(26.5, 6.3, 13.5))); t.ticks(5); t.check(h.me().appearance.kind() == Appearance.Kind.BLOCK && h.me().appearance.anchor().is(Blocks.LANTERN), "the placed lantern: " + h.me().appearance + ", " + h.refusals + " refusals");
        t.run(() -> h.form(FormNet.Op.REVERT, Vec3.ZERO)); t.ticks(5); Entity cow = t.get(() -> g.arena().getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class, Services.maps.arena().play()).getFirst());
        t.run(() -> h.sp().connection.teleport(cow.getX() + (cow.getX() < 7.8 ? 1.5 : -1.5), 84, cow.getZ(), 0, 0)); t.ticks(3); t.run(() -> h.bot.send(new FormNet.Act(g.game().matchId(), FormNet.Op.COPY_MOB, cow.getBoundingBox().getCenter(), 0, BlockPos.ZERO, cow.getId()))); t.ticks(5);
        t.check(h.me().appearance.kind() == Appearance.Kind.ENTITY && h.me().appearance.entity().get() == net.minecraft.world.entity.EntityType.COW, "the cow: " + h.me().appearance); g.same("cow");
        t.check(g.arena().getBlockState(lamp).is(Blocks.LANTERN) && t.get(() -> g.arena().getEntities((Entity) null, Services.maps.arena().play(), e -> !(e instanceof ServerPlayer)).size()) == things, "every original is still there");
    }

    /** The engine stops in the middle of a hunt and starts again, as a server does. */
    private static void restart(TestCtx t, Play g) throws Exception {
        MatchSettings mine = rules(1, 7, ElimMode.FREE); List<Pal> all = open(g, mine, "Ada", "Ben"); g.start(all.getFirst()); Pal h = g.hiders().get(0), s = g.one(Role.SEEKER); g.furnace(h); t.run(() -> { h.edit(); h.paint.fill(FRONT, 64, 64, RED); }); g.wall(h); g.hunt(all.getFirst()); t.run(() -> s.lie(true)); t.ticks(4);
        t.run(() -> { try { var c = Services.game.getClass(); var off = c.getDeclaredMethod("stopping"); var on = c.getDeclaredMethod("started", net.minecraft.server.MinecraftServer.class); off.setAccessible(true); on.setAccessible(true); off.invoke(Services.game); on.invoke(Services.game, t.server); } catch (ReflectiveOperationException e) { throw new AssertionError(e); } });
        t.until(60, "the session reopens", () -> Services.game.open()); t.ticks(5); t.check(g.game().settings().equals(mine) && g.game().phase() == Phase.LOBBY, "settings kept, back in the lobby");
        for (Pal p : all) { g.ordinary(p, "after the restart"); t.check(p.sp().level() == Services.maps.desk().level() && p.sp().gameMode.getGameModeForPlayer() == GameType.ADVENTURE, "at the desk"); }
        g.start(all.getFirst()); t.check(t.get(() -> Services.paint.get(h.bot.id(), "block/minecraft:furnace")) == null, "white again"); g.same("next match");
    }

    /** On the death screen when the desk opens. */
    private static void dead(TestCtx t, Play g) throws Exception {
        Pal a = g.join("Ada"), b = g.join("Ben"); t.ticks(5); t.run(() -> { t.server.getPlayerList().op(a.sp().getGameProfile()); b.sp().kill(); }); t.ticks(30); t.check(!b.sp().isAlive(), "dead");
        g.cmd(a, "paint lobby"); t.until(1500, "the desk is open", () -> Services.game.open()); t.ticks(5); t.check(b.sp().isAlive() && b.sp().level() == Services.maps.desk().level() && b.me() != null && b.me().player() == b.sp(), "back among the living, at the desk"); g.set(a, rules(1, 0, ElimMode.FOLLOW)); g.start(a); g.same("both play");
    }

    /** One body per hit, whatever its owner does afterwards; everybody is told once, latecomers too. */
    private static void remains(TestCtx t, Play g) throws Exception {
        List<Pal> all = open(g, rules(1, 0, ElimMode.INFECTION), "Ada", "Ben", "Cid", "Dot"); Pal host = all.getFirst(); g.start(host); Pal s = g.one(Role.SEEKER), h = g.hiders().get(0), o = g.hiders().get(1); g.furnace(h); g.wall(h); g.hunt(host); g.put(s, 18.5, 5, 12.5);
        t.run(() -> s.fire(v(26.5, 5.5, 12.5), 1)); t.ticks(10); t.check(h.me().livingSeeker() && t.get(() -> Services.remains.count()) == 1, "one body, apart from its owner");
        t.run(() -> { for (Pal p : all) t.check(p.got(RemainsNet.Fall.class).size() == 1, p.sp().getScoreboardName() + " was told once"); t.check(all.stream().filter(p -> p.got(RemainsNet.Fall.class).getFirst().report()).count() == 1, "one is asked where it ends"); t.check(h.got(RemainsNet.Fall.class).getFirst().form().anchor().is(Blocks.FURNACE), "bursts as the furnace"); });
        Vec3 fell = t.get(() -> h.got(RemainsNet.Fall.class).getFirst().body().torso()); t.check(fell.distanceTo(v(26.5, 5.5, 12.5)) < 1.5 && h.sp().position().distanceTo(fell) > 3, "it falls where the hider was, not where the owner is now");
        String name = h.me().name; g.quit(h); t.ticks(5); t.check(t.get(() -> Services.remains.count()) == 1, "stays when its owner leaves"); Pal back = g.join(name); Pal late = g.join("Eve"); t.ticks(5);
        t.run(() -> { for (Pal p : List.of(back, late)) t.check(p.got(RemainsNet.Bodies.class).getLast().bodies().size() == 1, "latecomers get the body"); }); t.check(t.get(() -> Services.remains.count()) == 1 && t.get(g::standins) == 0, "no second one");
        String on = o.me().name; g.furnace(o); g.wall(o); g.quit(o); t.ticks(45); t.run(() -> s.fire(v(26.5, 5.5, 12.5), 1)); t.ticks(5); t.check(t.get(() -> Services.remains.count()) == 2, "a disconnected hider falls as well"); t.check(t.get(() -> Services.forms.trace(g.arena(), v(18, 5.5, 12.5), v(26.9, 5.5, 12.5), x -> true)) == null || g.game().get(o.bot.id()).livingSeeker(), "bodies are no targets");
        g.console("paint pause"); t.ticks(40); t.check(t.get(() -> Services.remains.count()) == 2 && g.game().paused(), "they stay through a pause"); g.console("paint resume"); g.console("paint time set 1"); g.phase(Phase.RESULTS); t.check(t.get(() -> Services.remains.count()) == 2, "and in the results");
        g.console("paint skip"); g.phase(Phase.LOBBY); t.ticks(3); t.check(t.get(() -> Services.remains.count()) == 0, "gone with the match"); t.run(() -> { for (Pal p : g.pals) t.check(p.got(RemainsNet.Bodies.class).getLast().bodies().isEmpty(), "clients clear them"); });
        g.join(on); t.ticks(5); g.start(g.pals.stream().filter(p -> p.state.host()).findFirst().orElseThrow()); t.check(t.get(() -> Services.remains.count()) == 0, "none in the next match");
    }

    /** The shared clock: everybody at once, whoever paints or is away included, manual ones change nothing, a pause stops it. */
    private static void taunts(TestCtx t, Play g) throws Exception {
        MatchSettings m = new MatchSettings(D.map(), 1, 120, 600, 0, true, 15, 32, ElimMode.FOLLOW, IdentMode.OFF, false, false); List<Pal> all = open(g, m, "Ada", "Ben", "Cid", "Dot"); g.start(all.getFirst());
        Pal s = g.one(Role.SEEKER), a = g.hiders().get(0), b = g.hiders().get(1), c = g.hiders().get(2); g.furnace(a); g.wall(a); g.put(b, 14.5, 5, 9.5); g.put(c, 18.5, 5, 10.5); t.run(() -> a.bot.send(new TauntNet.Ask(g.game().matchId(), false))); t.ticks(3); t.check(s.got(TauntNet.Play.class).size() == 1, "a manual taunt in preparation");
        g.console("paint time set 1"); g.phase(Phase.HUNT); g.put(s, 20.5, 5, 10.5); t.run(() -> { all.forEach(p -> p.heard.clear()); a.edit(); a.paint.stroke(FRONT, 64, 64, RED, 4, 5, 5); }); g.quit(c); Vec3 away = t.get(() -> g.game().get(c.bot.id()).body().getBoundingBox().getCenter());
        t.until(300, "nearly due", () -> g.game().huntTicks() >= 260); t.run(() -> b.bot.send(new TauntNet.Ask(g.game().matchId(), false))); t.ticks(3); t.check(s.got(TauntNet.Play.class).size() == 1 && s.got(TauntNet.Play.class).getFirst().notes().size() == 1, "the manual one"); t.check(!a.got(TauntNet.Warn.class).isEmpty() && a.paint.session() != 0 && s.got(TauntNet.Warn.class).isEmpty(), "the painter is warned, the seeker is not");
        g.console("paint pause"); t.ticks(100); t.check(s.got(TauntNet.Play.class).size() == 1, "no taunt while paused"); g.console("paint resume");
        t.until(120, "the forced one", () -> s.got(TauntNet.Play.class).size() == 2); t.run(() -> {
            t.check(Math.abs(g.game().huntTicks() - 300) <= 3, "on time: " + g.game().huntTicks()); TauntNet.Play p = s.got(TauntNet.Play.class).get(1); t.check(p.notes().size() == 3 && p.radius() == 32, "all three together: " + p);
            for (Vec3 at : List.of(v(26.5, 5.5, 12.5), b.sp().getBoundingBox().getCenter(), away)) t.check(p.notes().stream().anyMatch(n -> new Vec3(n.x(), n.y(), n.z()).distanceTo(at) < .6), "one from " + at + ": " + p.notes());
        });
        t.run(() -> t.check(a.got(TauntNet.Warn.class).getLast().ticks() < 0 || a.got(TauntNet.Warn.class).getLast().ticks() > 200 || g.game().huntTicks() <= 302, "warning ends"));
        g.console("paint time set 1"); g.phase(Phase.RESULTS); int n = t.get(() -> s.got(TauntNet.Play.class).size()); t.ticks(320); t.check(t.get(() -> s.got(TauntNet.Play.class).size()) == n, "silence after the end");
    }

    /** Shot in the middle of a step while looking aside: that is how the results and the gallery show it. */
    private static void pose(TestCtx t, Play g) throws Exception {
        List<Pal> all = open(g, rules(1, 0, ElimMode.FOLLOW), "Ada", "Ben", "Cid"); g.start(all.getFirst()); Pal s = g.one(Role.SEEKER), h = g.hiders().get(0); g.console("paint time set 1"); g.phase(Phase.HUNT);
        g.put(g.hiders().get(1), 12.5, 4, 30.5); /* one of the spawns is in the line of fire */ g.put(s, 18.5, 5, 8.5); g.put(h, 16.3, 5, 12.5); t.run(() -> h.bot.walk = new Vec3(.18, 0, 0)); t.ticks(12);
        t.run(() -> { h.sp().setYHeadRot(h.sp().yBodyRot + 40); h.sp().setXRot(-25); s.fire(h.sp().position().add(0, .45, 0), .5); }); t.ticks(2); t.check(!h.me().alive, "hit while walking: " + h.sp().position() + " by " + s.rifle);
        g.console("paint time set 1"); g.phase(Phase.RESULTS); FinalPose p = g.results(s).get(h.bot.id()).pose(); t.near(p.headTurn(), 40, .1, "head turned"); t.near(p.pitch(), -25, .1, "looking up"); t.check(p.stride() > .4 && p.limb() > 2, "in the middle of a step: " + p);
        int shows = t.get(() -> Lobby.INSTANCE.gallery().serial); g.console("paint skip"); g.phase(Phase.LOBBY); t.until(200, "gallery", () -> Lobby.INSTANCE.gallery().serial == shows + 1);
        t.run(() -> {
            var gallery = Lobby.INSTANCE.gallery(); t.check(gallery.works.stream().anyMatch(w -> w.pose().equals(p)), "the gallery keeps it");
            net.minecraft.nbt.CompoundTag tag = gallery.save(new net.minecraft.nbt.CompoundTag(), t.server.registryAccess()); t.check(Gallery.read(tag, t.server.registryAccess()).works.stream().anyMatch(w -> w.pose().equals(p)), "through its file");
            for (var w : tag.getList("works", 10)) for (String k : List.of("head", "pitch", "limb", "stride")) ((net.minecraft.nbt.CompoundTag) w).remove(k);
            var old = Gallery.read(tag, t.server.registryAccess()).works; t.check(old.size() == gallery.works.size() && old.stream().allMatch(w -> w.pose().equals(FinalPose.NONE)), "a file from before still opens");
        });
    }

    /** config/paintedprophunt.toml: new sessions, grace, results, arrival, taunt gap; read in the lobby only; bad values explained. */
    private static void config(TestCtx t, Play g) throws Exception {
        Path f = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve(Config.FILE); t.check(Files.isRegularFile(f), "the file exists"); String before = Files.readString(f); t.check(before.contains("Seconds a disconnected player keeps their place"), "with comments");
        t.check(Config.now().equals(Config.Values.DEFAULT), "as shipped it says what the rules say: " + Config.now());
        try {
            String mine = before; for (String[] x : new String[][]{{"disconnect_grace", "10"}, {"results", "5"}, {"preparation", "240"}, {"elimination", "\"INFECTION\""}, {"arrive_at_login", "false"}, {"manual_gap", "5.0"}}) { String next = mine.replaceAll("(?m)^(\\s*" + x[0] + " = ).*", "$1 " + x[1]); t.check(!next.equals(mine), x[0] + " is in the file"); mine = next; }
            Files.writeString(f, mine);
            Pal a = g.join("Ada"), b = g.join("Ben"); t.run(() -> t.server.getPlayerList().op(a.sp().getGameProfile())); t.check(Config.now().equals(Config.Values.DEFAULT), "nothing changes by itself"); g.cmd(a, "paint reload");
            t.check(Config.now().graceTicks() == 200 && Config.now().resultSeconds() == 5 && Config.now().tauntGapTicks() == 100 && Config.now().lobby().prepareSeconds() == 240, "read: " + Config.now());
            g.cmd(a, "paint lobby"); t.ticks(3); t.check(g.game().settings().prepareSeconds() == 240 && g.game().settings().elimination() == ElimMode.INFECTION, "a new session starts with it"); t.check(a.me() != null && b.me() == null && b.sp().level() == t.server.overworld(), "nobody else is fetched");
            g.cmd(b, "paint join"); t.ticks(3); g.set(a, rules(1, 0, ElimMode.FOLLOW)); g.start(a); Pal h = g.hiders().get(0); Files.writeString(f, before); g.console("paint reload"); t.check(Config.now().graceTicks() == 200, "not during a match"); g.console("paint time set 1"); g.phase(Phase.HUNT);
            String n = h.me().name; g.quit(h); t.ticks(150); t.check(g.game().get(h.bot.id()) != null, "still kept"); t.until(80, "ten seconds of grace", () -> g.game().phase() == Phase.RESULTS); int r = g.game().remainingTicks(); t.check(r <= 100 && r > 60, "five seconds of results: " + r); t.until(130, "back at the desk", () -> g.game().phase() == Phase.LOBBY);
            t.check(g.game().settings().equals(rules(1, 0, ElimMode.FOLLOW)), "the host's choices stay"); g.console("paint reload"); t.check(Config.now().equals(Config.Values.DEFAULT), "back to the defaults"); Pal back = g.join(n); t.ticks(3); t.check(back.me() != null, "arrives at login again");
        } finally { Files.writeString(f, before); t.run(Config::reload); }
    }

    /** Ordinary sounds of moving are heard, a locked hider is silent, and nothing else shows: everything one seeker's connection carries while a hider runs, falls, swims, burns breath, paints and is refused things, compared with what the roster says anyway. */
    private static void fairness(TestCtx t, Play g) throws Exception {
        List<Pal> all = open(g, rules(1, 0, ElimMode.FOLLOW), "Ada", "Ben", "Cid"); Pal host = all.getFirst(); g.start(host); Pal s = g.one(Role.SEEKER), h = g.hiders().get(0), o = g.hiders().get(1); g.hunt(host);
        g.put(o, 12.5, 4, 30.5); g.put(s, 21.5, 4, 22.5); g.put(h, 19.5, 4, 21.5); t.ticks(30);
        int id = h.sp().getId(); t.check(t.get(() -> spawned(s, id)), "the seeker's client tracks the hider"); t.run(() -> s.log.clear());
        t.run(() -> { h.sp().setSprinting(true); h.bot.walk = new Vec3(0, 0, .2); }); t.ticks(30); t.run(() -> h.bot.walk = new Vec3(-.2, 0, 0)); t.ticks(20); t.run(() -> h.bot.walk = Vec3.ZERO);
        t.run(() -> h.sp().connection.teleport(19.5, 96, 25.5, 0, 0)); t.ticks(100); t.check(h.sp().getY() < 85, "lands: " + h.sp().position() + " " + h.me().appearance.kind() + " alive " + h.me().alive + " " + h.me().role + " " + h.me().lock); t.ticks(3);
        // Bots skip the packet handler that reports a fall, so it is reported here as the handler would.
        t.run(() -> { h.sp().fallDistance = 9; h.sp().doCheckFallDamage(0, -1, 0, true); }); t.ticks(2);
        t.run(() -> h.sp().connection.teleport(15.5, 86, 25.5, 0, 0)); t.ticks(60); t.check(h.sp().isInWater(), "in the pond: " + h.sp().position() + " " + g.arena().getBlockState(h.sp().blockPosition()) + " below " + g.arena().getBlockState(h.sp().blockPosition().below()) + " " + g.game().phase()); t.ticks(30); t.run(() -> h.sp().setShiftKeyDown(true)); t.ticks(10);
        t.run(() -> { h.copy(new BlockPos(1, 1, 1), h.sp().getEyePosition().add(0, 3, 0)); h.edit(); h.paint.fill(HEAD, 32, 32, RED); h.form(FormNet.Op.HOLD, h.sp().position()); h.sp().swing(net.minecraft.world.InteractionHand.MAIN_HAND); }); t.ticks(20);
        t.run(() -> {
            Map<String, Integer> kinds = new TreeMap<>(); List<String> leaks = new ArrayList<>(); Set<String> heard = new TreeSet<>(); List<Object> flat = new ArrayList<>();
            for (Object x : s.log) if (x instanceof ClientboundBundlePacket b) b.subPackets().forEach(flat::add); else flat.add(x);
            for (Object x : flat) {
                kinds.merge(x.getClass().getSimpleName(), 1, Integer::sum);
                switch (x) {
                    case ClientboundSoundPacket p -> { if (p.getSource() == net.minecraft.sounds.SoundSource.PLAYERS) { String n = p.getSound().value().getLocation().getPath(); (n.matches("block\\..+\\.(step|fall)|entity\\.player\\.(splash|splash\\.high_speed|swim|big_fall|small_fall)") ? heard : leaks).add(n); } }
                    case ClientboundSoundEntityPacket p -> { if (p.getId() == id) leaks.add("sound " + p.getSound().value().getLocation()); }
                    case ClientboundLevelParticlesPacket p -> { if (near(p.getX(), p.getY(), p.getZ(), h)) leaks.add("particles " + p.getParticle().getType()); }
                    case ClientboundAnimatePacket p -> { if (p.getId() == id) leaks.add("swing"); }
                    case ClientboundEntityEventPacket p -> { if (p.getEntity(h.sp().level()) == h.sp()) leaks.add("event " + p.getEventId()); }
                    case ClientboundHurtAnimationPacket p -> { if (p.id() == id) leaks.add("hurt"); }
                    case ClientboundSetEquipmentPacket p -> { if (p.getEntity() == id && p.getSlots().stream().anyMatch(e -> !e.getSecond().isEmpty())) leaks.add("equipment"); }
                    case ClientboundPlayerInfoUpdatePacket p -> { if (p.actions().contains(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE)) leaks.add("game mode in the tab list"); }
                    case ClientboundSetEntityDataPacket p -> { if (p.id() == id) for (var v : p.packedItems()) if (v.id() == 0 || v.id() == 1) leaks.add("metadata " + v.id() + "=" + v.value()); }
                    case ClientboundSystemChatPacket p -> leaks.add("chat " + p.content().getString());
                    default -> {}
                }
            }
            t.log("the seeker received " + kinds); t.check(leaks.isEmpty(), "leaks: " + new TreeSet<>(leaks));
            t.log("and heard " + heard); for (String n : List.of(".step", ".splash", "_fall")) t.check(heard.stream().anyMatch(x -> x.contains(n)), "ordinary " + n + " is heard: " + heard);
        });
        g.furnace(h); g.wall(h); g.put(s, 20.5, 5, 12.5); t.ticks(3);
        t.run(() -> { t.check(h.me().lock.isPresent(), "locked"); s.log.clear(); h.sp().playSound(net.minecraft.sounds.SoundEvents.STONE_STEP, 1, 1); }); t.ticks(20);
        t.run(() -> t.check(s.log.stream().noneMatch(x -> x instanceof ClientboundSoundPacket p && p.getSource() == net.minecraft.sounds.SoundSource.PLAYERS), "a locked hider is silent"));
    }
    private static boolean near(double x, double y, double z, Pal h) { return h.sp().position().distanceTo(new Vec3(x, y, z)) < 24; }
    private static boolean spawned(Pal p, int id) {
        for (Object o : p.log) if (o instanceof ClientboundAddEntityPacket a && a.getId() == id) return true;
            else if (o instanceof ClientboundBundlePacket b) for (var x : b.subPackets()) if (x instanceof ClientboundAddEntityPacket a && a.getId() == id) return true;
        return false;
    }
}
