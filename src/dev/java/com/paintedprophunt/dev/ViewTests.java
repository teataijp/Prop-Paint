package com.paintedprophunt.dev;

import com.paintedprophunt.api.*;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;
import com.paintedprophunt.view.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Real payloads against the real accounting. The match is a stand-in with a clock the test turns; the camera is the real sampler looking at the server's blocks. */
public final class ViewTests {
    private static final int U = ViewLedger.UNIT;

    static final class Someone extends Participant {
        Bot bot; Entity standin;
        Someone(Bot b) { super(b.id(), b.player.getScoreboardName()); bot = b; }
        @Override public ServerPlayer player() { return bot == null ? null : bot.player; }
        @Override public Entity body() { return bot == null ? standin : bot.player; }
    }

    static final class Match implements GameService, AutoCloseable {
        final TestCtx t; final GameService oldGame = Services.game; final MapService oldMaps = Services.maps; final Map<UUID, Participant> people = new LinkedHashMap<>();
        Phase phase = Phase.HUNT; int match = 3; long hunt; boolean paused; final BlockPos at; final ServerLevel level;
        Match(TestCtx t) {
            this.t = t; level = t.level(); at = t.get(() -> t.level().getSharedSpawnPos().atY(-60)).offset(8, 0, 8);
            t.run(() -> { Services.game = this; Services.maps = new MapService() { @Override public boolean isGameLevel(Level l) { return true; } }; ViewServer.INSTANCE.reset(); });
        }
        @Override public boolean open() { return true; }
        @Override public Phase phase() { return phase; }
        @Override public boolean paused() { return paused; }
        @Override public int matchId() { return match; }
        @Override public long huntTicks() { return hunt; }
        @Override public Participant get(UUID id) { return people.get(id); }
        @Override public Participant of(Entity e) { return e == null ? null : people.get(e.getUUID()); }
        @Override public Collection<Participant> all() { return people.values(); }
        Someone join(String name, Role role, double x, double y, double z) {
            Bot b = t.bot(name); b.physics = false;
            Someone s = new Someone(b); s.role = role; s.alive = true; s.wasHider = role == Role.HIDER;
            t.run(() -> { b.player.moveTo(at.getX() + x, at.getY() + y, at.getZ() + z, 0, 0); people.put(s.id, s); });
            return s;
        }
        /** A furnace locked into a cell. */
        Someone hider(String name, int x, int y, int z) {
            Someone s = join(name, Role.HIDER, x + .5, y, z + .5); s.appearance = Appearance.block(Blocks.FURNACE.defaultBlockState()); s.lock = Optional.of(new Lock(at.offset(x, y, z), Direction.DOWN, 0));
            return s;
        }
        void fill(int x0, int y0, int z0, int x1, int y1, int z1, Block b) { for (BlockPos p : BlockPos.betweenClosed(at.offset(x0, y0, z0), at.offset(x1, y1, z1))) level.setBlock(p, b.defaultBlockState(), 2); }
        double seen(Participant p) { return Services.view.viewTicks(p.id); }
        @Override public void close() { t.run(() -> { ViewServer.INSTANCE.reset(); fill(-14, 0, -14, 30, 6, 30, Blocks.AIR); Services.game = oldGame; Services.maps = oldMaps; }); }
    }

    /** What a seeker's client does, with the camera in the seeker's eyes. */
    static final class Eyes implements SightLog.Out {
        final Match m; final Someone me; final SightLog log = new SightLog(this); final Map<UUID, Sight> sights = new HashMap<>(); int seq, sent; long bytes;
        final Rays rays;
        Eyes(Match m, Someone me) {
            this.m = m; this.me = me;
            rays = new Rays((x, y, z) -> {
                BlockPos p = new BlockPos(x, y, z); var s = m.level.getBlockState(p);
                if (s.isAir() || s.is(Blocks.GLASS)) return null; if (s.isSolidRender(m.level, p)) return Quads.FULL;
                List<double[]> l = new ArrayList<>(); s.getShape(m.level, p).forAllBoxes((a, b, c, d, e, f) -> l.add(new double[]{a, b, c, d, e, f})); return Quads.boxes(l.toArray(double[][]::new));
            });
        }
        void look(Participant at) { me.bot.look(at.body().getX(), at.body().getY() + .5, at.body().getZ()); }
        void frame(double tick) {
            Vec3 e = me.player().getEyePosition(); Sight.Eye eye = new Sight.Eye(); eye.set(e.x, e.y, e.z, 70, 16 / 9.); eye.look(me.player().getYRot(), me.player().getXRot());
            List<SightLog.Glimpse> l = new ArrayList<>();
            for (Participant p : m.people.values()) {
                if (!p.livingHider()) continue;
                BlockPos c = p.lock.orElseThrow().cell(); Sight s = sights.computeIfAbsent(p.id, k -> new Sight());
                if (s.look(eye, Quads.boxes(new double[]{c.getX(), c.getY(), c.getZ(), c.getX() + 1, c.getY() + 1, c.getZ() + 1}), rays, 32)) l.add(glimpse(p, e, new Vec3(s.px, s.py, s.pz)));
            }
            log.frame(Math.round(tick * U), l);
        }
        @Override public void report(long from, long to, List<SightLog.Entry> seen) { send(new ViewNet.Report(m.match, seq++, from, to, seen)); }
        void send(ViewNet.Report r) {
            RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.buffer(), m.t.server.registryAccess()); ViewNet.Report.CODEC.encode(b, r); sent++; bytes += b.readableBytes() + 28;
            me.bot.send(ViewNet.Report.CODEC.decode(b)); m.t.check(!b.isReadable(), "read to the end");
        }
        /** An invented report: this hider, from here, all the time. */
        void claim(Participant p, Vec3 cam, long from, long to) { report(from, to, List.of(new SightLog.Entry(glimpse(p, cam, Vec3.atCenterOf(p.lock.orElseThrow().cell()).add(0, 0, -.49)), from, to, true))); }
    }
    static SightLog.Glimpse glimpse(Participant p, Vec3 e, Vec3 a) { return new SightLog.Glimpse(p.id, (float) e.x, (float) e.y, (float) e.z, (float) a.x, (float) a.y, (float) a.z); }

    public static void register() {
        DevMod.add("view/example", ViewTests::example);
        DevMod.add("view/lifecycle", ViewTests::lifecycle);
        DevMod.add("view/invented", ViewTests::invented);
        DevMod.add("view/cost", ViewTests::cost);
    }

    /** §10.4 with shutters: A sees from 2 to 5 s and from 8 to 8.2 s, B from 4 to 7 s; a second hider stands behind a wall all the time. */
    static void example(TestCtx t) throws Exception {
        try (Match m = new Match(t)) {
            Someone h = m.hider("Hidden", 0, 1, 0), walled = m.hider("Walled", 0, 1, 8), a = m.join("SeekerA", Role.SEEKER, .5, 0, -8), b = m.join("SeekerB", Role.SEEKER, -8, 0, .5);
            t.ticks(2);
            t.run(() -> {
                Eyes ea = new Eyes(m, a), eb = new Eyes(m, b); a.bot.clearInbox(); b.bot.clearInbox();
                m.fill(-3, 0, 6, 3, 5, 6, Blocks.STONE); m.fill(-3, 0, 6, -3, 5, 11, Blocks.STONE);
                for (int k = 0; k <= 200; k++) {
                    m.hunt = k; double s = k / 20.0;
                    m.fill(-3, 0, -3, 3, 5, -3, s >= 2 && s < 5 || s >= 8 && s < 8.2 ? Blocks.GLASS : Blocks.STONE); m.fill(-3, 0, -2, -3, 5, 3, s >= 4 && s < 7 ? Blocks.AIR : Blocks.STONE);
                    ea.look(h); eb.look(h);
                    for (int f = 0; f < 4; f++) { ea.frame(k + f / 4.0); eb.frame(k + f / 4.0); }
                    if (k == 90) t.near(m.seen(h), 50, 0, "in the middle");
                }
                t.near(m.seen(h), 100, 0, "exactly five seconds"); t.near(m.seen(walled), 0, 0, "never seen behind the wall");
                t.check(ea.sent > 25 && eb.sent > 25, "went over the wire: " + ea.sent + " and " + eb.sent);
                t.check(ViewServer.INSTANCE.refused == 0, "nothing refused");
                for (Someone p : List.of(h, walled, a, b)) for (CustomPacketPayload x : p.bot.received(CustomPacketPayload.class)) t.check(!x.type().id().getPath().startsWith("view/"), "the server never answers");
                t.log(String.format(Locale.ROOT, "%d reports, %.0f bytes each", ea.sent + eb.sent, (ea.bytes + eb.bytes) / (double) (ea.sent + eb.sent)));
            });
        }
    }

    static void run(Match m, Eyes e, int ticks) { for (int i = 0; i < ticks; i++) { m.hunt++; for (int f = 0; f < 3; f++) e.frame(m.hunt + f / 3.0); } }

    static void lifecycle(TestCtx t) throws Exception {
        try (Match m = new Match(t)) {
            Someone h = m.hider("One", 0, 1, 0), g = m.hider("Two", 2, 1, 0), s = m.join("Seeker", Role.SEEKER, 1, 0, -7), s2 = m.join("Other", Role.SEEKER, 1, 0, -8);
            t.ticks(2); ViewServer v = ViewServer.INSTANCE;
            t.run(() -> {
                Eyes e = new Eyes(m, s), e2 = new Eyes(m, s2); e.look(h); e2.look(h);
                m.hunt = 9; run(m, e, 40); // sees both from tick 10 on
                t.near(m.seen(h), 40 - 1, .01, "open interval up to now, " + m.hunt);
                // the clock stands during a pause, however long it is
                m.paused = true; double p = m.seen(h); m.paused = false; run(m, e, 10); t.near(m.seen(h), p + 10, .01, "nothing lost or won by a pause");
                // eliminated between two reports
                m.hunt += 2; double at = m.seen(h); t.near(at, p + 12, .01, "up to the instant of the hit");
                h.alive = false; h.survivedTicks = m.hunt; v.eliminated(new Elimination(1, h, s, null, Vec3.ZERO, 0, 1, Vec3.ZERO, Vec3.ZERO)); v.role(h);
                run(m, e, 30); t.near(m.seen(h), at, 0, "final"); double two = m.seen(g); t.near(two, at + 30, .01, "the other one goes on");
                // the seeker leaves: what was reported counts, no more is assumed, and nothing arrives any more
                v.left(s); s.alive = true; double left = m.seen(g); t.check(left <= two && left > two - 3, "closed at the last report"); m.hunt += 8; t.near(m.seen(g), left, 0, "no observer");
                // reconnected with a new count, then a glimpse too short to matter
                m.hunt += 20; v.sync(s); Eyes back = new Eyes(m, s); run(m, back, 4); back.log.stop((m.hunt + 1) * U); t.near(m.seen(g), left, .01, "a fifth of a second is nothing"); m.hunt += 5; run(m, back, 20); double again = m.seen(g); t.near(again, left + 19, 1.01, "a new interval");
                // turned into a hider: reports of a former seeker mean nothing
                s.role = Role.HIDER; s.lock = Optional.of(new Lock(m.at.offset(0, 9, 0), Direction.DOWN, 0)); v.role(s); double off = m.seen(g); run(m, back, 40); t.near(m.seen(g), off, 0, "not a seeker any more");
                // the hunt ends with an open interval; survival limits the time
                e2.log.clear(); run(m, e2, 60); double end = m.seen(g); t.near(end, off + 59, 1.01, "second seeker"); m.phase = Phase.RESULTS; v.phase(Phase.HUNT, Phase.RESULTS); m.hunt += 9; run(m, e2, 40); t.near(m.seen(g), end, 0, "over");
                g.survivedTicks = 50; t.near(m.seen(g), 50, 0, "never longer than the life");
                v.reset(); v.reset(); t.near(m.seen(g), 0, 0, "forgotten");
            });
        }
    }

    static void invented(TestCtx t) throws Exception {
        try (Match m = new Match(t)) {
            Someone h = m.hider("Victim", 0, 1, 0), s = m.join("Cheat", Role.SEEKER, .5, 0, -7), h2 = m.hider("Friend", 4, 1, 0);
            t.ticks(2);
            t.run(() -> {
                ViewServer v = ViewServer.INSTANCE; Eyes e = new Eyes(m, s); Vec3 eye = s.player().getEyePosition(); long[] c = {0};
                record Try(String what, Runnable before, Vec3 cam, double least, double most) {}
                Runnable look = () -> e.look(h), wall = () -> { m.fill(-6, 0, -3, 6, 9, -3, Blocks.STONE); e.look(h); };
                for (Try x : new Try[]{
                        new Try("an honest claim", look, eye, 59, 60),
                        new Try("camera beyond any boom", look, eye.add(0, 15, 0), 0, 0),
                        new Try("back turned", () -> { e.look(h); s.player().setYRot(s.player().getYRot() + 180); }, eye, 0, 0),
                        new Try("through a wall", wall, eye, 0, 0),
                        new Try("camera put in front of the wall", wall, new Vec3(eye.x, eye.y, m.at.getZ() - 1.5), 0, 0),
                        new Try("over the wall by a camera that is not walled in", () -> { m.fill(-6, 3, -3, 6, 9, -3, Blocks.AIR); e.look(h); s.player().setXRot(20); }, eye.add(0, 4.5, 0), 59, 60)}) {
                    m.fill(-6, 0, -3, 6, 9, -3, Blocks.AIR); v.reset(); x.before.run(); m.hunt = 0;
                    for (int k = 0; k < 30; k++) { m.hunt += 2; e.claim(h, x.cam, (m.hunt - 2) * U, m.hunt * U); }
                    double got = m.seen(h); t.log(x.what + ": " + got); t.check(got >= x.least && got <= x.most, x.what + " counted " + got);
                }
                m.fill(-6, 0, -3, 6, 9, -3, Blocks.AIR); e.look(h);
                // time that has not passed, the same time again, another match, old numbers
                v.reset(); m.hunt = 100; for (int k = 0; k < 60; k++) e.claim(h, eye, k * 32L, k * 32L + 32); t.check(m.seen(h) <= 100, "not more than has passed: " + m.seen(h));
                v.reset(); for (int n = 0; n < 5; n++) for (int k = 0; k < 10; k++) e.claim(h, eye, k * 32L, k * 32L + 32); t.near(m.seen(h), 20, .01, "repeated reports count once"); // 20 ticks, long ago
                v.reset(); m.match++; ViewNet.Report old = new ViewNet.Report(m.match - 1, 9000, 0, 320, List.of(new SightLog.Entry(glimpse(h, eye, Vec3.atCenterOf(h.lock.get().cell())), 0, 320, true))); e.send(old); t.near(m.seen(h), 0, 0, "another match");
                m.phase = Phase.PREPARE; e.claim(h, eye, 0, 320); m.phase = Phase.HUNT; t.near(m.seen(h), 0, 0, "before the hunt");
                s.alive = false; e.claim(h, eye, 0, 320); s.alive = true; t.near(m.seen(h), 0, 0, "dead seekers see nothing");
                Eyes friend = new Eyes(m, h2); friend.claim(h, h2.player().getEyePosition(), 0, 320); t.near(m.seen(h), 0, 0, "hiders do not report");
                // flood
                v.reset(); long before = v.refused; for (int k = 0; k < 1000; k++) e.claim(h, eye, k, k + 1); t.check(v.refused - before >= 850, "flood cut off");
                // broken packets
                RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.buffer(), t.server.registryAccess()); b.writeVarInt(1).writeVarInt(1).writeVarLong(0).writeVarInt(5).writeVarInt(1 << 28);
                try { ViewNet.Report.CODEC.decode(b); t.check(false, "accepted a huge count"); } catch (io.netty.handler.codec.DecoderException ok) { c[0]++; }
                b.clear(); ViewNet.Report.CODEC.encode(b, new ViewNet.Report(1, 1, 0, 32, List.of(new SightLog.Entry(new SightLog.Glimpse(h.id, Float.NaN, 0, 0, 0, 0, 0), 0, 32, true))));
                try { ViewNet.Report.CODEC.decode(b); t.check(false, "accepted NaN"); } catch (io.netty.handler.codec.DecoderException ok) { c[0]++; }
                t.check(c[0] == 2, "both refused");
            });
        }
    }

    /** Two seekers who see 16 hiders at once for a minute. */
    static void cost(TestCtx t) throws Exception {
        try (Match m = new Match(t)) {
            for (int i = 0; i < 16; i++) m.hider("H" + i, i % 8 * 2 - 7, 1 + i / 8 * 2, 6);
            Someone a = m.join("SeekA", Role.SEEKER, .5, 0, -12), b = m.join("SeekB", Role.SEEKER, 1.5, 0, -12); t.ticks(2);
            t.run(() -> {
                List<ViewNet.Report>[] made = new List[]{new ArrayList<>(), new ArrayList<>()}; Someone[] who = {a, b}; long[] bytes = {0};
                for (int s = 0; s < 2; s++) {
                    int me = s; Vec3 eye = who[s].player().getEyePosition(); who[s].bot.look(m.at.getX() + .5, m.at.getY() + 2, m.at.getZ() + 6); int[] seq = {0};
                    SightLog log = new SightLog((f, to, l) -> made[me].add(new ViewNet.Report(m.match, seq[0]++, f, to, l)));
                    List<SightLog.Glimpse> all = new ArrayList<>(); for (Participant p : m.people.values()) if (p.livingHider()) all.add(glimpse(p, eye, Vec3.atCenterOf(p.lock.orElseThrow().cell()).add(0, 0, -.49)));
                    for (int k = 0; k <= 1200; k++) log.frame(k * (long) U, all);
                }
                var cpu = java.lang.management.ManagementFactory.getThreadMXBean(); long spent = 0, worst = 0; int[] next = {0, 0};
                for (int round = 0; round < 2; round++) { // the first one warms up
                    ViewServer.INSTANCE.reset(); spent = worst = 0; next[0] = next[1] = 0; m.hunt = 0;
                    for (int k = 0; k <= 1200; k++) {
                        m.hunt = k; long n0 = cpu.getCurrentThreadCpuTime();
                        for (int s = 0; s < 2; s++) while (next[s] < made[s].size() && made[s].get(next[s]).to() <= k * (long) U) {
                            if (next[s] % 100 == 0) ViewServer.INSTANCE.sync(who[s]); // the clock of the test runs faster than server ticks, which refill the allowance
                            who[s].bot.send(made[s].get(next[s]++));
                        }
                        long d = cpu.getCurrentThreadCpuTime() - n0; spent += d; worst = Math.max(worst, d);
                    }
                }
                for (Participant p : m.people.values()) if (p.livingHider()) t.near(m.seen(p), 1200, 0, "seen all the time");
                RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), t.server.registryAccess()); ViewNet.Report.CODEC.encode(buf, made[0].get(5));
                t.log(String.format(Locale.ROOT, "2 seekers x 16 hiders in plain view: %.0f us per tick, worst %.0f us, report of %d bytes ten times a second", spent / 1201e3, worst / 1e3, buf.readableBytes()));
                t.check(spent / 1201e6 < 1, "cheap on the server");
            });
        }
    }
}
