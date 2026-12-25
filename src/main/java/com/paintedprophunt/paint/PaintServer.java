package com.paintedprophunt.paint;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.Elimination;
import com.paintedprophunt.api.GameListener;
import com.paintedprophunt.api.GameService;
import com.paintedprophunt.api.Net;
import com.paintedprophunt.api.PaintService;
import com.paintedprophunt.api.Participant;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;
import com.paintedprophunt.core.paint.Canvas;
import com.paintedprophunt.core.paint.PaintAction;
import com.paintedprophunt.core.paint.PaintCodec;
import com.paintedprophunt.core.paint.PaintLedger;
import com.paintedprophunt.core.paint.PaintOp;
import com.paintedprophunt.core.paint.PaintReplica;
import com.paintedprophunt.core.paint.Painting;
import com.paintedprophunt.paint.PaintNet.Reason;
import com.paintedprophunt.paint.PaintNet.Relation;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.Util;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Authoritative paint. An editor opens a numbered session on one painting (own form, or a partner's after they accepted) and sends actions in
 * order; accepted ops raise the painting's revision and go to everybody in the session once per tick. Server thread only.
 */
public final class PaintServer implements PaintService, GameListener {
    public static final PaintServer INSTANCE = new PaintServer();
    private PaintServer() {}

    /** Work per painter and tick in pixels, with a burst reserve. A 32 pixel brush crossing a face eight times per tick stays below it. */
    private static final int WORK_PER_TICK = 131_072, WORK_RESERVE = 2 * WORK_PER_TICK;
    /** Queue limits per painter. Honest clients keep at most 400 actions or 200 kB unanswered. */
    private static final int MAX_QUEUE = 2048, MAX_QUEUE_BYTES = 1 << 20;
    /** All forms of one participant together. A full block is 6 * 4096 pixels. */
    private static final long MAX_PLAYER_PIXELS = 8L << 20;
    private static final int MAX_FORMS = 256, MAX_BODY_FACES = 160;
    /** All histories of one artist together. */
    private static final long MAX_HISTORY = 16L << 20;
    private static final int PACKET = 16_000, COPY_PER_TICK = 64 * 4096, RESYNC_COOLDOWN = 20, REQUEST_TICKS = 600, ASK_AGAIN_TICKS = 200, MAX_REQUESTS = 8;

    /** One painting. */
    private static final class Work {
        final int handle; final UUID player; final String form; final PaintLedger ledger = new PaintLedger();
        /** Accepted this tick, not sent yet. */
        final List<PaintOp> fresh = new ArrayList<>();
        boolean announced;
        Work(int handle, UUID player, String form) { this.handle = handle; this.player = player; this.form = form; }
    }
    private static final class Session {
        final int id; final UUID target; final String form;
        int seq, gesture, surface;
        boolean answer = true;
        Reason refused = Reason.NONE;
        Session(int id, UUID target, String form) { this.id = id; this.target = target; this.form = form; }
    }
    /** Something received: an open, a close, or an action with its number. */
    private record Item(int session, int seq, PaintAction action, PaintNet.Open open) {}
    private static final class Stream {
        final int handle, revision; final long pixels; final PaintCodec.Tiles tiles;
        boolean started;
        Stream(int handle, Painting copy) { this.handle = handle; revision = copy.revision; pixels = copy.pixels(); tiles = new PaintCodec.Tiles(copy); }
    }
    private static final class Painter {
        final UUID id;
        Session session;
        final ArrayDeque<Item> queue = new ArrayDeque<>();
        int queueBytes, budget = WORK_RESERVE;
        final List<PaintNet.Closed> closed = new ArrayList<>();
        // snapshots on their way to this player
        final LinkedHashSet<Integer> wanted = new LinkedHashSet<>();
        final Map<Integer, Long> served = new HashMap<>();
        final Set<Integer> sending = new LinkedHashSet<>();
        ArrayDeque<Stream> streams = new ArrayDeque<>();
        CompletableFuture<List<PaintNet.Chunk>> job;
        boolean indexed;
        Painter(UUID id) { this.id = id; }
    }

    private final Map<UUID, Map<String, Work>> works = new HashMap<>();
    private final Map<Integer, Work> byHandle = new LinkedHashMap<>();
    private final Map<UUID, Painter> painters = new LinkedHashMap<>();
    private final Set<UUID> frozen = new HashSet<>();
    private int nextHandle = 1;
    private long tick, nanos;
    // collaboration: owner -> artist
    private final Map<UUID, Map<UUID, Long>> requests = new HashMap<>();
    private final Map<UUID, Map<UUID, String>> grants = new HashMap<>();
    private final Map<UUID, Map<UUID, Long>> declined = new HashMap<>();
    private final Set<UUID> partnersChanged = new HashSet<>();

    // ---- PaintService ----
    @Override public Painting get(UUID player, String form) { Work w = work(player, form); return w == null ? null : w.ledger.painting; }

    @Override public Painting freeze(Participant p) {
        closeEditors(p);
        frozen.add(p.id);
        Painting g = get(p.id, p.appearance.formKey());
        return g == null ? new Painting() : g.copy();
    }

    @Override public void closeEditors(Participant p) {
        for (Painter a : painters.values()) if (a.id.equals(p.id) || a.session != null && a.session.target.equals(p.id)) end(a, Reason.ENDED);
        endPartners(p.id);
    }

    @Override public void clear(Participant p) { clear(p.id); }

    private void clear(UUID id) {
        frozen.remove(id);
        for (Painter a : painters.values()) if (a.id.equals(id) || a.session != null && a.session.target.equals(id)) end(a, Reason.RESET);
        endPartners(id);
        Map<String, Work> gone = works.remove(id);
        if (gone == null) return;
        for (Work w : gone.values()) byHandle.remove(w.handle);
        drop(gone.values());
    }
    private void drop(Collection<Work> gone) { if (!gone.isEmpty()) broadcast(new PaintNet.Drop(gone.stream().mapToInt(w -> w.handle).toArray())); }

    private void clearAll() {
        for (Painter a : painters.values()) { end(a, Reason.RESET); a.sending.clear(); restart(a); a.wanted.clear(); a.served.clear(); }
        drop(byHandle.values());
        works.clear(); byHandle.clear(); frozen.clear();
        for (var m : List.of(requests, grants)) for (var e : m.entrySet()) { partnersChanged.add(e.getKey()); partnersChanged.addAll(((Map<UUID, ?>) e.getValue()).keySet()); }
        requests.clear(); grants.clear(); declined.clear();
    }

    /** Server gone: nothing may leak into the next world of an integrated server. */
    void forget() { works.clear(); byHandle.clear(); painters.clear(); frozen.clear(); requests.clear(); grants.clear(); declined.clear(); partnersChanged.clear(); }

    /** Paintings, open editors, queued actions. For tests and diagnostics. */
    public int[] load() { return new int[]{byHandle.size(), (int) painters.values().stream().filter(p -> p.session != null).count(), painters.values().stream().mapToInt(p -> p.queue.size()).sum()}; }

    /** Total time spent on paint since the server started, for performance reports. */
    public long nanos() { return nanos; }

    private Work work(UUID player, String form) { Map<String, Work> m = works.get(player); return m == null ? null : m.get(form); }
    private Painter painter(UUID id) { return painters.computeIfAbsent(id, Painter::new); }
    private static GameService game() { return Services.game; }

    // ---- GameListener ----
    @Override public void phase(Phase from, Phase to) { if (to == Phase.PREPARE && !from.playing() || to == Phase.LOBBY) clearAll(); else if (to == Phase.RESULTS) for (Participant p : game().all()) closeEditors(p); }
    @Override public void reset() { clearAll(); }
    @Override public void eliminated(Elimination e) { closeEditors(e.victim()); }
    @Override public void role(Participant p) { if (p.alive) frozen.remove(p.id); if (p.role != Role.HIDER) endPartners(p.id); }
    @Override public void sync(Participant p) { ServerPlayer sp = p.player(); if (sp != null) { painter(p.id).indexed = false; } }
    @Override public void left(Participant p) {
        closeEditors(p);
        painters.remove(p.id);
    }
    @Override public void removed(Participant p) { clear(p.id); painters.remove(p.id); }

    // ---- editor sessions ----
    void open(ServerPlayer sp, PaintNet.Open o) {
        if (participant(sp) == null) { Net.to(sp, new PaintNet.Closed(o.session(), Reason.NOT_ALLOWED)); return; }
        enqueue(sp, new Item(o.session(), 0, null, o), 64);
    }
    void close(ServerPlayer sp, PaintNet.Close c) { if (participant(sp) != null) enqueue(sp, new Item(c.session(), 0, null, null), 8); }

    void edit(ServerPlayer sp, PaintNet.Edit e) {
        if (participant(sp) == null) return;
        if (e.match() != game().matchId()) {
            Painter a = painter(sp.getUUID());
            if (a.session != null && a.session.id == e.session()) end(a, Reason.STALE); else tell(a, e.session(), Reason.STALE);
            return;
        }
        int seq = e.firstSeq();
        for (PaintAction a : e.actions()) enqueue(sp, new Item(e.session(), seq++, a, null), a.bytes());
    }

    private Participant participant(ServerPlayer sp) {
        if (!game().open() || !Services.maps.isGameLevel(sp.level())) return null;
        Participant p = game().get(sp.getUUID());
        return p != null && p.player() == sp ? p : null;
    }

    private static int bytes(Item i) { return i.action != null ? i.action.bytes() : i.open != null ? 64 : 8; }

    private void enqueue(ServerPlayer sp, Item i, int bytes) {
        Painter a = painter(sp.getUUID());
        if (a.queue.size() >= MAX_QUEUE || a.queueBytes + bytes > MAX_QUEUE_BYTES) {
            a.queue.clear(); a.queueBytes = 0;
            if (a.session != null) end(a, Reason.OVERLOAD);
            tell(a, i.session, Reason.OVERLOAD);
            return;
        }
        a.queue.add(i); a.queueBytes += bytes;
        pump(a);
    }

    /** Works off the queue in order while this tick's budget lasts. */
    private void pump(Painter a) {
        long t = System.nanoTime();
        work(a);
        nanos += System.nanoTime() - t;
    }
    private void work(Painter a) {
        while (!a.queue.isEmpty() && a.budget > 0) {
            Item i = a.queue.poll();
            a.queueBytes -= bytes(i);
            a.budget -= 16;
            if (i.open != null) { begin(a, i.open); continue; }
            Session s = a.session;
            if (s == null || s.id != i.session) continue; // already ended, the client was told
            if (i.action == null) { end(a, Reason.NONE); continue; }
            if (i.seq != s.seq + 1) { end(a, Reason.INVALID); continue; }
            s.seq = i.seq; s.answer = true;
            Reason r = act(a, s, i.action);
            if (r != Reason.NONE) s.refused = r;
        }
    }

    private void begin(Painter a, PaintNet.Open o) {
        if (a.session != null) end(a, Reason.NONE);
        Session s = new Session(o.session(), o.target(), o.form());
        Reason r = o.match() != game().matchId() ? Reason.STALE : allowed(a.id, s);
        if (r != Reason.NONE) { tell(a, o.session(), r); return; }
        a.session = s;
    }

    /** May this artist work on that painting at all? A pause keeps the session but refuses its edits. */
    private Reason allowed(UUID artist, Session s) {
        GameService g = game();
        Participant me = g.get(artist), owner = g.get(s.target);
        if (me == null || owner == null || me.player() == null) return Reason.NOT_ALLOWED;
        if (frozen.contains(owner.id)) return Reason.FROZEN;
        if (!owner.appearance.formKey().equals(s.form)) return Reason.FORM_CHANGED;
        boolean pause = g.paused();
        if (me == owner) return pause || g.mayPaint(me) ? Reason.NONE : Reason.NOT_ALLOWED;
        if (!g.settings().collaboration()) return Reason.COLLABORATION_OFF;
        if (!s.form.equals(grants.getOrDefault(owner.id, Map.of()).get(artist))) return Reason.NOT_ALLOWED;
        return pause || g.mayHide(me) && g.mayHide(owner) ? Reason.NONE : Reason.NOT_ALLOWED;
    }

    private void end(Painter a, Reason why) {
        Session s = a.session;
        if (s == null) return;
        a.session = null;
        Work w = work(s.target, s.form);
        if (w != null) w.ledger.commit(a.id);
        for (Iterator<Item> it = a.queue.iterator(); it.hasNext(); ) { Item i = it.next(); if (i.session == s.id) { it.remove(); a.queueBytes -= bytes(i); } }
        tell(a, s.id, why);
        if (!s.target.equals(a.id)) revoke(s.target, a.id); // acceptance counts for one session
    }

    private static void tell(Painter a, int session, Reason why) { if (a.closed.isEmpty() || a.closed.getLast().session() != session) a.closed.add(new PaintNet.Closed(session, why)); }

    private Reason act(Painter a, Session s, PaintAction action) {
        Reason r = allowed(a.id, s);
        if (r != Reason.NONE) return r; // ended at the end of the tick
        if (game().paused()) return Reason.PAUSED;
        Work w = work(s.target, s.form);
        switch (action) {
            case PaintAction.End e -> { if (w != null) { w.ledger.commit(a.id); trim(a.id, w); } }
            case PaintAction.Step st -> {
                if (w == null) return Reason.NONE;
                for (PaintOp op : w.ledger.undo(a.id, st.redo())) { w.fresh.add(op); a.budget -= op.cost(); }
            }
            case PaintAction.Draw d -> { return draw(a, s, w, d); }
        }
        return Reason.NONE;
    }

    private Reason draw(Painter a, Session s, Work w, PaintAction.Draw d) {
        PaintOp op = d.op();
        if (op instanceof PaintOp.Region || op.problem() != null) return Reason.INVALID;
        if (op instanceof PaintOp.Paste && !game().settings().copyPaste()) return Reason.PASTE_OFF;
        if (d.gesture() < s.gesture || d.gesture() == s.gesture && op.surface() != s.surface) return Reason.INVALID;
        Canvas face = w == null ? null : w.ledger.painting.get(op.surface());
        if (face != null ? face.w != op.w() || face.h != op.h() : !room(s, w, op)) return Reason.INVALID;
        if (w == null) {
            w = new Work(nextHandle++, s.target, s.form);
            works.computeIfAbsent(s.target, k -> new HashMap<>()).put(s.form, w);
            byHandle.put(w.handle, w);
        }
        if (!w.ledger.apply(a.id, d.gesture(), op)) return Reason.INVALID;
        s.gesture = d.gesture(); s.surface = op.surface();
        w.fresh.add(op);
        a.budget -= op.cost();
        return Reason.NONE;
    }

    /** The server has no models, so it cannot know a form's faces; it bounds their number and area instead. */
    private boolean room(Session s, Work w, PaintOp op) {
        Map<String, Work> all = works.getOrDefault(s.target, Map.of());
        if (w == null && all.size() >= MAX_FORMS) return false;
        Appearance.Kind kind = game().get(s.target).appearance.kind();
        int faces = w == null ? 0 : w.ledger.painting.faces().size();
        if (faces >= (kind == Appearance.Kind.HUMANOID || kind == Appearance.Kind.SEEKER ? MAX_BODY_FACES : Painting.MAX_SURFACES)) return false;
        long area = (long) op.w() * op.h();
        if (w != null && w.ledger.painting.pixels() + area > Painting.MAX_PIXELS) return false;
        for (Work o : all.values()) area += o.ledger.painting.pixels();
        return area <= MAX_PLAYER_PIXELS;
    }

    /** Keeps all histories of one artist inside the budget: other forms forget their oldest steps first. */
    private void trim(UUID artist, Work current) {
        long sum = 0;
        for (Work w : byHandle.values()) sum += w.ledger.historyBytes(artist);
        if (sum <= MAX_HISTORY) return;
        for (Work w : byHandle.values()) while (w != current && sum > MAX_HISTORY) {
            long before = w.ledger.historyBytes(artist);
            if (!w.ledger.forgetOldest(artist)) break;
            sum -= before - w.ledger.historyBytes(artist);
        }
    }

    // ---- collaboration ----
    void collaborate(ServerPlayer sp, PaintNet.Collaborate c) {
        Participant me = participant(sp), other = game().get(c.other());
        if (me == null || other == null || me == other || c.match() != game().matchId()) return;
        switch (c.ask()) {
            case REQUEST -> {
                if (!game().settings().collaboration() || !game().mayHide(me) || !game().mayHide(other) || other.player() == null || frozen.contains(other.id)) return;
                Map<UUID, Long> r = requests.computeIfAbsent(other.id, k -> new LinkedHashMap<>());
                if (r.containsKey(me.id) || r.size() >= MAX_REQUESTS || grants.getOrDefault(other.id, Map.of()).containsKey(me.id)) return;
                if (tick < declined.getOrDefault(other.id, Map.of()).getOrDefault(me.id, 0L)) return;
                r.put(me.id, tick + REQUEST_TICKS);
            }
            case ACCEPT -> {
                if (!game().mayHide(me) || !game().mayHide(other) || requests.getOrDefault(me.id, new HashMap<>()).remove(other.id) == null) return;
                grants.computeIfAbsent(me.id, k -> new HashMap<>()).put(other.id, me.appearance.formKey());
            }
            case DECLINE -> {
                if (requests.getOrDefault(me.id, new HashMap<>()).remove(other.id) == null) return;
                declined.computeIfAbsent(me.id, k -> new HashMap<>()).put(other.id, tick + ASK_AGAIN_TICKS);
            }
            case END -> {
                if (requests.getOrDefault(other.id, new HashMap<>()).remove(me.id) == null) { revoke(me.id, other.id); revoke(other.id, me.id); }
            }
        }
        partnersChanged.add(me.id); partnersChanged.add(other.id);
    }

    private void revoke(UUID owner, UUID artist) {
        Map<UUID, String> g = grants.get(owner);
        if (g == null || g.remove(artist) == null) return;
        if (g.isEmpty()) grants.remove(owner);
        partnersChanged.add(owner); partnersChanged.add(artist);
        Painter a = painters.get(artist);
        if (a != null && a.session != null && a.session.target.equals(owner)) end(a, Reason.ENDED);
    }

    /** Ends every request and permission this player takes part in. */
    private void endPartners(UUID id) {
        Map<UUID, Long> in = requests.remove(id);
        if (in != null) { partnersChanged.add(id); partnersChanged.addAll(in.keySet()); }
        requests.forEach((owner, r) -> { if (r.remove(id) != null) { partnersChanged.add(owner); partnersChanged.add(id); } });
        for (UUID artist : new ArrayList<>(grants.getOrDefault(id, Map.of()).keySet())) revoke(id, artist);
        for (UUID owner : new ArrayList<>(grants.keySet())) revoke(owner, id);
    }

    private void checkPartners() {
        GameService g = game();
        if (!requests.isEmpty()) {
            for (var e : requests.entrySet()) for (var it = e.getValue().entrySet().iterator(); it.hasNext(); ) {
                var r = it.next();
                if (tick < r.getValue() && g.settings().collaboration() && (g.paused() || hiding(e.getKey()) && hiding(r.getKey()))) continue;
                it.remove(); partnersChanged.add(e.getKey()); partnersChanged.add(r.getKey());
            }
            requests.values().removeIf(Map::isEmpty);
        }
        if (!grants.isEmpty()) for (UUID owner : new ArrayList<>(grants.keySet())) for (var e : new ArrayList<>(grants.getOrDefault(owner, Map.of()).entrySet())) {
            Participant o = g.get(owner);
            if (o == null || !g.settings().collaboration() || !o.appearance.formKey().equals(e.getValue()) || !g.paused() && !(hiding(owner) && hiding(e.getKey()))) revoke(owner, e.getKey());
        }
        for (UUID id : partnersChanged) {
            Participant p = g.get(id);
            if (p == null || p.player() == null) continue;
            List<PaintNet.Partner> l = new ArrayList<>();
            requests.getOrDefault(id, Map.of()).keySet().forEach(x -> l.add(new PaintNet.Partner(x, Relation.INCOMING)));
            grants.getOrDefault(id, Map.of()).keySet().forEach(x -> l.add(new PaintNet.Partner(x, Relation.GUEST)));
            requests.forEach((o, r) -> { if (r.containsKey(id)) l.add(new PaintNet.Partner(o, Relation.OUTGOING)); });
            grants.forEach((o, r) -> { if (r.containsKey(id)) l.add(new PaintNet.Partner(o, Relation.MAY_PAINT)); });
            Net.to(p.player(), new PaintNet.Partners(l));
        }
        partnersChanged.clear();
    }
    private boolean hiding(UUID id) { Participant p = game().get(id); return p != null && p.player() != null && game().mayHide(p); }

    // ---- every tick ----
    void serverTick() {
        if (!game().open()) {
            if (!painters.isEmpty() || !byHandle.isEmpty()) forget();
            return;
        }
        tick++;
        for (Painter a : painters.values()) {
            a.budget = Math.min(WORK_RESERVE, a.budget + WORK_PER_TICK);
            pump(a);
        }
        long t = System.nanoTime();
        checkPartners();
        for (Painter a : painters.values()) if (a.session != null) { Reason r = allowed(a.id, a.session); if (r != Reason.NONE) end(a, r); }
        for (Participant p : game().all()) if (p.player() != null) { Painter a = painter(p.id); if (!a.indexed) { a.indexed = true; index(p); } }
        flush();
        for (Painter a : painters.values()) answer(a);
        stream();
        nanos += System.nanoTime() - t;
    }

    private void broadcast(CustomPacketPayload payload) { for (Participant p : game().all()) { ServerPlayer sp = p.player(); if (sp != null) Net.to(sp, payload); } }

    /** One shared packet per tick for everybody, split when large. */
    private void flush() {
        FriendlyByteBuf b = null;
        for (Work w : byHandle.values()) {
            if (w.fresh.isEmpty()) continue;
            if (b == null) b = new FriendlyByteBuf(Unpooled.buffer(256));
            int first = w.ledger.painting.revision - w.fresh.size() + 1, i = 0;
            while (i < w.fresh.size()) {
                ByteBuf ops = Unpooled.buffer(256);
                int from = i;
                while (i < w.fresh.size() && ops.readableBytes() < PACKET) PaintCodec.writeOp(ops, w.fresh.get(i++));
                if (b.readableBytes() + ops.readableBytes() > PACKET && b.isReadable()) { send(b); b.clear(); }
                b.writeVarInt(w.handle << 1 | (w.announced ? 0 : 1));
                if (!w.announced) { b.writeUUID(w.player); b.writeUtf(w.form, PaintNet.MAX_FORM); w.announced = true; }
                b.writeVarInt(first + from); b.writeVarInt(i - from); b.writeBytes(ops);
            }
            w.fresh.clear();
        }
        if (b != null && b.isReadable()) send(b);
    }
    private void send(FriendlyByteBuf b) { byte[] d = new byte[b.readableBytes()]; b.readBytes(d); broadcast(new PaintNet.Live(d)); }

    /** After the ops, so a client that drops its guesses already has the real pixels. */
    private void answer(Painter a) {
        Participant p = game().get(a.id);
        ServerPlayer sp = p == null ? null : p.player();
        if (sp == null) return;
        for (PaintNet.Closed c : a.closed) Net.to(sp, c);
        a.closed.clear();
        Session s = a.session;
        if (s == null || !s.answer) return;
        s.answer = false;
        Work w = work(s.target, s.form);
        Net.to(sp, new PaintNet.Ack(s.id, s.seq, w == null ? 0 : w.ledger.undoSteps(a.id), w == null ? 0 : w.ledger.redoSteps(a.id), s.refused));
        s.refused = Reason.NONE;
    }

    // ---- snapshots ----
    /** Own paintings first, then what others wear now, then the rest. */
    private void index(Participant viewer) {
        List<PaintReplica.Def> defs = new ArrayList<>();
        for (int pass = 0; pass < 3; pass++) for (Work w : byHandle.values()) {
            Participant o = game().get(w.player);
            int rank = w.player.equals(viewer.id) ? 0 : o != null && o.appearance.formKey().equals(w.form) ? 1 : 2;
            // the ops of this tick go out after the index, so it names the revision before them
            int revision = w.ledger.painting.revision - w.fresh.size();
            if (rank == pass && revision > 0) defs.add(new PaintReplica.Def(w.handle, w.player, w.form, revision));
        }
        Net.to(viewer.player(), new PaintNet.Index(defs));
    }

    void resync(ServerPlayer sp, PaintNet.Resync r) {
        if (participant(sp) == null || r.handles().length > 256) return;
        Painter a = painter(sp.getUUID());
        List<Integer> unknown = new ArrayList<>();
        for (int h : r.handles()) if (!byHandle.containsKey(h)) unknown.add(h); else { if (a.sending.contains(h)) restart(a); a.wanted.add(h); }
        if (!unknown.isEmpty()) Net.to(sp, new PaintNet.Drop(unknown.stream().mapToInt(i -> i).toArray()));
    }

    /** Compressing runs on the worker pool from private copies; the server thread only copies pixels and sends finished parts, about PACKET bytes per viewer and tick. */
    private void stream() {
        for (Painter a : painters.values()) {
            if (a.job == null && a.wanted.isEmpty()) continue;
            Participant p = game().get(a.id);
            ServerPlayer sp = p == null ? null : p.player();
            if (sp == null) continue;
            if (a.job != null) {
                if (!a.job.isDone()) continue;
                List<PaintNet.Chunk> done = a.job.isCompletedExceptionally() ? List.of() : a.job.join();
                if (done.isEmpty()) restart(a);
                a.job = null;
                for (PaintNet.Chunk c : done) {
                    if (byHandle.containsKey(c.handle())) Net.to(sp, c);
                    if (c.last()) { a.sending.remove(c.handle()); a.served.put(c.handle(), tick); }
                }
            }
            collect(a);
            if (a.streams.isEmpty()) continue;
            ArrayDeque<Stream> work = a.streams;
            a.job = CompletableFuture.supplyAsync(() -> compress(work), Util.backgroundExecutor());
        }
    }

    /** Copies the next wanted paintings; edits go on while the parts travel. */
    private void collect(Painter a) {
        long pixels = 0;
        for (Stream s : a.streams) pixels += s.pixels;
        for (Iterator<Integer> it = a.wanted.iterator(); it.hasNext() && pixels < COPY_PER_TICK; ) {
            int h = it.next();
            Work w = byHandle.get(h);
            if (w == null) { it.remove(); continue; } // the drop was already sent
            Long before = a.served.get(h);
            if (before != null && tick - before < RESYNC_COOLDOWN) continue;
            it.remove();
            Stream s = new Stream(h, w.ledger.painting.copy());
            pixels += s.pixels;
            a.streams.add(s); a.sending.add(h);
        }
    }

    /** Throws away what is under way and starts those paintings again. */
    private static void restart(Painter a) {
        a.job = null; a.streams = new ArrayDeque<>();
        a.wanted.addAll(a.sending); a.sending.clear();
    }

    /** Worker thread. The queue belongs to this job until it is finished. */
    private static List<PaintNet.Chunk> compress(ArrayDeque<Stream> queue) {
        List<PaintNet.Chunk> out = new ArrayList<>();
        ByteBuf b = Unpooled.buffer(1024);
        int sent = 0;
        while (sent < PACKET && !queue.isEmpty()) {
            Stream s = queue.peek();
            b.clear();
            while (!s.tiles.done() && b.readableBytes() < PACKET - sent) s.tiles.next(b);
            byte[] d = new byte[b.readableBytes()];
            b.readBytes(d);
            sent += d.length + 16;
            out.add(new PaintNet.Chunk(s.handle, s.revision, !s.started, s.tiles.done(), d));
            s.started = true;
            if (s.tiles.done()) queue.poll();
        }
        return out;
    }
}
