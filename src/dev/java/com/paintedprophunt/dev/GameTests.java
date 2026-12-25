package com.paintedprophunt.dev;

import com.paintedprophunt.api.*;
import com.paintedprophunt.core.*;
import com.paintedprophunt.core.paint.Painting;
import com.paintedprophunt.game.GameNet;
import com.paintedprophunt.game.GameNet.Act;
import com.paintedprophunt.game.SnapshotIO;
import com.paintedprophunt.game.StandIn;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundTeleportToEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.util.*;
import java.util.function.BiConsumer;

/** The match engine alone on a real server: every neighbouring module is replaced by a small recording fake. */
public final class GameTests {
    interface Body { void run(TestCtx t, World w) throws Exception; }

    /** Fakes, a platform on the Nether roof as desk and arena, and shortcuts. */
    static final class World implements MapService, FormService, PaintService, SeekerService, ViewService, LobbyService {
        final TestCtx t;
        final ServerLevel level;
        final List<List<Snapshot>> exhibits = new ArrayList<>();
        final Map<String, Painting> paint = new HashMap<>();
        final List<UUID> equipped = new ArrayList<>(), closed = new ArrayList<>();
        final Map<UUID, Double> seen = new HashMap<>();
        BiConsumer<Arena, String> waiting;
        boolean slow, doors;
        String problem;
        int discards;
        Arena arena;
        final Desk desk;
        World(TestCtx t) {
            this.t = t; level = t.server.getLevel(Level.NETHER);
            desk = new Desk(level, new Spot(new Vec3(0.5, 201, 0.5), 0), new AABB(-20, 190, -20, 20, 230, 20), Map.of());
            for (BlockPos p : BlockPos.betweenClosed(-16, 200, -8, 48, 200, 8)) level.setBlockAndUpdate(p, Blocks.GLASS.defaultBlockState());
        }
        // maps
        @Override public List<Info> catalogue() { return List.of(new Info(MatchSettings.DEFAULT.map(), "Test", "", 2, 8, new byte[0], problem), new Info("x:broken", "Broken", "", 2, 8, new byte[0], "no spawns")); }
        @Override public void prepare(String id, BiConsumer<Arena, String> done) { waiting = done; if (!slow) finish(null); }
        void finish(String why) {
            BiConsumer<Arena, String> d = waiting; waiting = null;
            if (why != null) { d.accept(null, why); return; }
            AABB in = new AABB(20, 195, -8, 48, 215, 8);
            arena = new Arena(catalogue().getFirst(), level, in, in, List.of(spot(24), spot(28), spot(32)), List.of(spot(44), spot(46)), List.of(spot(40)), spot(36), new AABB(43, 200, -8, 48, 210, 8));
            d.accept(arena, null);
        }
        static Spot spot(double x) { return new Spot(new Vec3(x + 0.5, 201, 0.5), 90); }
        @Override public Arena arena() { return arena; }
        @Override public void openDoors() { doors = true; }
        @Override public void discard() { discards++; arena = null; doors = false; }
        @Override public Desk desk() { return desk; }
        @Override public boolean isGameLevel(Level l) { return l != null && l.dimension() == Level.NETHER; }
        // forms
        @Override public void resetForm(Participant p) { p.lock = Optional.empty(); p.appearance = p.role == Role.SEEKER && p.alive ? Appearance.SEEKER : Appearance.HUMANOID; }
        @Override public void unlock(Participant p) { p.lock = Optional.empty(); }
        // paint
        @Override public Painting get(UUID u, String k) { return paint.get(u + k); }
        @Override public void clear(Participant p) { paint.keySet().removeIf(k -> k.startsWith(p.id.toString())); }
        @Override public void closeEditors(Participant p) { closed.add(p.id); }
        // seekers, view, lobby
        @Override public void equip(Participant p) { equipped.add(p.id); p.player().getInventory().setItem(0, new ItemStack(Items.STICK)); }
        @Override public void unequip(Participant p) { if (p.player() != null) p.player().getInventory().clearContent(); }
        @Override public double viewTicks(UUID h) { return seen.getOrDefault(h, 0.0); }
        @Override public void exhibit(List<Snapshot> h) { exhibits.add(h); }

        void cmd(ServerPlayer p, String c) { t.run(() -> t.server.getCommands().performPrefixedCommand(p.createCommandSourceStack(), c)); }
        void op(Bot b) { t.run(() -> t.server.getPlayerList().op(b.player.getGameProfile())); }
        Participant of(Bot b) { return Services.game.get(b.id()); }
        void act(Bot b, Act a) { t.run(() -> b.send(new GameNet.Action(Services.game.matchId(), a, GameNet.NOBODY))); }
        void set(MatchSettings s) { Bot h = host(); t.run(() -> h.send(new GameNet.Choose(Services.game.matchId(), s))); t.check(t.get(() -> Services.game.settings()).equals(s), "settings accepted"); }
        /** Asked from what the clients were told. */
        Bot host() {
            for (int i = 0; i < 30; i++) {
                Bot h = t.get(() -> DevMod.BOTS.stream().filter(b -> b.last(GameNet.State.class) != null && b.last(GameNet.State.class).host()).findFirst().orElse(null));
                if (h != null) return h;
                try { t.ticks(1); } catch (InterruptedException e) { throw new AssertionError(e); }
            }
            throw new AssertionError("nobody was told to be host");
        }
        void start() throws Exception { act(host(), Act.START); phase(Phase.PREPARE); }
        void phase(Phase p) throws Exception { t.until(100, "phase " + p, () -> Services.game.phase() == p); }
        void hunt() throws Exception { start(); Bot h = host(); cmd(h.player, "paint skip"); cmd(h.player, "paint skip"); phase(Phase.HUNT); }
        Bot one(Role r) { return t.get(() -> DevMod.BOTS.stream().filter(b -> of(b) != null && of(b).alive && of(b).role == r).findFirst().orElseThrow()); }
        void shoot(Bot by, Participant victim) { t.run(() -> Services.game.resolveShot(of(by), victim, victim == null ? Vec3.ZERO : victim.body().position(), new Vec3(1, 0, 0))); }
        String said(Bot b) { return t.get(() -> { StringBuilder s = new StringBuilder(); for (var c : b.received(ClientboundSystemChatPacket.class)) s.append(c.content()).append('\n'); return s.toString(); }); }
        void hears(Bot b, String key) {
            String s = said(b);
            // Within a tick the server holds packets back.
            for (int i = 0; i < 20 && !s.contains(key); i++) { try { t.ticks(1); } catch (InterruptedException e) { throw new AssertionError(e); } s = said(b); }
            t.check(s.contains("paintedprophunt.game." + key), "told about " + key + ", heard: " + s); t.run(b::clearInbox); }
    }

    private static MatchSettings with(int seekers, int hunt, int ammo, ElimMode mode) { return new MatchSettings(MatchSettings.DEFAULT.map(), seekers, 180, hunt, ammo, true, 60, 32, mode, IdentMode.OFF, false, false); }

    private static void add(String name, Body body) {
        DevMod.add("game/" + name, t -> {
            var old = new Object[]{Services.maps, Services.forms, Services.paint, Services.seekers, Services.view, Services.lobby};
            World w = t.get(() -> {
                World x = new World(t);
                Services.maps = x; Services.forms = x; Services.paint = x; Services.seekers = x; Services.view = x; Services.lobby = x;
                t.server.tickRateManager().setTickRate(400);
                return x;
            });
            try { body.run(t, w); }
            finally {
                t.run(() -> { t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint close"); });
                t.run(() -> {
                    Services.maps = (MapService) old[0]; Services.forms = (FormService) old[1]; Services.paint = (PaintService) old[2]; Services.seekers = (SeekerService) old[3]; Services.view = (ViewService) old[4]; Services.lobby = (LobbyService) old[5];
                    for (Bot b : List.copyOf(DevMod.BOTS)) b.disconnect();
                });
                // Vanilla's shutdown spins forever on a chunk that is still being generated, so let the Nether finish and unload.
                t.until(6000, "unloaded chunks", () -> !w.level.getChunkSource().chunkMap.hasWork());
                t.run(() -> t.server.tickRateManager().setTickRate(20));
            }
        });
    }

    /** Opens a session with these players; the first is operator and host. */
    private static List<Bot> open(TestCtx t, World w, String... names) throws Exception {
        List<Bot> l = new ArrayList<>();
        for (String n : names) l.add(t.bot(n));
        w.op(l.getFirst());
        w.cmd(l.getFirst().player, "paint lobby");
        t.check(t.get(() -> Services.game.open()), "session open");
        // New Nether chunks take a while; entities there are only tracked and ticked once they are complete.
        t.until(6000, "chunks", () -> w.level.isPositionEntityTicking(new BlockPos(0, 201, 0)) && w.level.isPositionEntityTicking(new BlockPos(24, 201, 0)) && w.level.isPositionEntityTicking(new BlockPos(44, 201, 0)));
        w.set(MatchSettings.DEFAULT);
        t.ticks(3);
        for (Bot b : l) t.run(b::clearInbox);
        t.ticks(21);
        return l;
    }

    public static void register() {
        add("rules", (t, w) -> {
            Bot a = open(t, w, "Ada").getFirst();
            w.act(a, Act.START); w.hears(a, "problem.players");
            t.check(t.get(() -> a.last(GameNet.Settings.class)) == null || !t.get(() -> a.last(GameNet.Settings.class).problems()).isEmpty(), "panel shows the problem");
            w.cmd(a.player, "paint set prepare 601"); w.hears(a, "set.range"); t.check(Services.game.settings().prepareSeconds() == 180, "601 refused");
            w.cmd(a.player, "paint set prepare 600"); t.check(Services.game.settings().prepareSeconds() == 600, "600 works");
            Bot b = t.bot("Ben");
            t.run(() -> t.server.getPlayerList().deop(b.player.getGameProfile())); // the list outlives a run
            t.ticks(22);
            t.check(t.get(() -> b.last(GameNet.Settings.class).settings().prepareSeconds()) == 600, "everyone sees the settings");
            t.check(!t.get(() -> b.last(GameNet.State.class).host()), "Ben is no host");
            t.run(b::clearInbox);
            w.cmd(b.player, "paint start"); w.hears(b, "not_host");
            t.run(() -> b.send(new GameNet.Choose(Services.game.matchId(), with(1, 60, 5, ElimMode.FREE)))); t.check(Services.game.settings().ammo() == 0, "no settings from guests");
            w.set(with(2, 600, 0, ElimMode.FOLLOW)); w.act(a, Act.START); w.hears(a, "problem.seekers");
            w.set(new MatchSettings("x:broken", 1, 600, 600, 0, true, 60, 32, ElimMode.FOLLOW, IdentMode.OFF, false, false)); w.act(a, Act.START); w.hears(a, "problem.map");
            w.set(new MatchSettings(MatchSettings.DEFAULT.map(), 1, 600, 600, 0, true, 60, 32, ElimMode.FOLLOW, IdentMode.OFF, false, false));
            // slow arena: nobody moves, no second start, failure stays in the lobby
            w.slow = true; w.act(a, Act.START); t.ticks(5);
            t.check(Services.game.phase() == Phase.LOBBY && t.get(() -> a.last(GameNet.State.class).loading()), "loading in the lobby"); t.check(a.player.getX() < 5, "still at the desk");
            w.act(a, Act.START); w.hears(a, "loading");
            t.run(() -> w.finish("roof missing")); w.hears(a, "start_failed"); t.check(Services.game.phase() == Phase.LOBBY, "failure stays");
            w.act(a, Act.START); var stale = w.waiting; w.act(a, Act.STOP); t.run(() -> { w.waiting = stale; w.finish(null); }); t.check(Services.game.phase() == Phase.LOBBY && w.arena == null, "cancelled load is ignored");
            w.slow = false; w.start();
            t.near(t.get(() -> Services.game.remainingTicks()), 12000, 30, "600 s of preparation");
            w.cmd(a.player, "paint time set 601"); w.hears(a, "time.long"); w.cmd(a.player, "paint time set 1"); w.phase(Phase.RELEASE); t.check(!w.doors, "doors closed in the countdown"); w.phase(Phase.HUNT);
            t.check(w.doors, "doors open"); t.near(t.get(() -> Services.game.remainingTicks()), 12000, 15, "full hunt");
            w.cmd(a.player, "paint set prepare 100"); w.hears(a, "lobby_only"); w.cmd(a.player, "paint reload"); w.hears(a, "lobby_only");
            w.act(a, Act.STOP); w.phase(Phase.LOBBY); t.check(w.exhibits.isEmpty(), "aborted match is not exhibited");
        });

        add("test-mode", (t, w) -> {
            Bot a = open(t, w, "Ada").getFirst();
            w.act(a, Act.PRACTICE_ON); t.check(Services.game.practice(w.of(a)) && Services.game.mayPaint(w.of(a)) && Services.game.mayHide(w.of(a)), "practice");
            t.run(() -> w.paint.put(a.id() + "humanoid", new Painting()));
            w.cmd(a.player, "paint test"); w.phase(Phase.PREPARE);
            t.check(w.paint.isEmpty() && !Services.game.practice(w.of(a)), "practice wiped"); t.check(w.of(a).role == Role.HIDER && Services.game.testing(), "solo hider");
            w.cmd(a.player, "paint role Ada seeker"); t.check(w.of(a).role == Role.SEEKER && w.equipped.contains(a.id()), "seeker with rifle"); t.ticks(5); t.check(Services.game.phase() == Phase.PREPARE, "no victory check");
            w.cmd(a.player, "paint skip"); w.phase(Phase.RELEASE); w.phase(Phase.HUNT);
            w.cmd(a.player, "paint role Ada spectator"); t.check(t.get(() -> a.player.isSpectator()), "spectator");
            w.cmd(a.player, "paint role Ada hider"); t.check(!t.get(() -> a.player.isSpectator()) && w.of(a).alive, "hider again");
            w.cmd(a.player, "paint skip"); w.phase(Phase.RESULTS); t.ticks(5); t.check(t.get(() -> a.last(GameNet.State.class).winner().isEmpty()), "nobody won");
            w.act(a, Act.CONTINUE); w.phase(Phase.LOBBY); t.check(w.exhibits.isEmpty(), "tests are not exhibited");
        });

        add("two-matches", (t, w) -> {
            List<Bot> all = open(t, w, "Ada", "Ben", "Cid");
            Bot host = all.getFirst();
            MatchSettings mine = with(1, 60, 0, ElimMode.FOLLOW);
            w.set(mine); w.start();
            Bot seeker = w.one(Role.SEEKER);
            t.check(Services.game.living(Role.HIDER).size() == 2 && Services.game.living(Role.SEEKER).size() == 1, "roles");
            for (Bot b : all) t.check(b.player.getX() > 20, b.player.getScoreboardName() + " in the arena");
            t.check(seeker.player.getX() > 43, "seeker in the waiting room");
            w.shoot(seeker, w.of(w.one(Role.HIDER))); t.check(Services.game.living(Role.HIDER).size() == 2, "no shots in preparation");
            w.cmd(host.player, "paint skip"); w.cmd(host.player, "paint skip"); w.phase(Phase.HUNT);
            List<Bot> hiders = all.stream().filter(b -> b != seeker).toList();
            Bot h1 = hiders.get(0), h2 = hiders.get(1);
            t.run(() -> { Painting g = new Painting(); var c = g.open(7, 512, 512); Random r = new Random(1); for (int i = 0; i < c.px.length; i++) c.px[i] = 0xFF000000 | r.nextInt(1 << 24); g.revision = 12; w.paint.put(h1.id() + "humanoid", g); w.seen.put(h1.id(), 1e9); });
            t.ticks(40);
            w.shoot(seeker, w.of(h1));
            t.check(!w.of(h1).alive && w.closed.contains(h1.id()) && t.get(() -> h1.player.isSpectator()), "first hider out"); t.check(Services.game.phase() == Phase.HUNT, "one left");
            long died = w.of(h1).survivedTicks;
            w.act(host, Act.PAUSE); long at = Services.game.huntTicks(); t.ticks(30); t.check(Services.game.huntTicks() == at && Services.game.paused(), "paused");
            Vec3 stood = h2.player.position(); t.run(() -> h2.walk = new Vec3(0.2, 0, 0)); t.ticks(20); t.run(() -> h2.walk = Vec3.ZERO); t.check(h2.player.position().distanceTo(stood) < 0.5, "held in place");
            w.act(host, Act.RESUME); t.ticks(20);
            w.shoot(seeker, w.of(h2)); w.phase(Phase.RESULTS);
            t.until(2000, "results arrive", () -> all.stream().allMatch(b -> b.received(GameNet.Result.class).stream().map(GameNet.Result::entry).distinct().count() == 2));
            List<Snapshot> got = t.get(() -> unpack(seeker, t));
            Snapshot s1 = got.stream().filter(s -> s.player().equals(h1.id())).findFirst().orElseThrow();
            t.check(s1.painting().revision == 12 && s1.painting().get(7).equals(w.paint.get(h1.id() + "humanoid").get(7)), "painting survives the wire");
            t.check(s1.survivedTicks() == died && s1.viewTicks() == died && !s1.survivor(), "times, view clamped to survival");
            t.check(t.get(() -> seeker.received(GameNet.Result.class).stream().allMatch(r -> r.data().length <= 200_000) && seeker.received(GameNet.Result.class).size() > 2), "chunked");
            t.check(t.get(() -> seeker.last(GameNet.State.class).winner().orElse(null)) == Role.SEEKER, "seekers won");
            w.act(h1 == host ? h2 : h1, Act.CONTINUE); if (h1 != host && h2 != host) t.check(Services.game.phase() == Phase.RESULTS, "only the host continues");
            w.act(host, Act.CONTINUE); w.phase(Phase.LOBBY);
            t.check(w.exhibits.size() == 1 && w.exhibits.getFirst().size() == 2, "gallery"); t.check(w.arena == null, "arena discarded"); t.check(w.paint.isEmpty(), "paint cleared");
            for (Bot b : all) t.check(t.get(() -> b.player.getX() < 5 && b.player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE && b.player.getInventory().isEmpty() && !w.of(b).alive), "clean at the desk");
            t.check(Services.game.settings().equals(mine), "settings survive");
            // second match, hunt runs out, nobody clicks
            int id = Services.game.matchId();
            w.hunt(); t.check(Services.game.matchId() == id + 1, "next match"); w.cmd(host.player, "paint time set 1"); w.phase(Phase.RESULTS);
            t.check(t.get(() -> { host.clearInbox(); return true; }), ""); t.ticks(300); t.check(Services.game.phase() == Phase.RESULTS, "results stay"); t.until(330, "automatic return", () -> Services.game.phase() == Phase.LOBBY);
            t.check(w.exhibits.size() == 2 && w.exhibits.get(1).stream().allMatch(Snapshot::survivor), "survivors in the gallery");
        });

        add("shots", (t, w) -> {
            List<Bot> all = open(t, w, "Ada", "Ben", "Cid");
            w.set(with(1, 60, 2, ElimMode.FOLLOW)); w.hunt();
            Bot s = w.one(Role.SEEKER); t.check(w.of(s).ammo == 2, "two rounds");
            w.shoot(s, w.of(w.one(Role.HIDER))); t.check(w.of(s).ammo == 1 && Services.game.phase() == Phase.HUNT, "one spent");
            w.shoot(s, w.of(w.one(Role.HIDER))); t.check(w.of(s).ammo == 0, "last round"); t.check(Services.game.phase() == Phase.RESULTS, "over"); t.ticks(2);
            t.check(t.get(() -> all.getFirst().last(GameNet.State.class).winner().get()) == Role.SEEKER, "last bullet on the last hider: seekers");
            w.act(all.getFirst(), Act.CONTINUE); w.phase(Phase.LOBBY);
            w.hunt(); Bot s2 = w.one(Role.SEEKER); w.shoot(s2, null); t.check(Services.game.phase() == Phase.HUNT, "miss"); w.shoot(s2, null); t.ticks(2);
            t.check(Services.game.phase() == Phase.RESULTS && t.get(() -> all.getFirst().last(GameNet.State.class).winner().get()) == Role.HIDER, "last bullet missed: hiders");
            w.shoot(s2, w.of(all.getFirst())); t.check(w.exhibits.size() == 1, "nothing after the end");
        });

        add("modes", (t, w) -> {
            List<Bot> all = open(t, w, "Ada", "Ben", "Cid", "Dot");
            w.set(with(1, 60, 1, ElimMode.INFECTION)); w.hunt();
            Bot s = w.one(Role.SEEKER), h = w.one(Role.HIDER);
            w.shoot(s, w.of(h));
            t.check(Services.game.phase() == Phase.HUNT, "conversion comes before the ammunition check"); Participant c = w.of(h);
            t.check(c.livingSeeker() && c.ammo == 1 && c.wasHider && c.survivedTicks >= 0 && w.equipped.contains(h.id()), "full seeker, fresh round"); t.near(h.player.getX(), 40.5, 0.6, "at the conversion spot");
            Bot late = t.bot("Eve"); t.ticks(2); t.check(!w.of(late).alive && t.get(() -> late.player.isSpectator()), "late joiner spectates");
            w.shoot(h, null); t.check(Services.game.phase() == Phase.RESULTS, "all empty"); w.act(all.getFirst(), Act.STOP); w.phase(Phase.LOBBY);
            t.check(w.exhibits.getLast().stream().anyMatch(x -> x.player().equals(h.id()) && !x.survivor()), "infected hider keeps the showcase entry");
            t.run(late::disconnect);

            w.set(with(1, 60, 0, ElimMode.FOLLOW)); w.hunt();
            Bot s2 = w.one(Role.SEEKER), v = w.one(Role.HIDER); w.shoot(s2, w.of(v)); Bot other = w.one(Role.HIDER);
            t.run(() -> v.send(new GameNet.Follow(Services.game.matchId(), s2.id()))); t.ticks(3); t.check(v.player.position().distanceTo(s2.player.position()) < 0.3, "at the seeker");
            t.run(() -> v.send(new GameNet.Follow(Services.game.matchId(), other.id()))); t.run(() -> other.walk = new Vec3(0, 0, 0.05)); t.ticks(20); t.check(v.player.position().distanceTo(other.player.position()) < 0.3, "moves along with a hider"); t.run(() -> other.walk = Vec3.ZERO);
            t.ticks(5); Vec3 there = v.player.position();
            t.run(() -> { v.player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(there.x + 5, there.y, there.z, false)); v.player.connection.handleTeleportToEntityPacket(new ServerboundTeleportToEntityPacket(s2.id())); v.player.attack(s2.player); });
            t.check(v.player.position().distanceTo(there) < 0.01 && t.get(() -> v.player.getCamera() == v.player), "no other way to move");
            w.shoot(s2, w.of(other)); t.ticks(3); Bot last = w.one(Role.HIDER); t.check(v.player.position().distanceTo(last.player.position()) < 0.3 || v.player.position().distanceTo(s2.player.position()) < 0.3, "target gone, next one");
            w.act(w.host(), Act.STOP); w.phase(Phase.LOBBY);

            w.set(with(1, 60, 0, ElimMode.FREE)); w.hunt(); Bot v2 = w.one(Role.HIDER); w.shoot(w.one(Role.SEEKER), w.of(v2));
            t.run(() -> v2.player.absMoveTo(47, 212, 3)); t.ticks(3); t.near(v2.player.getY(), 212, 0.1, "flies inside"); t.run(() -> v2.player.absMoveTo(100, 260, 3)); t.ticks(3);
            t.check(v2.player.getX() <= 48 && v2.player.getY() <= 215, "kept inside the bounds");
        });

        add("reconnect", (t, w) -> {
            open(t, w, "Ada", "Ben", "Cid"); w.set(with(1, 600, 0, ElimMode.FOLLOW)); w.hunt();
            Bot s = w.one(Role.SEEKER), h = w.one(Role.HIDER); String name = h.player.getScoreboardName(); UUID id = h.id();
            BlockPos cell = new BlockPos(30, 201, 2); // a lock is only one where the body stands in its cell
            Lock lock = new Lock(cell, net.minecraft.core.Direction.DOWN, 1);
            t.run(() -> { h.player.absMoveTo(30.5, 201, 2.5, 123, 10); Participant p = w.of(h); p.appearance = Appearance.block(Blocks.FURNACE.defaultBlockState()); p.lock = Optional.of(lock); Services.game.changed(p); }); 
            for (int i = 0; i < 40; i++) { t.run(() -> s.player.connection.chunkSender.onChunkBatchReceivedByClient(64)); t.ticks(1); }
            t.run(h::disconnect); t.ticks(5);
            Participant p = t.get(() -> Services.game.get(id)); Entity body = t.get(p::body);
            t.check(body instanceof StandIn && !body.isPickable() && p.alive, "stand-in"); t.near(body.getX(), 30.5, 0.01, "same place"); t.near(body.getYRot(), 123, 0.1, "same yaw");
            t.check(BodyView.of(body).id().equals(id) && !BodyView.of(body).connected() && BodyView.of(body).entityId() == body.getId(), "view of the stand-in");
            t.check(t.get(() -> spawned(s, body.getId())), "clients get it");
            t.check(t.get(() -> count(w.level)) == 1, "one body");
            Bot back = t.bot(name); t.ticks(3);
            t.check(t.get(() -> count(w.level)) == 0 && p.body() == back.player && t.get(() -> Services.game.get(id)) == p, "same participant, no duplicate");
            t.check(p.lock.equals(Optional.of(lock)) && p.appearance.anchor().is(Blocks.FURNACE) && p.livingHider(), "exact state"); t.near(back.player.getX(), 30.5, 0.05, "position"); t.near(back.player.getYRot(), 123, 0.1, "orientation");
            t.check(t.get(() -> back.received(GameNet.Bodies.class).getFirst().fresh() && back.received(GameNet.Bodies.class).stream().mapToInt(x -> x.bodies().size()).sum() >= 3), "full resync");
            t.run(back::disconnect); t.ticks(2); w.shoot(s, p); t.check(!p.alive && t.get(() -> count(w.level)) == 0, "shot while away");
            Bot again = t.bot(name); t.ticks(3); t.check(!p.alive && t.get(() -> again.player.isSpectator()) && t.get(() -> Services.game.get(id)) == p, "stays eliminated");
            // grace expires: forfeit with the saved disguise, comes back as a spectator
            Bot h2 = w.one(Role.HIDER); UUID id2 = h2.id(); String n2 = h2.player.getScoreboardName(); t.run(h2::disconnect); t.ticks(1100); t.check(t.get(() -> Services.game.get(id2)) != null, "still in grace"); w.phase(Phase.HUNT);
            t.until(130, "expiry", () -> Services.game.get(id2) == null); w.phase(Phase.RESULTS); t.check(t.get(() -> count(w.level)) == 0, "body released");
            Bot late = t.bot(n2); t.ticks(3); t.check(!w.of(late).alive && t.get(() -> late.player.isSpectator()), "back as spectator");
            w.act(w.host(), Act.CONTINUE); w.phase(Phase.LOBBY); t.check(w.exhibits.getFirst().size() == 2, "forfeited form is shown");

            // infected while away
            w.set(with(1, 600, 3, ElimMode.INFECTION)); w.hunt(); Bot s3 = w.one(Role.SEEKER), h3 = w.one(Role.HIDER); String n3 = h3.player.getScoreboardName(); UUID id3 = h3.id(); t.run(h3::disconnect); t.ticks(2); t.run(w.equipped::clear);
            Participant p3 = t.get(() -> Services.game.get(id3)); w.shoot(s3, p3); t.check(p3.livingSeeker() && p3.body() instanceof StandIn && w.equipped.isEmpty(), "converted, no control yet"); t.near(p3.body().getX(), 40.5, 0.1, "at the conversion spot");
            Bot b3 = t.bot(n3); t.ticks(2); t.check(w.equipped.equals(List.of(id3)) && p3.ammo == 3 && t.get(() -> !b3.player.isSpectator()), "rifle on return"); t.near(b3.player.getX(), 40.5, 0.6, "takes over the new body");
        });

        add("sole-seeker", (t, w) -> {
            open(t, w, "Ada", "Ben", "Cid"); w.set(with(1, 600, 4, ElimMode.FOLLOW)); w.hunt();
            Bot s = w.one(Role.SEEKER); String name = s.player.getScoreboardName(); UUID id = s.id(); w.shoot(s, null); t.run(s::disconnect); t.ticks(2);
            Bot h = w.one(Role.HIDER); long at = Services.game.huntTicks(); int left = Services.game.remainingTicks(); t.ticks(200);
            t.check(Services.game.paused() && Services.game.huntTicks() == at && Services.game.remainingTicks() == left, "clocks stand"); t.check(t.get(() -> h.last(GameNet.State.class).pause().toString().contains("pause.seeker")), "reason shown");
            w.act(w.host(), Act.PAUSE); Bot back = t.bot(name); t.ticks(3); t.check(Services.game.paused(), "admin pause is separate"); t.check(w.of(back).ammo == 3 && w.of(back).livingSeeker(), "exact rounds");
            w.act(w.host(), Act.RESUME); t.ticks(5); t.check(!Services.game.paused() && Services.game.huntTicks() - at <= 8, "resumes at the same time");
            t.run(back::disconnect); t.ticks(1150); t.check(Services.game.phase() == Phase.HUNT && Services.game.paused(), "waiting");
            t.until(80, "expiry", () -> Services.game.phase() == Phase.LOBBY); t.ticks(2);
            t.check(w.exhibits.isEmpty() && t.get(() -> h.last(GameNet.State.class).winner().isEmpty() && !h.last(GameNet.State.class).paused()), "no winner"); t.check(h.player.getX() < 5 && t.get(() -> count(w.level)) == 0, "clean lobby"); t.check(t.get(() -> Services.game.get(id)) == null, "slot free");
            // everybody leaves
            t.bot(name); t.ticks(2); w.hunt(); t.run(() -> { for (Bot b : List.copyOf(DevMod.BOTS)) b.disconnect(); }); t.ticks(1210); t.check(Services.game.phase() == Phase.LOBBY && Services.game.all().isEmpty() && Services.game.open(), "empty server is back in the lobby");
        });

        // the seeker who is still here has no rounds left: waiting for the other one must not run the hiders' clock down
        add("last-armed-seeker", (t, w) -> {
            open(t, w, "Ada", "Ben", "Cid", "Dot"); w.set(with(2, 600, 1, ElimMode.FOLLOW)); w.hunt();
            Bot away = w.one(Role.SEEKER); String name = away.player.getScoreboardName(); t.run(away::disconnect); t.ticks(3); t.check(!Services.game.paused(), "one armed seeker is left, the match goes on");
            Bot here = w.one(Role.SEEKER); w.shoot(here, null); t.ticks(2); t.check(Services.game.phase() == Phase.HUNT && Services.game.paused(), "nobody here can shoot any more: paused");
            Bot back = t.bot(name); t.ticks(3); t.check(!Services.game.paused() && w.of(back).ammo == 1, "goes on with the armed one");
            w.shoot(back, null); t.check(Services.game.phase() == Phase.RESULTS, "both empty: over");
        });

        // changes made in the panel are logged once each, refused ones and repeats are not, and nobody's chat hears of them
        add("log", (t, w) -> {
            List<Bot> all = open(t, w, "Ada", "Ben"); Bot a = all.getFirst(), b = all.get(1); List<String> lines = Collections.synchronizedList(new ArrayList<>());
            var logger = (org.apache.logging.log4j.core.Logger) org.apache.logging.log4j.LogManager.getRootLogger();
            var tap = new org.apache.logging.log4j.core.appender.AbstractAppender("pph-test", null, null, true, org.apache.logging.log4j.core.config.Property.EMPTY_ARRAY) {
                @Override public void append(org.apache.logging.log4j.core.LogEvent e) { String m = e.getMessage().getFormattedMessage(); if (m.contains("changed the settings") || m.contains("left the results")) lines.add(m); }
            };
            tap.start(); logger.addAppender(tap);
            try {
                MatchSettings mine = with(1, 77, 0, ElimMode.FREE); t.run(a::clearInbox);
                w.set(mine); w.set(mine); t.run(() -> { t.server.getPlayerList().deop(b.player.getGameProfile()); b.send(new GameNet.Choose(Services.game.matchId(), MatchSettings.DEFAULT)); }); t.ticks(5);
                t.check(lines.size() == 1 && lines.getFirst().startsWith("Ada") && lines.getFirst().contains("77"), "one line for one change: " + lines); t.check(!w.said(a).contains("settings"), "no chat noise");
                w.hunt(); w.cmd(a.player, "paint time set 1"); w.phase(Phase.RESULTS); w.act(a, Act.CONTINUE); w.phase(Phase.LOBBY); t.ticks(3); t.check(lines.size() == 2, "and one for Continue: " + lines);
            } finally { logger.removeAppender(tap); tap.stop(); }
        });

        add("host", (t, w) -> {
            List<Bot> all = open(t, w, "Ada", "Ben", "Cid"); Bot ada = all.get(0), ben = all.get(1); MatchSettings mine = with(1, 77, 0, ElimMode.FOLLOW); w.set(mine);
            t.run(() -> t.server.getPlayerList().deop(ada.player.getGameProfile()));
            w.hunt(); Bot eve = t.bot("Eve"); t.ticks(2); t.check(!w.of(eve).alive && w.of(eve).role == Role.SPECTATOR && t.get(() -> eve.last(GameNet.State.class).phase()) == Phase.HUNT, "newcomer spectates");
            t.run(ada::disconnect); t.ticks(2); t.check(t.get(() -> ben.last(GameNet.State.class).host()), "Ben has been here longest"); t.check(Services.game.settings().equals(mine), "settings kept");
            Bot back = t.bot("Ada"); t.ticks(22); t.check(!t.get(() -> back.last(GameNet.State.class).host()), "not handed back"); w.cmd(back.player, "paint stop"); t.check(Services.game.phase() == Phase.HUNT, "Ada has no say now");
            w.cmd(ben.player, "paint host Eve"); t.ticks(2); t.check(t.get(() -> eve.last(GameNet.State.class).host()) && !t.get(() -> ben.last(GameNet.State.class).host()), "transferred");
            w.cmd(eve.player, "paint time set 1"); w.phase(Phase.RESULTS); t.run(eve::disconnect); t.ticks(2); t.check(t.get(() -> ben.last(GameNet.State.class).host()), "transfer during results"); w.act(ben, Act.CONTINUE); w.phase(Phase.LOBBY); t.check(Services.game.settings().equals(mine), "settings survive");
        });

        add("belongings", (t, w) -> {
            Bot a = t.bot("Ada"), b = t.bot("Ben"); w.op(a); t.ticks(5);
            t.run(() -> { var p = a.player; p.setGameMode(GameType.SURVIVAL); p.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 7)); p.getInventory().armor.set(3, new ItemStack(Items.IRON_HELMET)); p.getInventory().offhand.set(0, new ItemStack(Items.TORCH, 5)); p.getInventory().selected = 3;
                p.setHealth(11); p.setExperienceLevels(9); p.getFoodData().setFoodLevel(13); p.addEffect(new MobEffectInstance(MobEffects.LUCK, 9000, 1)); });
            t.ticks(3); Vec3 home = a.player.position(); w.cmd(a.player, "paint lobby"); t.ticks(5);
            t.check(t.get(() -> a.player.level() == w.level && a.player.getInventory().isEmpty() && a.player.getHealth() == 20 && a.player.getActiveEffects().isEmpty() && a.player.experienceLevel == 0), "clean at the desk");
            // vanilla rules are off
            t.run(() -> { a.player.hurt(w.level.damageSources().generic(), 5); a.player.kill(); a.player.getInventory().setItem(0, new ItemStack(Items.STICK)); a.player.drop(false); });
            t.check(t.get(() -> a.player.getHealth() == 20 && a.player.isAlive() && a.player.getInventory().countItem(Items.STICK) == 1), "no damage, no drops");
            t.run(() -> { var drop = new net.minecraft.world.entity.item.ItemEntity(w.level, a.player.getX(), a.player.getY(), a.player.getZ(), new ItemStack(Items.APPLE)); drop.setNoPickUpDelay(); w.level.addFreshEntity(drop); drop.playerTouch(a.player); });
            t.check(t.get(() -> a.player.getInventory().countItem(Items.APPLE)) == 0, "no pickup");
            t.check(t.get(() -> !a.player.gameMode.destroyBlock(new BlockPos(0, 200, 0))) && t.get(() -> !w.level.getBlockState(new BlockPos(0, 200, 0)).isAir()), "no breaking");
            // what a crash would find on disk: emptied inventory and the backup, together
            CompoundTag disk = t.get(() -> a.player.saveWithoutId(new CompoundTag()));
            w.cmd(a.player, "paint leave"); t.ticks(3); t.run(() -> belongings(t, a.player)); t.near(a.player.position().distanceTo(home), 0, 0.3, "back home");
            t.check(t.get(() -> Services.game.get(a.id())) == null && t.get(() -> !a.last(GameNet.State.class).open()), "out"); w.cmd(a.player, "paint leave"); t.run(() -> belongings(t, a.player));
            t.run(a::disconnect); Bot a2 = t.bot("Ada"); t.ticks(2); t.check(t.get(() -> Services.game.get(a2.id())) == null, "stays out after a relog"); w.cmd(a2.player, "paint join"); t.check(t.get(() -> Services.game.get(a2.id())) != null, "joins again");
            w.cmd(a2.player, "paint close"); t.ticks(2); t.run(() -> belongings(t, a2.player)); t.check(!Services.game.open() && t.get(() -> b.player.level() == t.server.overworld()), "closing returns everybody");
            t.run(() -> { a2.player.getInventory().clearContent(); a2.player.load(disk); a2.player.setServerLevel(t.server.overworld()); net.neoforged.neoforge.event.EventHooks.firePlayerLoggedIn(a2.player); }); t.ticks(2); t.run(() -> belongings(t, a2.player));
            t.run(() -> { a2.player.getInventory().setItem(8, new ItemStack(Items.DIRT)); net.neoforged.neoforge.event.EventHooks.firePlayerLoggedIn(a2.player); }); t.check(t.get(() -> a2.player.getInventory().countItem(Items.DIRT)) == 1, "restored exactly once");
        });

        add("restart", (t, w) -> {
            List<Bot> all = open(t, w, "Ada", "Ben"); MatchSettings mine = with(1, 321, 9, ElimMode.INFECTION); w.set(mine); w.hunt();
            t.run(() -> {
                // The engine's own stop and start, with the session record going through its disk format in between.
                Object e = Services.game;
                Object store = call(e, "store");
                CompoundTag disk = ((net.minecraft.world.level.saveddata.SavedData) store).save(new CompoundTag(), t.server.registryAccess());
                call(e, "stopping"); t.check(!Services.game.open() && Services.game.phase() == Phase.LOBBY && w.arena == null, "stopped");
                try {
                    var read = store.getClass().getDeclaredMethod("read", CompoundTag.class, net.minecraft.core.HolderLookup.Provider.class); read.setAccessible(true);
                    t.server.overworld().getDataStorage().set("paintedprophunt_session", (net.minecraft.world.level.saveddata.SavedData) read.invoke(null, disk, t.server.registryAccess()));
                    var start = e.getClass().getDeclaredMethod("started", net.minecraft.server.MinecraftServer.class); start.setAccessible(true); start.invoke(e, t.server);
                } catch (ReflectiveOperationException x) { throw new AssertionError(x); }
            });
            t.until(40, "session reopens by itself", () -> Services.game.open()); t.ticks(3);
            t.check(Services.game.settings().equals(mine), "settings read back"); t.check(Services.game.phase() == Phase.LOBBY && Services.game.all().size() == 2, "everyone in the lobby");
            for (Bot b : all) t.check(t.get(() -> b.player.getX() < 5 && b.player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE && !w.of(b).alive), "safely at the desk");
            w.cmd(all.getFirst().player, "paint close"); t.check(t.get(() -> all.stream().allMatch(b -> b.player.level() == t.server.overworld())), "still sent home afterwards");
        });

        add("wire", (t, w) -> {
            List<Bot> all = open(t, w, "Ada", "Ben"); w.start(); t.ticks(3);
            t.run(() -> { Bot b = all.getFirst(); trip(t, GameNet.State.CODEC, b.last(GameNet.State.class)); trip(t, GameNet.Settings.CODEC, new GameNet.Settings(with(3, 50, 7, ElimMode.INFECTION), List.of(net.minecraft.network.chat.Component.translatable("a.b", 3))));
                trip(t, GameNet.Bodies.CODEC, new GameNet.Bodies(true, Services.game.all().stream().map(p -> BodyView.of(p.body())).toList(), List.of(b.id()))); trip(t, GameNet.Action.CODEC, new GameNet.Action(3, Act.HOST, b.id())); trip(t, GameNet.Follow.CODEC, new GameNet.Follow(3, b.id()));
                trip(t, GameNet.Choose.CODEC, new GameNet.Choose(4, with(1, 20, 0, ElimMode.FREE))); });
            // a hostile panel cannot get past the limits
            RegistryFriendlyByteBuf buf = t.get(() -> buf(t)); t.run(() -> { buf.writeVarInt(0); buf.writeUtf("m"); for (int v : new int[]{9999, 601, 99999, -4}) buf.writeVarInt(v); buf.writeBoolean(true); buf.writeVarInt(1); buf.writeVarInt(9999); buf.writeVarInt(0); buf.writeVarInt(0); buf.writeBoolean(false); buf.writeBoolean(false);
                MatchSettings s = GameNet.Choose.CODEC.decode(buf).settings(); t.check(s.prepareSeconds() == 600 && s.huntSeconds() == 3600 && s.ammo() == 0 && s.tauntInterval() == 15 && s.tauntRadius() == 128, "clamped " + s); });
        });
    }

    private static Object call(Object on, String name) {
        try { var m = on.getClass().getDeclaredMethod(name); m.setAccessible(true); return m.invoke(on); } catch (ReflectiveOperationException x) { throw new AssertionError(x); }
    }

    private static void belongings(TestCtx t, ServerPlayer p) {
        t.check(p.getInventory().getItem(3).is(Items.DIAMOND) && p.getInventory().getItem(3).getCount() == 7 && p.getInventory().countItem(Items.DIAMOND) == 7 && p.getInventory().countItem(Items.STICK) == 0, "items");
        t.check(p.getInventory().armor.get(3).is(Items.IRON_HELMET) && p.getInventory().offhand.getFirst().getCount() == 5 && p.getInventory().selected == 3, "armour and hands");
        t.check(p.experienceLevel == 9 && p.hasEffect(MobEffects.LUCK) && p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL && p.level() == t.server.overworld(), "xp, effects, mode, world");
        t.near(p.getHealth(), 11, 1.01, "health"); t.near(p.getFoodData().getFoodLevel(), 13, 1, "food");
    }

    private static boolean spawned(Bot b, int id) {
        for (var bundle : b.received(net.minecraft.network.protocol.game.ClientboundBundlePacket.class)) for (var x : bundle.subPackets()) if (x instanceof ClientboundAddEntityPacket a && a.getId() == id) return true;
        return b.received(ClientboundAddEntityPacket.class).stream().anyMatch(x -> x.getId() == id);
    }
    private static int count(ServerLevel l) { int n = 0; for (Entity e : l.getAllEntities()) if (e instanceof StandIn && !e.isRemoved()) n++; return n; }
    private static RegistryFriendlyByteBuf buf(TestCtx t) { return new RegistryFriendlyByteBuf(Unpooled.buffer(), t.server.registryAccess(), ConnectionType.NEOFORGE); }
    private static <T> void trip(TestCtx t, StreamCodec<RegistryFriendlyByteBuf, T> c, T v) { RegistryFriendlyByteBuf b = buf(t); c.encode(b, v); T r = c.decode(b); t.check(r.equals(v) && !b.isReadable(), "round trip of " + v); }

    private static List<Snapshot> unpack(Bot b, TestCtx t) throws java.io.IOException {
        Map<Integer, java.io.ByteArrayOutputStream> m = new TreeMap<>();
        for (GameNet.Result r : b.received(GameNet.Result.class)) m.computeIfAbsent(r.entry(), k -> new java.io.ByteArrayOutputStream()).writeBytes(r.data());
        List<Snapshot> l = new ArrayList<>();
        for (var x : m.values()) l.add(SnapshotIO.read(x.toByteArray(), t.server.registryAccess()));
        return l;
    }
}
