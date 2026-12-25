package com.paintedprophunt.dev;

import com.paintedprophunt.api.*;
import com.paintedprophunt.core.*;
import com.paintedprophunt.core.paint.*;
import com.paintedprophunt.paint.PaintNet;
import com.paintedprophunt.paint.PaintServer;
import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.*;

/** The real paint server against bots that run the real client replica. The match itself is a stand-in, so these fixtures need no other module. */
public final class PaintTests {
    static final int RED = 0xFFE03020, BLUE = 0xFF2040E0, FRONT = SurfaceId.of("b/0,0,0/south/0,0,16,16@16"), BACK = SurfaceId.of("b/0,0,0/north/0,0,16,16@16");

    static final class Someone extends Participant {
        Bot bot;
        Someone(Bot b) { super(b.id(), b.player.getScoreboardName()); bot = b; }
        @Override public ServerPlayer player() { return bot == null ? null : bot.player; }
        @Override public Entity body() { return player(); }
    }

    /** Stand-in match. */
    static final class Match implements GameService, AutoCloseable {
        final TestCtx t; final Map<UUID, Participant> people = new LinkedHashMap<>();
        final GameService oldGame = Services.game; final MapService oldMaps = Services.maps;
        boolean open = true, paused; Phase phase = Phase.HUNT; int match = 7; final Set<UUID> practising = new HashSet<>();
        MatchSettings settings = settings(false, false);
        final List<Client> clients = new ArrayList<>();
        Match(TestCtx t) {
            this.t = t;
            t.run(() -> { Services.game = this; Services.maps = new MapService() { @Override public boolean isGameLevel(Level l) { return true; } }; });
        }
        static MatchSettings settings(boolean paste, boolean together) { var d = MatchSettings.DEFAULT; return new MatchSettings(d.map(), 1, 180, 600, 0, true, 60, 32, d.elimination(), d.ident(), paste, together); }
        @Override public boolean open() { return open; }
        @Override public Phase phase() { return phase; }
        @Override public boolean paused() { return paused; }
        @Override public int matchId() { return match; }
        @Override public MatchSettings settings() { return settings; }
        @Override public Participant get(UUID id) { return people.get(id); }
        @Override public Collection<Participant> all() { return people.values(); }
        @Override public boolean practice(Participant p) { return practising.contains(p.id); }
        Client join(String name, Role role, Block form) {
            Bot b = t.bot(name);
            return t.get(() -> {
                b.physics = false;
                Someone s = new Someone(b); s.role = role; s.alive = role != Role.SPECTATOR; s.appearance = form == null ? Appearance.HUMANOID : Appearance.block(form.defaultBlockState());
                people.put(s.id, s);
                Client c = new Client(this, b, s); clients.add(c);
                PaintServer.INSTANCE.sync(s);
                return c;
            });
        }
        /** Lets clients and server exchange packets for some ticks. */
        void run(int ticks) throws InterruptedException { for (int i = 0; i < ticks; i++) { t.run(() -> clients.forEach(Client::step)); t.ticks(1); } t.run(() -> clients.forEach(Client::receive)); }
        void equal(String what) { t.run(() -> { for (Client c : clients) c.same(what); }); }
        @Override public void close() throws InterruptedException { t.run(() -> { PaintServer.INSTANCE.reset(); open = false; }); t.ticks(2); t.run(() -> { Services.game = oldGame; Services.maps = oldMaps; }); }
    }

    /** A bot with the real client side of painting. Every payload goes through its codec and is counted. */
    static final class Client implements PaintReplica.Out {
        final Match m; final Bot bot; final Participant me; final PaintReplica replica = new PaintReplica(this);
        long up, down, downMax, liveBytes; int resyncs, matchId; boolean deaf; final Map<Integer, PaintNet.Reason> closed = new HashMap<>(); PaintNet.Reason refused = PaintNet.Reason.NONE; List<PaintNet.Partner> partners = List.of();
        Client(Match m, Bot b, Participant p) { this.m = m; bot = b; me = p; }
        @Override public void dirty(UUID p, String f, int s, Rect r) {}
        @Override public void resync(int[] h) { resyncs++; send(new PaintNet.Resync(h), PaintNet.Resync.CODEC); }
        @Override public void send(int session, int first, List<PaintAction> a) { send(new PaintNet.Edit(session, matchId, first, a), PaintNet.Edit.CODEC); }
        <T extends CustomPacketPayload> void send(T p, StreamCodec<RegistryFriendlyByteBuf, T> codec) {
            RegistryFriendlyByteBuf b = buf(); codec.encode(b, p); up += b.readableBytes() + p.type().id().toString().length() + 2; // plus channel name and packet id
            bot.send(codec.decode(b));
            m.t.check(!b.isReadable(), "payload read to the end");
        }
        RegistryFriendlyByteBuf buf() { return new RegistryFriendlyByteBuf(Unpooled.buffer(), m.t.server.registryAccess()); }
        <T extends CustomPacketPayload> T trip(T p, StreamCodec<RegistryFriendlyByteBuf, T> codec) {
            RegistryFriendlyByteBuf b = buf(); codec.encode(b, p); int n = b.readableBytes() + p.type().id().toString().length() + 2; down += n; downMax = Math.max(downMax, n); if (p instanceof PaintNet.Live) liveBytes += n;
            return codec.decode(b);
        }
        int open(Participant target) { return open(target, target.appearance.formKey()); }
        int open(Participant target, String form) { matchId = m.match; int s = replica.open(target.id, form); send(new PaintNet.Open(s, matchId, target.id, form), PaintNet.Open.CODEC); return s; }
        void shut() { int s = replica.session(); replica.close(); send(new PaintNet.Close(s), PaintNet.Close.CODEC); }
        void ask(PaintNet.Ask a, Client other) { send(new PaintNet.Collaborate(m.match, a, other.me.id), PaintNet.Collaborate.CODEC); }
        void receive() {
            for (CustomPacketPayload p : bot.received(CustomPacketPayload.class)) {
                if (deaf) continue;
                switch (p) {
                    case PaintNet.Live l -> { for (var b : trip(l, PaintNet.Live.CODEC).batches()) replica.live(b.handle(), b.player(), b.form(), b.first(), b.ops()); }
                    case PaintNet.Ack a -> { a = trip(a, PaintNet.Ack.CODEC); replica.ack(a.session(), a.seq(), a.undo(), a.redo()); if (a.reason() != PaintNet.Reason.NONE) refused = a.reason(); }
                    case PaintNet.Closed c -> { c = trip(c, PaintNet.Closed.CODEC); closed.put(c.session(), c.reason()); replica.closed(c.session()); }
                    case PaintNet.Index i -> replica.index(trip(i, PaintNet.Index.CODEC).defs());
                    case PaintNet.Chunk c -> { c = trip(c, PaintNet.Chunk.CODEC); replica.snapshot(c.handle(), c.revision(), c.first(), c.last(), Unpooled.wrappedBuffer(c.tiles())); }
                    case PaintNet.Drop d -> replica.drop(trip(d, PaintNet.Drop.CODEC).handles());
                    case PaintNet.Partners q -> partners = trip(q, PaintNet.Partners.CODEC).list();
                    default -> {}
                }
            }
            bot.clearInbox();
        }
        void step() { receive(); replica.tick(); }
        Canvas sees(Participant p, int surface) { Painting g = replica.get(p.id, p.appearance.formKey()); return g == null ? null : g.get(surface); }
        void same(String what) {
            for (Participant p : m.people.values()) for (Block f : new Block[]{null, Blocks.FURNACE, Blocks.OAK_PLANKS, Blocks.BIRCH_PLANKS}) {
                String key = f == null ? "humanoid" : Appearance.block(f.defaultBlockState()).formKey();
                Painting a = Services.paint.get(p.id, key), b = replica.get(p.id, key);
                m.t.check((a == null ? Map.of() : a.faces()).equals(b == null ? Map.of() : b.faces()), what + ": " + me.name + " sees " + p.name + "'s " + key + " wrong");
            }
            m.t.check(replica.pendingActions() == 0, what + ": " + me.name + " still has pending edits");
        }
        PaintNet.Relation relation(Client c) { return partners.stream().filter(p -> p.other().equals(c.me.id)).map(PaintNet.Partner::relation).findFirst().orElse(null); }
    }

    static Painting server(Client c) { return Services.paint.get(c.me.id, c.me.appearance.formKey()); }

    /** 144 mouse samples per second, seven a tick, in one unbroken drag of 40 ticks over the head of whatever body the bot has. */
    private static final class Drag implements PerfTests.Painter {
        private final Map<UUID, int[]> state = new HashMap<>(); // session, sequence, gesture, x, y
        private int sessions;
        @Override public void open(Bot b) {
            Participant p = Services.game.get(b.id()); int[] s = {++sessions, 0, 1, 16, 16}; state.put(b.id(), s);
            b.send(new PaintNet.Open(s[0], Services.game.matchId(), p.id, p.appearance.formKey()));
        }
        @Override public void drag(Bot b, int tick) {
            int[] s = state.get(b.id()); if (s == null) return;
            int[] pts = new int[16]; pts[0] = s[3]; pts[1] = s[4];
            for (int i = 1; i < 8; i++) { double a = (tick * 7 + i) * .13 + b.id().hashCode() % 7; pts[i * 2] = (int) (16 + 13 * Math.cos(a)); pts[i * 2 + 1] = (int) (16 + 13 * Math.sin(a * 1.7)); }
            s[3] = pts[14]; s[4] = pts[15];
            List<PaintAction> l = new ArrayList<>(); l.add(new PaintAction.Draw(s[2], new PaintOp.Stroke(HEAD, 32, 32, 0xFF000000 | (tick * 7919 & 0xFFFFFF), 3, pts))); if (tick % 40 == 39) l.add(new PaintAction.End(s[2]++));
            b.send(new PaintNet.Edit(s[0], Services.game.matchId(), s[1] + 1, l)); s[1] += l.size();
        }
        @Override public long accepted(Bot b) { Participant p = Services.game.get(b.id()); Painting g = p == null ? null : Services.paint.get(p.id, p.appearance.formKey()); return g == null ? 0 : g.revision; }
    }
    private static final int HEAD = SurfaceId.of("head/0/north");

    public static void register() {
        PerfTests.painter = new Drag();
        DevMod.add("paint/live", PaintTests::live);
        DevMod.add("paint/refusals", PaintTests::refusals);
        DevMod.add("paint/freeze", PaintTests::freeze);
        DevMod.add("paint/sync", PaintTests::sync);
        DevMod.add("paint/collaboration", PaintTests::collaboration);
        DevMod.add("paint/forms-reset", PaintTests::formsAndReset);
        DevMod.add("paint/overload", PaintTests::overload);
        DevMod.add("paint/bandwidth", PaintTests::bandwidth);
    }

    static void live(TestCtx t) throws Exception {
        try (Match m = new Match(t)) {
            Client a = m.join("Ada", Role.HIDER, Blocks.FURNACE), b = m.join("Ben", Role.SEEKER, null);
            m.run(3);
            t.run(() -> { a.open(a.me); a.replica.stroke(FRONT, 64, 64, RED, 6, 5, 5); });
            for (int i = 1; i < 10; i++) { int k = i; t.run(() -> a.replica.stroke(FRONT, 64, 64, RED, 6, 5 + k * 6, 5 + k * 3)); m.run(1); }
            t.run(() -> t.check(b.sees(a.me, FRONT) != null && b.sees(a.me, FRONT).get(35, 20) == RED && b.sees(a.me, BACK) == null, "the seeker sees the front live, the back stays white"));
            t.run(() -> { a.replica.endGesture(); a.replica.fill(BACK, 64, 64, BLUE); });
            m.run(4); m.equal("after a drag and a fill");
            t.run(() -> t.check(a.replica.undoSteps() == 2 && a.replica.step(false), "two steps"));
            m.run(4); m.equal("after undo");
            t.run(() -> { t.check(b.sees(a.me, BACK).blank() && a.replica.redoSteps() == 1, "only the fill is undone"); a.replica.step(true); });
            m.run(4); m.equal("after redo");
            t.run(() -> { t.check(b.sees(a.me, BACK).get(9, 9) == BLUE, "redone"); a.shut(); a.open(a.me); });
            m.run(3);
            t.run(() -> t.check(a.replica.undoSteps() == 2, "history survives closing the editor"));
            // seekers paint over their skin with the same code
            t.run(() -> { b.me.appearance = Appearance.SEEKER; b.open(b.me); b.replica.fill(5, 32, 32, RED); }); m.run(4);
            t.run(() -> { t.check(a.sees(b.me, 5).get(1, 1) == RED, "painted seeker"); t.check(a.resyncs == 0 && b.resyncs == 0, "no resync needed"); });
        }
    }

    static void refusals(TestCtx t) throws Exception {
        try (Match m = new Match(t)) {
            Client a = m.join("Ada", Role.HIDER, Blocks.FURNACE), b = m.join("Ben", Role.HIDER, Blocks.FURNACE), s = m.join("Sue", Role.SPECTATOR, null);
            m.run(2);
            t.run(() -> { a.open(a.me); a.replica.fill(FRONT, 64, 64, RED); }); m.run(3);
            // somebody else's painting, and a spectator
            int[] n = new int[3];
            t.run(() -> { n[0] = b.open(a.me); b.replica.fill(FRONT, 64, 64, BLUE); n[1] = s.open(s.me); s.replica.fill(FRONT, 64, 64, BLUE); }); m.run(3);
            t.run(() -> { t.check(b.closed.get(n[0]) == PaintNet.Reason.COLLABORATION_OFF && s.closed.get(n[1]) == PaintNet.Reason.NOT_ALLOWED, "refused " + b.closed + s.closed); t.check(server(a).get(FRONT).get(3, 3) == RED && server(s) == null, "nothing changed"); });
            m.equal("after foreign edits");
            // malformed ops, straight past the client's own checks
            PaintOp[] bad = {new PaintOp.Fill(FRONT, 32, 64, BLUE), new PaintOp.Fill(0, 64, 64, BLUE), new PaintOp.Fill(BACK, 513, 64, BLUE), new PaintOp.Fill(BACK, Integer.MAX_VALUE, 2, BLUE), new PaintOp.Stroke(FRONT, 64, 64, BLUE, 33, new int[]{1, 1}),
                    new PaintOp.Stroke(FRONT, 64, 64, BLUE, 1, new int[]{500, 1}), new PaintOp.Region(FRONT, 64, 64, 0, 0, 1, 1, new int[]{BLUE}), new PaintOp.Paste(FRONT, 64, 64, 0, 0, 1, 1, new int[]{BLUE})};
            int before = t.get(() -> server(a).revision);
            for (int i = 0; i < bad.length; i++) {
                int k = i;
                t.run(() -> { a.refused = PaintNet.Reason.NONE; int id = a.open(a.me); a.send(id, 1, List.of(new PaintAction.Draw(1, bad[k]))); }); m.run(2);
                t.run(() -> { t.check(a.refused == (bad[k] instanceof PaintOp.Paste ? PaintNet.Reason.PASTE_OFF : PaintNet.Reason.INVALID), "op " + k + " refused: " + a.refused); t.check(server(a).revision == before && server(a).faces().size() == 1, "op " + k + " left no trace"); });
            }
            // stale match, replayed numbers, wrong form
            t.run(() -> { n[0] = a.open(a.me); a.matchId = 6; a.replica.fill(FRONT, 64, 64, BLUE); }); m.run(3);
            t.run(() -> t.check(a.closed.get(n[0]) == PaintNet.Reason.STALE && server(a).revision == before && a.sees(a.me, FRONT).get(0, 0) == RED, "stale match id refused and the guess taken back"));
            t.run(() -> { n[0] = a.open(a.me); a.send(n[0], 1, List.of(new PaintAction.Draw(1, new PaintOp.Fill(FRONT, 64, 64, RED)))); a.send(n[0], 1, List.of(new PaintAction.Draw(2, new PaintOp.Fill(FRONT, 64, 64, BLUE)))); }); m.run(3);
            t.run(() -> t.check(a.closed.get(n[0]) == PaintNet.Reason.INVALID && server(a).get(FRONT).get(0, 0) == RED, "replayed number refused"));
            t.run(() -> n[0] = a.open(a.me, "block/minecraft:oak_planks")); m.run(3);
            t.run(() -> t.check(a.closed.get(n[0]) == PaintNet.Reason.FORM_CHANGED, "not the current form"));
            // pause: the editor stays, edits do not count, nothing is queued for later
            t.run(() -> { m.paused = true; n[0] = a.open(a.me); a.replica.fill(FRONT, 64, 64, BLUE); }); m.run(3);
            t.run(() -> { t.check(a.refused == PaintNet.Reason.PAUSED && a.replica.session() == n[0] && a.sees(a.me, FRONT).get(0, 0) == RED, "paused"); m.paused = false; }); m.run(3);
            t.run(() -> { t.check(server(a).get(FRONT).get(0, 0) == RED, "no burst on resume"); a.replica.fill(FRONT, 64, 64, BLUE); }); m.run(3);
            t.run(() -> t.check(server(a).get(FRONT).get(0, 0) == BLUE, "same editor goes on"));
            // paste switched on
            t.run(() -> { m.settings = Match.settings(true, false); a.replica.paste(BACK, 64, 64, 60, 60, 8, 8, filled(64, RED)); }); m.run(3);
            t.run(() -> { t.check(server(a).get(BACK).get(63, 63) == RED && server(a).get(BACK).get(59, 59) == 0, "clipped paste"); a.replica.fill(FRONT, 64, 64, RED); }); m.run(3);
            t.run(() -> t.check(server(a).get(BACK).get(63, 63) == RED, "copies are independent")); m.equal("at the end");
            t.run(() -> { // what the decoder refuses before anything is allocated
                for (PaintOp op : new PaintOp[]{new PaintOp.Stroke(1, 64, 64, RED, 1, new int[600]), new PaintOp.Paste(1, 64, 64, 0, 0, 65, 64, filled(65 * 64, RED))}) {
                    boolean threw = false;
                    try { a.send(new PaintNet.Edit(1, 7, 1, List.of(new PaintAction.Draw(1, op))), PaintNet.Edit.CODEC); } catch (RuntimeException e) { threw = true; }
                    t.check(threw, "oversize payload does not decode");
                }
            });
        }
    }
    static int[] filled(int n, int c) { int[] a = new int[n]; Arrays.fill(a, c); return a; }

    static void freeze(TestCtx t) throws Exception {
        try (Match m = new Match(t)) {
            m.settings = Match.settings(false, true);
            Client a = m.join("Ada", Role.HIDER, Blocks.FURNACE), b = m.join("Ben", Role.SEEKER, null), h = m.join("Hal", Role.HIDER, Blocks.OAK_PLANKS);
            m.run(2);
            int[] session = new int[2];
            t.run(() -> { session[0] = a.open(a.me); h.ask(PaintNet.Ask.REQUEST, a); a.ask(PaintNet.Ask.ACCEPT, h); session[1] = h.open(a.me); });
            for (int i = 0; i < 6; i++) { int k = i; t.run(() -> { a.replica.stroke(FRONT, 64, 64, RED, 5, 5 + k * 5, 20); h.replica.stroke(FRONT, 64, 64, BLUE, 5, 5 + k * 5, 40); }); m.run(1); }
            Painting[] last = new Painting[1];
            t.run(() -> {
                a.replica.stroke(FRONT, 64, 64, RED, 5, 40, 20); a.replica.tick(); // accepted before the shot
                int revision = server(a).revision;
                last[0] = Services.paint.freeze(a.me); // the shot
                a.replica.stroke(FRONT, 64, 64, RED, 5, 40, 60); a.replica.tick(); h.replica.stroke(FRONT, 64, 64, BLUE, 5, 40, 60); h.replica.tick(); // on its way when the shot fell
                t.check(last[0].revision == revision && last[0].get(FRONT).get(40, 20) == RED && last[0].get(FRONT).get(40, 60) == 0, "exact last accepted stroke");
            });
            m.run(4);
            t.run(() -> {
                t.check(a.closed.get(session[0]) == PaintNet.Reason.ENDED && h.closed.get(session[1]) == PaintNet.Reason.ENDED, "both editors closed");
                t.check(server(a).faces().equals(last[0].faces()) && server(a).revision == last[0].revision, "later strokes refused");
                session[0] = a.open(a.me); a.replica.fill(FRONT, 64, 64, BLUE);
            });
            m.run(4); m.equal("everybody holds the final art");
            t.run(() -> { t.check(a.closed.get(session[0]) == PaintNet.Reason.FROZEN && b.sees(a.me, FRONT).equals(last[0].get(FRONT)), "this life is finished");
                a.me.role = Role.SEEKER; a.me.appearance = Appearance.SEEKER; PaintServer.INSTANCE.role(a.me); a.open(a.me); a.replica.fill(3, 32, 32, BLUE); });
            m.run(4);
            t.run(() -> t.check(b.sees(a.me, 3).get(0, 0) == BLUE && last[0].get(3) == null, "an infected hider paints a new life"));
        }
    }

    static void sync(TestCtx t) throws Exception {
        try (Match m = new Match(t)) {
            m.settings = Match.settings(true, false);
            Client a = m.join("Ada", Role.HIDER, Blocks.FURNACE), b = m.join("Ben", Role.HIDER, Blocks.OAK_PLANKS), v = m.join("Vic", Role.SPECTATOR, null);
            Random r = new Random(1);
            m.run(2);
            t.run(() -> { a.open(a.me); b.open(b.me); a.replica.paste(77, 512, 512, 0, 0, 512, 512, noise(r, 512 * 512)); b.replica.fill(FRONT, 64, 64, RED); });
            m.run(20); m.equal("large paste");
            Client late = m.join("Lea", Role.SPECTATOR, null);
            for (int i = 0; i < 60; i++) { t.run(() -> { a.replica.stroke(77, 512, 512, RED, 12, r.nextInt(512), r.nextInt(512)); b.replica.stroke(FRONT, 64, 64, 0, 3, r.nextInt(64), r.nextInt(64)); }); m.run(1); }
            t.run(() -> { a.replica.endGesture(); b.replica.endGesture(); }); m.run(20); m.equal("joined while two people paint");
            t.run(() -> { t.check(late.resyncs == 1 && late.downMax < 40000, "one bounded resync, largest packet " + late.downMax); t.log("512x512 noise joined in packets of at most " + late.downMax + " bytes, " + late.down / 1024 + " KiB in all"); });
            // a hole in the stream
            t.run(() -> { v.deaf = true; a.replica.fill(5, 64, 64, RED); }); m.run(3);
            t.run(() -> { v.deaf = false; a.replica.fill(6, 64, 64, RED); }); m.run(60); m.equal("after a revision gap");
            t.run(() -> t.check(v.resyncs >= 1 && a.resyncs == 0, "only the one with the gap asked"));
            // reconnect: the painter's record and history live on
            int[] before = new int[1];
            t.run(() -> { a.shut(); a.receive(); PaintServer.INSTANCE.left(a.me); ((Someone) a.me).bot = null; a.bot.disconnect(); m.clients.remove(a); before[0] = server(a).revision; }); m.run(2);
            Bot again = t.bot("Ada");
            Client a2 = t.get(() -> { ((Someone) a.me).bot = again; again.physics = false; Client c = new Client(m, again, a.me); m.clients.add(c); PaintServer.INSTANCE.sync(a.me); return c; });
            m.run(40); m.equal("reconnected");
            t.run(() -> { a2.open(a.me); }); m.run(2);
            t.run(() -> { t.check(a2.replica.undoSteps() > 0 && server(a).revision == before[0], "history kept"); a2.replica.step(false); }); m.run(3); m.equal("undo after reconnecting");
            // a second sync costs next to nothing
            long[] n = new long[1];
            t.run(() -> { n[0] = v.down; PaintServer.INSTANCE.sync(v.me); }); m.run(4);
            t.run(() -> t.check(v.down - n[0] < 400, "sync of an up to date client: " + (v.down - n[0]) + " bytes"));
        }
    }
    static int[] noise(Random r, int n) { int[] p = new int[n]; for (int i = 0; i < n; i++) p[i] = 0xFF000000 | r.nextInt(1 << 24); return p; }

    static void collaboration(TestCtx t) throws Exception {
        try (Match m = new Match(t)) {
            m.settings = Match.settings(false, true);
            Client a = m.join("Ada", Role.HIDER, Blocks.FURNACE), b = m.join("Ben", Role.HIDER, Blocks.OAK_PLANKS), k = m.join("Kim", Role.SEEKER, null);
            int[] s = new int[1];
            m.run(2);
            t.run(() -> { s[0] = b.open(a.me); b.ask(PaintNet.Ask.REQUEST, a); k.ask(PaintNet.Ask.REQUEST, a); }); m.run(3);
            t.run(() -> { t.check(b.closed.get(s[0]) == PaintNet.Reason.NOT_ALLOWED, "asking is not enough"); t.check(a.partners.size() == 1 && a.relation(b) == PaintNet.Relation.INCOMING && b.relation(a) == PaintNet.Relation.OUTGOING, "only the hider's request arrives"); a.ask(PaintNet.Ask.DECLINE, b); b.ask(PaintNet.Ask.ACCEPT, a); }); m.run(3);
            t.run(() -> { t.check(a.partners.isEmpty() && b.partners.isEmpty(), "declined"); b.ask(PaintNet.Ask.REQUEST, a); }); m.run(3);
            t.run(() -> t.check(a.partners.isEmpty(), "no pestering")); m.run(205);
            t.run(() -> { b.ask(PaintNet.Ask.REQUEST, a); a.ask(PaintNet.Ask.ACCEPT, b); }); m.run(3);
            t.run(() -> { t.check(b.relation(a) == PaintNet.Relation.MAY_PAINT && a.relation(b) == PaintNet.Relation.GUEST, "accepted"); a.open(a.me); s[0] = b.open(a.me); });
            Random r = new Random(4);
            for (int i = 0; i < 60; i++) {
                t.run(() -> { for (Client c : new Client[]{a, b}) switch (r.nextInt(8)) { case 0 -> c.replica.endGesture(); case 1 -> c.replica.step(r.nextBoolean()); default -> c.replica.stroke(FRONT, 64, 64, c == a ? RED : BLUE, 7, r.nextInt(64), r.nextInt(64)); } });
                m.run(1);
            }
            t.run(() -> { a.replica.endGesture(); b.replica.endGesture(); }); m.run(4); m.equal("two artists, one face");
            t.run(() -> { a.replica.fill(BACK, 64, 64, RED); }); m.run(2);
            t.run(() -> { b.replica.stroke(BACK, 64, 64, BLUE, 10, 30, 30); b.replica.endGesture(); }); m.run(3);
            t.run(() -> a.replica.step(false)); m.run(3);
            t.run(() -> { t.check(server(a).get(BACK).get(30, 30) == BLUE && server(a).get(BACK).get(1, 1) == 0, "A's undo keeps B's later work"); a.me.appearance = Appearance.block(Blocks.BIRCH_PLANKS.defaultBlockState()); }); m.run(3);
            t.run(() -> { t.check(b.closed.get(s[0]) != null && a.partners.isEmpty() && b.partners.isEmpty(), "a new form ends access"); b.ask(PaintNet.Ask.REQUEST, a); a.ask(PaintNet.Ask.ACCEPT, b); s[0] = b.open(a.me); }); m.run(2);
            t.run(() -> { t.check(b.replica.session() == s[0], "painting again"); m.settings = Match.settings(false, false); }); m.run(3);
            t.run(() -> t.check(b.closed.get(s[0]) == PaintNet.Reason.ENDED || b.closed.get(s[0]) == PaintNet.Reason.COLLABORATION_OFF, "switched off by the host " + b.closed.get(s[0])));
            t.run(() -> { m.settings = Match.settings(false, true); b.ask(PaintNet.Ask.REQUEST, a); a.ask(PaintNet.Ask.ACCEPT, b); s[0] = b.open(a.me); b.shut(); }); m.run(3);
            t.run(() -> { t.check(b.partners.isEmpty(), "one acceptance, one session"); s[0] = b.open(a.me); }); m.run(3);
            t.run(() -> { t.check(b.closed.get(s[0]) == PaintNet.Reason.NOT_ALLOWED, "has to ask again"); b.ask(PaintNet.Ask.REQUEST, a); a.ask(PaintNet.Ask.ACCEPT, b); s[0] = b.open(a.me); }); m.run(2);
            t.run(() -> PaintServer.INSTANCE.left(a.me)); m.run(3);
            t.run(() -> t.check(b.closed.get(s[0]) == PaintNet.Reason.ENDED && b.partners.isEmpty(), "owner gone, access gone"));
        }
    }

    static void formsAndReset(TestCtx t) throws Exception {
        try (Match m = new Match(t)) {
            m.phase = Phase.LOBBY; m.match = 0;
            Client a = m.join("Ada", Role.SPECTATOR, Blocks.OAK_PLANKS), b = m.join("Ben", Role.SPECTATOR, null);
            m.run(2);
            t.run(() -> { a.open(a.me); a.replica.fill(FRONT, 64, 64, RED); }); m.run(3);
            t.run(() -> { t.check(server(a) == null, "not practising"); m.practising.add(a.me.id); a.open(a.me); a.replica.fill(FRONT, 64, 64, RED); }); m.run(3); m.equal("practice");
            t.run(() -> { a.me.appearance = Appearance.block(Blocks.BIRCH_PLANKS.defaultBlockState()); a.open(a.me); a.replica.fill(FRONT, 64, 64, BLUE); }); m.run(3); m.equal("oak and birch");
            t.run(() -> { t.check(b.sees(a.me, FRONT).get(0, 0) == BLUE, "birch is separate"); a.me.appearance = Appearance.block(Blocks.OAK_PLANKS.defaultBlockState()); a.open(a.me); }); m.run(3);
            t.run(() -> { t.check(b.sees(a.me, FRONT).get(0, 0) == RED && a.replica.undoSteps() == 1, "oak came back with its history"); a.replica.step(false); }); m.run(3);
            t.run(() -> { t.check(server(a).get(FRONT).blank() && Services.paint.get(a.me.id, "block/minecraft:birch_planks").get(FRONT).get(0, 0) == BLUE, "undo works on this form only"); Services.paint.clear(a.me); }); m.run(3);
            t.run(() -> { t.check(PaintServer.INSTANCE.load()[0] == 0 && b.sees(a.me, FRONT) == null && a.sees(a.me, FRONT) == null, "practice cleared"); a.open(a.me); a.replica.fill(FRONT, 64, 64, RED); }); m.run(3);
            for (int round = 1; round <= 2; round++) {
                int k = round;
                t.run(() -> { m.match = k; m.phase = Phase.PREPARE; a.me.role = Role.HIDER; a.me.alive = true; PaintServer.INSTANCE.phase(Phase.LOBBY, Phase.PREPARE); }); m.run(3);
                t.run(() -> { t.check(Arrays.equals(PaintServer.INSTANCE.load(), new int[3]) && a.replica.get(a.me.id, a.me.appearance.formKey()) == null && a.replica.session() == 0, "clean start of round " + k); a.open(a.me); a.replica.stroke(FRONT, 64, 64, BLUE, 9, 9, 9); }); m.run(3);
                m.equal("round " + k);
                t.run(() -> { Painting f = Services.paint.freeze(a.me); PaintServer.INSTANCE.phase(Phase.HUNT, Phase.RESULTS); PaintServer.INSTANCE.reset(); PaintServer.INSTANCE.reset(); m.phase = Phase.LOBBY; PaintServer.INSTANCE.phase(Phase.RESULTS, Phase.LOBBY);
                    t.check(f.get(FRONT).get(9, 9) == BLUE, "the snapshot outlives the reset"); }); m.run(3);
                t.run(() -> t.check(Arrays.equals(PaintServer.INSTANCE.load(), new int[3]) && b.replica.get(a.me.id, a.me.appearance.formKey()) == null, "all memory released after round " + k));
            }
        }
    }

    static void overload(TestCtx t) throws Exception {
        try (Match m = new Match(t)) {
            Client a = m.join("Ada", Role.HIDER, Blocks.FURNACE), b = m.join("Ben", Role.HIDER, Blocks.FURNACE);
            m.run(2);
            // 5 seconds of a fast drag arriving at once after a lag spike
            Random r = new Random(2);
            t.run(() -> { a.open(a.me); for (int i = 0; i < 100; i++) { for (int k = 0; k < 7; k++) a.replica.stroke(FRONT, 64, 64, RED, 32, r.nextInt(64), r.nextInt(64)); a.replica.tick(); } a.replica.endGesture(); });
            m.run(25); m.equal("a lag spike loses nothing"); t.run(() -> t.check(a.closed.isEmpty(), "and is not punished"));
            // a flood
            int[] s = new int[1];
            List<Long> cost = new ArrayList<>();
            t.run(() -> {
                s[0] = b.open(b.me); int seq = 1; long t0 = PaintServer.INSTANCE.nanos();
                for (int i = 0; i < 40; i++) { List<PaintAction> l = new ArrayList<>(); for (int k = 0; k < 128; k++) l.add(new PaintAction.Draw(i, new PaintOp.Fill(9, 512, 512, 0xFF000000 | i * k))); b.send(s[0], seq, l); seq += 128; }
                cost.add((PaintServer.INSTANCE.nanos() - t0) / 1000);
            });
            m.run(5);
            t.run(() -> { t.check(b.closed.get(s[0]) == PaintNet.Reason.OVERLOAD, "flood cut off " + b.closed); t.check(PaintServer.INSTANCE.load()[2] == 0, "queue empty"); });
            t.log("5120 fills of 512x512 at once cost the server " + cost.getFirst() / 1000.0 + " ms"); t.check(cost.getFirst() < 150_000, "bounded work");
            t.run(() -> { b.open(b.me); b.replica.fill(FRONT, 64, 64, BLUE); }); m.run(20); m.equal("and painting goes on");
        }
    }

    /** Sixteen people dragging at full speed at the same time, then a newcomer. Numbers go to docs/PERFORMANCE.md. */
    static void bandwidth(TestCtx t) throws Exception {
        try (Match m = new Match(t)) {
            m.settings = Match.settings(true, false);
            List<Client> c = new ArrayList<>();
            for (int i = 0; i < 16; i++) c.add(m.join("P" + i, i < 14 ? Role.HIDER : Role.SEEKER, i % 2 == 0 ? Blocks.FURNACE : Blocks.OAK_PLANKS));
            m.run(5);
            // one painter, a typical drag: 3 new samples per tick, a few pixels apart
            t.run(() -> { c.getFirst().open(c.getFirst().me); c.forEach(x -> { x.up = x.down = x.liveBytes = 0; }); });
            for (int i = 0; i < 100; i++) { int k = i; t.run(() -> drag(c.getFirst(), k, 3)); m.run(1); }
            t.run(() -> t.log("one painter, 3 samples per tick: up " + c.getFirst().up / 100.0 + " B/tick, each viewer down " + c.get(5).down / 100.0 + " B/tick"));
            t.run(() -> { for (Client x : c) { x.open(x.me); x.replica.endGesture(); } }); m.run(3);
            long[] n0 = new long[1];
            t.run(() -> { c.forEach(x -> { x.up = x.down = x.downMax = 0; }); n0[0] = PaintServer.INSTANCE.nanos(); });
            for (int i = 0; i < 200; i++) {
                int k = i;
                t.run(() -> { for (Client x : c) { drag(x, k, 7); if (k % 40 == 39) x.replica.endGesture(); } });
                m.run(1);
            }
            m.run(5); m.equal("sixteen painters");
            t.run(() -> t.log("16 painters, 7 samples per tick: up " + c.getFirst().up / 200.0 + " B/tick each, down " + c.get(5).down / 200.0 + " B/tick each, largest packet " + c.get(5).downMax + ", server " + (PaintServer.INSTANCE.nanos() - n0[0]) / 205_000 + " us/tick"));
            // everybody ends with six well filled faces of a photo-like picture
            Random r = new Random(3);
            t.run(() -> { for (Client x : c) for (int f = 0; f < 6; f++) { int[] px = new int[4096]; for (int i = 0; i < 4096; i++) { int v = 90 + (int) (40 * Math.sin(i % 64 / 5.0 + f)) + r.nextInt(12); px[i] = 0xFF000000 | v << 16 | v - 20 << 8 | v - 40; } x.replica.paste(100 + f, 64, 64, 0, 0, 64, 64, px); } });
            m.run(40); m.equal("textured blocks");
            t.run(() -> n0[0] = PaintServer.INSTANCE.nanos());
            Client late = m.join("Lea", Role.SPECTATOR, null);
            int[] ticks = new int[1]; m.run(1);
            while (t.get(() -> { try { late.same(""); return false; } catch (AssertionError e) { return true; } }) && ticks[0]++ < 200) m.run(1);
            t.run(() -> t.log("joining 16 painted players: " + late.down / 1024 + " KiB in " + ticks[0] + " ticks, largest packet " + late.downMax + ", server " + (PaintServer.INSTANCE.nanos() - n0[0]) / 1_000_000.0 + " ms on its main thread in all"));
            t.check(ticks[0] < 200, "joiner complete");
        }
    }
    private static void drag(Client c, int tick, int samples) {
        for (int k = 0; k < samples; k++) { double q = (tick * samples + k) / (samples * 5.0) + c.me.name.hashCode() % 7; c.replica.stroke(FRONT, 64, 64, RED ^ c.me.name.hashCode() & 0xFFFFFF, 4, (int) (32 + 28 * Math.sin(q)), (int) (32 + 28 * Math.cos(q * 1.3))); }
    }
}
