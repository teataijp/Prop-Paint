package com.paintedprophunt.dev;

import com.paintedprophunt.api.*;
import com.paintedprophunt.core.*;
import com.paintedprophunt.taunt.*;
import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.nio.file.*;
import java.util.*;

/** The real taunt server with bots. The match is a stand-in whose clock the fixtures turn by hand. */
public final class TauntTests {
    /** Stand-in for the game module, shared with RemainsTests. */
    static final class Match implements GameService, AutoCloseable {
        final TestCtx t; final GameListener[] listeners; final Map<UUID, Someone> people = new LinkedHashMap<>();
        final GameService oldGame = Services.game; final MapService oldMaps = Services.maps;
        boolean paused; Phase phase = Phase.LOBBY; int match = 3, remaining; long hunt; MatchSettings settings = settings(true, 60, 32);
        Match(TestCtx t, GameListener... l) {
            this.t = t; listeners = l;
            t.run(() -> { Services.game = this; Services.maps = new MapService() { @Override public boolean isGameLevel(Level x) { return x == t.level(); } }; });
        }
        static MatchSettings settings(boolean forced, int interval, int radius) { var d = MatchSettings.DEFAULT; return new MatchSettings(d.map(), 1, 180, 600, 0, forced, interval, radius, d.elimination(), d.ident(), false, false); }
        @Override public boolean open() { return true; }
        @Override public Phase phase() { return phase; }
        @Override public boolean paused() { return paused; }
        @Override public int matchId() { return match; }
        @Override public MatchSettings settings() { return settings; }
        @Override public long huntTicks() { return hunt; }
        @Override public int remainingTicks() { return remaining; }
        @Override public Participant of(Entity e) { return e == null ? null : people.get(e.getUUID()); }
        @Override public Participant get(UUID id) { return people.get(id); }
        @Override public Collection<Participant> all() { return List.copyOf(people.values()); }
        void go(Phase to) { Phase from = phase; phase = to; if (to == Phase.HUNT) { hunt = 0; remaining = settings.huntSeconds() * 20; } for (GameListener l : listeners) l.phase(from, to); }
        /** Active hunt ticks, all inside one server tick. */
        void hunt(int n) { for (int i = 0; i < n && !paused; i++) { hunt++; remaining--; for (GameListener l : listeners) l.activeTick(); } }
        Someone join(String name, Role role, Vec3 at) {
            Bot b = t.bot(name);
            return t.get(() -> {
                b.physics = false; b.player.setNoGravity(true); b.player.teleportTo(at.x, at.y, at.z); b.player.serverLevel().getChunkSource().move(b.player);
                Someone s = new Someone(b); s.role = role; s.alive = role != Role.SPECTATOR; people.put(s.id, s);
                return s;
            });
        }
        @Override public void close() throws InterruptedException {
            t.run(() -> { phase = Phase.LOBBY; for (GameListener l : listeners) { l.phase(Phase.RESULTS, Phase.LOBBY); l.reset(); l.reset(); } });
            // vanilla spins forever when it is stopped while a joined player's chunks are still loading
            t.ticks(80); t.run(() -> { Services.game = oldGame; Services.maps = oldMaps; });
        }
    }
    static final class Someone extends Participant {
        Bot bot; Entity standin;
        Someone(Bot b) { super(b.id(), b.player.getScoreboardName()); bot = b; }
        @Override public ServerPlayer player() { return standin != null ? null : bot.player; }
        @Override public Entity body() { return standin != null ? standin : bot.player; }
    }

    static <T extends CustomPacketPayload> void send(TestCtx t, Someone s, T p, StreamCodec<RegistryFriendlyByteBuf, T> codec) {
        t.run(() -> { RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.buffer(), t.server.registryAccess()); codec.encode(b, p); T q = codec.decode(b); t.check(!b.isReadable(), "payload read to the end"); s.bot.send(q); });
    }
    static <T extends CustomPacketPayload> T trip(TestCtx t, T p, StreamCodec<RegistryFriendlyByteBuf, T> codec) {
        RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.buffer(), t.server.registryAccess()); codec.encode(b, p); T q = codec.decode(b); t.check(!b.isReadable(), "payload read to the end"); return q;
    }

    private static List<TauntNet.Play> plays(TestCtx t, Someone s) { return t.get(() -> s.bot.received(TauntNet.Play.class)); }
    private static int warn(TestCtx t, Someone s) { return t.get(() -> { var w = s.bot.last(TauntNet.Warn.class); return w == null ? -1 : trip(t, w, TauntNet.Warn.CODEC).ticks(); }); }
    private static void clear(TestCtx t, Match m) { t.run(() -> m.people.values().forEach(s -> s.bot.clearInbox())); }
    private static boolean at(TauntNet.Note n, Vec3 p) { return Math.abs(n.x() - p.x) < .4 && Math.abs(n.z() - p.z) < .4 && Math.abs(n.y() - p.y) < 8; } // bots sink a little while their chunks load

    public static void register() {
        DevMod.add("taunt/schedule", t -> {
            TauntServer s = TauntServer.INSTANCE;
            Vec3 a = new Vec3(0, 100, 0), b = new Vec3(10, 100, 0), c = new Vec3(0, 100, 20), far = new Vec3(90, 100, 0);
            try (Match m = new Match(t, s)) {
                Someone h1 = m.join("TauntA", Role.HIDER, a), h2 = m.join("TauntB", Role.HIDER, b), h3 = m.join("TauntGone", Role.HIDER, c), seeker = m.join("TauntSeek", Role.SEEKER, new Vec3(5, 100, 5)), off = m.join("TauntFar", Role.SPECTATOR, far);
                t.ticks(2);
                t.run(() -> { // one hider lost the connection and left a stand-in
                    var stand = new net.minecraft.world.entity.decoration.ArmorStand(t.level(), c.x, c.y, c.z); stand.setNoGravity(true); h3.standin = stand;
                    m.go(Phase.PREPARE); m.hunt(0); m.go(Phase.RELEASE); m.go(Phase.HUNT);
                });
                clear(t, m);
                t.run(() -> m.hunt(999)); t.check(warn(t, h1) == -1, "no warning before the last ten seconds");
                t.run(() -> m.hunt(1)); t.check(warn(t, h1) == 200 && warn(t, h2) == 200, "warning at 50 s, to every hider: " + warn(t, h1)); t.check(warn(t, seeker) == -1 && warn(t, off) == -1, "no warning for anybody else");

                t.run(() -> m.hunt(100)); // 55 s: one hider taunts by hand
                t.check(warn(t, h1) == 100, "five seconds left"); t.check(plays(t, seeker).isEmpty(), "silence so far");
                send(t, h1, new TauntNet.Ask(3, false), TauntNet.Ask.CODEC);
                var one = plays(t, seeker);
                t.check(one.size() == 1 && one.getFirst().notes().size() == 1 && at(one.getFirst().notes().getFirst(), a) && one.getFirst().radius() == 32, "manual taunt from the hider's place: " + one);
                send(t, h1, new TauntNet.Ask(3, false), TauntNet.Ask.CODEC); t.check(plays(t, seeker).size() == 1, "no machine gun");
                t.run(() -> m.hunt(99)); t.check(plays(t, seeker).size() == 1, "nothing at 59.95 s");

                t.run(() -> { m.paused = true; m.hunt(50); }); t.check(plays(t, seeker).size() == 1, "paused"); t.run(() -> m.paused = false);
                t.run(() -> m.hunt(1)); // 60 s
                var all = plays(t, seeker); t.check(all.size() == 2, "one message for the common moment");
                var notes = trip(t, all.get(1), TauntNet.Play.CODEC).notes();
                t.check(notes.size() == 3 && notes.stream().anyMatch(n -> at(n, a)) && notes.stream().anyMatch(n -> at(n, b)) && notes.stream().anyMatch(n -> at(n, c)), "all three hiders, the disconnected one too: " + notes);
                t.check(plays(t, off).isEmpty(), "no place is told to somebody who cannot hear it"); t.check(warn(t, h1) == -1, "warning gone");

                // independent picks
                Set<Integer> picks = new HashSet<>(); boolean differ = false;
                for (int i = 0; i < 6; i++) { clear(t, m); t.run(() -> m.hunt(1200)); var n = plays(t, h1).getFirst().notes(); n.forEach(x -> picks.add(x.builtin())); differ |= n.stream().map(TauntNet.Note::builtin).distinct().count() > 1; }
                t.check(picks.size() > 4 && differ, "random and independent: " + picks);

                // time is changed: 7 minutes gone, the host leaves 8 more seconds, so the next taunt never comes
                clear(t, m); t.run(() -> { m.remaining = 1100 + 100; m.hunt(1000); }); t.check(warn(t, h1) == -1, "no countdown to a taunt after the end");
                t.run(() -> { m.remaining += 2000; m.hunt(40); }); t.check(warn(t, h1) == 160, "time added, countdown appears: " + warn(t, h1));
                t.run(() -> { h2.alive = false; s.eliminated(new Elimination(1, h2, seeker, null, b, 0, 1, b, new Vec3(0, 0, 1))); }); t.check(warn(t, h2) == -1, "eliminated: warning gone");
                t.run(() -> m.hunt(160)); t.check(plays(t, h1).getFirst().notes().size() == 2, "only the living");
                clear(t, m); t.run(() -> { m.hunt(1050); m.go(Phase.RESULTS); }); t.check(warn(t, h1) == -1, "results take the warning away"); t.run(() -> { m.hunt(600); }); t.check(plays(t, h1).isEmpty(), "results are quiet");

                // switched off by the host
                t.run(() -> { m.settings = Match.settings(false, 60, 32); m.go(Phase.HUNT); }); clear(t, m);
                t.run(() -> m.hunt(2500)); t.check(plays(t, h1).isEmpty() && t.get(() -> h1.bot.received(TauntNet.Warn.class)).isEmpty(), "no forced taunts, no warning");
                t.ticks(TauntServer.manualGap());
                send(t, h1, new TauntNet.Ask(3, false), TauntNet.Ask.CODEC); t.check(plays(t, h1).size() == 1, "by hand still works"); clear(t, m);
                t.ticks(TauntServer.manualGap());
                send(t, seeker, new TauntNet.Ask(3, false), TauntNet.Ask.CODEC); send(t, h2, new TauntNet.Ask(3, false), TauntNet.Ask.CODEC); send(t, h1, new TauntNet.Ask(2, false), TauntNet.Ask.CODEC); send(t, h1, new TauntNet.Ask(3, true), TauntNet.Ask.CODEC);
                t.run(() -> m.paused = true); send(t, h1, new TauntNet.Ask(3, false), TauntNet.Ask.CODEC); t.run(() -> m.paused = false);
                t.check(plays(t, h1).isEmpty(), "seeker, eliminated, old match, trial in a match, paused: all refused");
                t.run(() -> m.go(Phase.LOBBY));
                send(t, off, new TauntNet.Ask(3, true), TauntNet.Ask.CODEC); t.check(plays(t, off).size() == 1 && at(plays(t, off).getFirst().notes().getFirst(), far), "trial taunt on the desk: " + plays(t, off) + " " + t.get(() -> off.bot.player.position()));
                t.run(() -> h3.standin = null);
            }
        });
        DevMod.add("taunt/clips", t -> {
            Path dir = t.server.getServerDirectory().resolve("paintedprophunt/taunts");
            byte[] boing = sample("boing"), rasp = sample("raspberry");
            Files.createDirectories(dir);
            try (Match m = new Match(t, TauntServer.INSTANCE)) {
                Someone a = m.join("ClipA", Role.SPECTATOR, new Vec3(0, 100, 0)), b = m.join("ClipB", Role.SPECTATOR, new Vec3(0, 100, 3));
                Files.write(dir.resolve("boing.ogg"), boing); Files.write(dir.resolve("raspberry.ogg"), rasp); Files.write(dir.resolve("twin.ogg"), boing); Files.write(dir.resolve("broken.ogg"), Arrays.copyOf(boing, 3000));
                clear(t, m);
                List<String> bad = t.get(TauntModule::reload); t.log(String.join(" | ", bad));
                t.check(bad.size() == 2 && bad.get(0).contains("broken.ogg") && bad.get(1).contains("twin.ogg"), "problems in words");
                TauntNet.Pool p = t.get(() -> trip(t, a.bot.last(TauntNet.Pool.class), TauntNet.Pool.CODEC));
                t.check(p.clips().size() == 2, "two clips offered");
                send(t, a, new TauntNet.Want(p.pool(), p.clips().stream().map(TauntNet.Entry::clip).toList()), TauntNet.Want.CODEC);
                send(t, b, new TauntNet.Want(p.pool() - 1, p.clips().stream().map(TauntNet.Entry::clip).toList()), TauntNet.Want.CODEC); send(t, b, new TauntNet.Want(p.pool(), List.of(UUID.randomUUID())), TauntNet.Want.CODEC);
                t.until(60, "delivery", () -> { TauntServer.INSTANCE.tick(); return a.bot.received(TauntNet.Piece.class).stream().mapToInt(x -> x.data().length).sum() >= boing.length + rasp.length; });
                Map<UUID, java.io.ByteArrayOutputStream> got = new HashMap<>();
                for (TauntNet.Piece x : t.get(() -> a.bot.received(TauntNet.Piece.class))) { x = trip(t, x, TauntNet.Piece.CODEC); var o = got.computeIfAbsent(x.clip(), k -> new java.io.ByteArrayOutputStream()); t.check(o.size() == x.offset(), "in order"); o.writeBytes(x.data()); }
                for (var e : got.entrySet()) t.check(TauntFolder.id(e.getValue().toByteArray()).equals(e.getKey()), "arrived whole");
                t.check(t.get(() -> b.bot.received(TauntNet.Piece.class)).isEmpty(), "old offers and unknown clips are ignored");

                int custom = 0;
                for (int i = 0; i < 60 && custom == 0; i++) { t.ticks(TauntServer.TRIAL_GAP); send(t, a, new TauntNet.Ask(3, true), TauntNet.Ask.CODEC); for (var x : plays(t, a)) for (var n : x.notes()) if (n.clip() != null) { custom++; t.check(n.builtin() == BuiltIn.insteadOf(n.clip()), "everybody gets the same replacement"); } }
                t.check(custom > 0, "clips are in the pool");

                t.run(() -> m.go(Phase.PREPARE)); t.check(t.get(TauntModule::reload).size() == 1 && t.get(TauntServer.INSTANCE::customClips) == 2, "an active match keeps its pool"); t.run(() -> m.go(Phase.LOBBY));
                Someone late = m.join("ClipLate", Role.SPECTATOR, new Vec3(0, 100, 5)); t.run(() -> TauntServer.INSTANCE.sync(late));
                t.check(t.get(() -> late.bot.last(TauntNet.Pool.class)).clips().size() == 2, "late joiner gets the offer");
            } finally {
                for (String f : new String[]{"boing", "raspberry", "twin", "broken"}) Files.deleteIfExists(dir.resolve(f + ".ogg"));
                t.run(TauntModule::reload);
            }
            t.check(t.get(TauntServer.INSTANCE::customClips) == 0, "emptied again");
        });
    }
    private static byte[] sample(String name) throws java.io.IOException { try (var in = TauntTests.class.getResourceAsStream("/taunt_samples/" + name + ".ogg")) { return in.readAllBytes(); } }
}
