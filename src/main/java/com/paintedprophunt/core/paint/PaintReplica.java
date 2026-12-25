package com.paintedprophunt.core.paint;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A client's copy of all paintings plus its own unconfirmed edits. Shown pixels are always "server state, then my pending ops". Only faces
 * with pending ops keep a second canvas with the pure server state. Canvas objects handed out stay the same while a face exists.
 * Knows nothing about Minecraft, so tests and simulated clients run the same code. Single threaded.
 */
public final class PaintReplica {
    public interface Out {
        /** Shown pixels changed. */
        void dirty(UUID player, String form, int surface, Rect r);
        void resync(int[] handles);
        void send(int session, int firstSeq, List<PaintAction> actions);
    }
    public record Def(int handle, UUID player, String form, int revision) {}
    private record Key(UUID player, String form) {}

    /** Unacknowledged edits in flight. Below the server's queue limit, so an honest client is never cut off; the rest waits here, already visible. */
    static final int WINDOW_ACTIONS = 400, WINDOW_BYTES = 200_000, PACKET_ACTIONS = 128, PACKET_BYTES = 14_000;
    private static final int MAX_BUFFER = 8192, RETRY_TICKS = 100;

    private static final class Mirror {
        final Key key;
        int handle, revision, waited;
        final Painting shown = new Painting();
        /** Server pixels of faces with pending ops. */
        final Map<Integer, Canvas> pure = new HashMap<>();
        /** Faces that exist only as a prediction so far. */
        final Set<Integer> guessed = new HashSet<>();
        /** Waiting for a snapshot; live ops are kept until it is complete. */
        boolean waiting;
        Painting incoming;
        int incomingRevision;
        final ArrayDeque<Late> late = new ArrayDeque<>();
        Mirror(Key k) { key = k; }
    }
    private record Late(int revision, PaintOp op) {}

    /** One local action. While it is the unsent tail of a drag its points still grow. */
    private static final class Pending {
        final int session, seq; final Mirror mirror; PaintAction action;
        Pending(int session, int seq, Mirror m, PaintAction a) { this.session = session; this.seq = seq; mirror = m; action = a; }
        PaintOp op() { return action instanceof PaintAction.Draw d ? d.op() : null; }
    }

    private final Out out;
    private final Map<Key, Mirror> mirrors = new LinkedHashMap<>();
    private final Map<Integer, Mirror> handles = new HashMap<>();
    private final ArrayDeque<Pending> pending = new ArrayDeque<>();
    private int session, seq, sentSeq, acked, gesture, startedGesture, gestureSurface, ackedGesture;
    private boolean drawing;
    /** Last point and brush of the running drag. */
    private int[] lastPoint;
    private int lastArgb, lastSize;
    private Mirror target;
    private int undoSteps, redoSteps;
    /** Highest answered action per session that still has something in pending. */
    private final Map<Integer, Integer> ackedUpTo = new HashMap<>();

    public PaintReplica(Out out) { this.out = out; }

    public Painting get(UUID player, String form) { Mirror m = mirrors.get(new Key(player, form)); return m == null || m.shown.faces().isEmpty() ? null : m.shown; }
    public int revision(UUID player, String form) { Mirror m = mirrors.get(new Key(player, form)); return m == null ? 0 : m.revision; }
    public int pendingActions() { return pending.size(); }
    public int session() { return target == null ? 0 : session; }

    private Mirror mirror(UUID player, String form) { return mirrors.computeIfAbsent(new Key(player, form), Mirror::new); }

    // ---- editing ----
    /** Starts an editor session and returns its number. The caller tells the server. */
    public int open(UUID player, String form) {
        target = mirror(player, form);
        seq = sentSeq = acked = gesture = startedGesture = ackedGesture = undoSteps = redoSteps = 0; drawing = false; lastPoint = null;
        return ++session;
    }
    /** Sends what is left, without window limits, and stops editing. */
    public void close() {
        if (target == null) return;
        endGesture();
        send(true);
        target = null;
    }

    /**
     * Continues the current drag, or starts one. Points are paint pixels in x, y pairs, any distance apart. A drag stays on its first face:
     * other faces are refused until endGesture. argb 0 erases.
     */
    public boolean stroke(int surface, int w, int h, int argb, int size, int... points) {
        if (target == null || points.length < 2 || (points.length & 1) != 0 || !begin(surface)) return false;
        int[] p = points.clone();
        for (int i = 0; i < p.length; i++) p[i] = Math.max(-PaintOp.MARGIN, Math.min(((i & 1) == 0 ? w : h) + PaintOp.MARGIN - 1, p[i]));
        boolean joined = lastPoint != null;
        int lx = joined ? lastPoint[0] : 0, ly = joined ? lastPoint[1] : 0;
        for (int i = 0; i < p.length; i += 2) {
            int x = p[i], y = p[i + 1];
            if (joined && x == lx && y == ly && lastArgb == argb && lastSize == size) continue;
            PaintOp.Stroke grow = tailStroke(surface, w, h, argb, size);
            PaintOp.Stroke step = new PaintOp.Stroke(surface, w, h, argb, size, joined ? new int[]{lx, ly, x, y} : new int[]{x, y});
            if (step.problem() != null) return false;
            if (grow != null && joined && grow.points().length < PaintOp.MAX_POINTS * 2 && PaintOp.Stroke.steps(grow.points()) + PaintOp.Stroke.steps(step.points()) <= PaintOp.MAX_STEPS) {
                int[] q = Arrays.copyOf(grow.points(), grow.points().length + 2);
                q[q.length - 2] = x; q[q.length - 1] = y;
                if (!predict(step)) return false;
                pending.getLast().action = new PaintAction.Draw(gesture, new PaintOp.Stroke(surface, w, h, argb, size, q));
            } else if (!draw(step)) return false;
            lx = x; ly = y; joined = true;
            lastPoint = new int[]{x, y}; lastArgb = argb; lastSize = size;
        }
        return true;
    }

    private PaintOp.Stroke tailStroke(int surface, int w, int h, int argb, int size) {
        Pending t = pending.peekLast();
        return t != null && t.session == session && t.seq > sentSeq && t.action instanceof PaintAction.Draw d && d.gesture() == gesture && d.op() instanceof PaintOp.Stroke s
                && s.surface() == surface && s.w() == w && s.h() == h && s.argb() == argb && s.size() == size ? s : null;
    }

    public boolean fill(int surface, int w, int h, int argb) { return single(List.of(new PaintOp.Fill(surface, w, h, argb))); }

    /** Any size and position; clipped to the face and cut into tiles here. px holds bw * bh colours, 0 = leave alone. */
    public boolean paste(int surface, int w, int h, int x, int y, int bw, int bh, int[] px) {
        if (bw < 1 || bh < 1 || px.length != bw * bh) return false;
        int x0 = Math.max(0, x), y0 = Math.max(0, y), x1 = Math.min(w, x + bw), y1 = Math.min(h, y + bh), t = PaintOp.TILE;
        List<PaintOp> ops = new ArrayList<>();
        for (int ty = y0; ty < y1; ty += t) for (int tx = x0; tx < x1; tx += t) {
            int tw = Math.min(t, x1 - tx), th = Math.min(t, y1 - ty);
            int[] tile = new int[tw * th];
            boolean any = false;
            for (int r = 0; r < th; r++) for (int c = 0; c < tw; c++) any |= (tile[r * tw + c] = px[(ty + r - y) * bw + tx + c - x]) != 0;
            if (any) ops.add(new PaintOp.Paste(surface, w, h, tx, ty, tw, th, tile));
        }
        return single(ops);
    }

    private boolean single(List<PaintOp> ops) {
        if (target == null || ops.isEmpty()) return false;
        for (PaintOp op : ops) if (op.problem() != null) return false;
        endGesture();
        begin(ops.getFirst().surface());
        boolean ok = true;
        for (PaintOp op : ops) if (!draw(op)) { ok = false; break; }
        endGesture();
        return ok;
    }

    private boolean begin(int surface) {
        if (drawing) return surface == gestureSurface;
        drawing = true; gesture++; gestureSurface = surface; lastPoint = null;
        return true;
    }
    /** The brush leaves the face or passes behind something: the next points start a new line in the same undo step. */
    public void lift() { lastPoint = null; }
    public void endGesture() {
        if (!drawing) return;
        drawing = false; lastPoint = null;
        if (target != null && startedGesture == gesture) add(new PaintAction.End(gesture));
    }

    private boolean draw(PaintOp op) {
        if (!predict(op)) return false;
        startedGesture = gesture;
        add(new PaintAction.Draw(gesture, op));
        return true;
    }
    private void add(PaintAction a) { pending.addLast(new Pending(session, ++seq, target, a)); }

    private boolean predict(PaintOp op) {
        Mirror m = target;
        int s = op.surface();
        Canvas c = m.shown.get(s);
        if (c == null) {
            if ((c = m.shown.open(s, op.w(), op.h())) == null) return false;
            m.guessed.add(s);
            m.pure.put(s, new Canvas(op.w(), op.h()));
        } else if (c.w != op.w() || c.h != op.h()) return false;
        else if (!m.pure.containsKey(s)) m.pure.put(s, c.copy());
        dirty(m, s, op.apply(c));
        return true;
    }

    /** The result comes back from the server; the steps shown to the user change at once. */
    public boolean step(boolean redo) {
        if (target == null || steps(redo) == 0) return false;
        endGesture();
        add(new PaintAction.Step(redo));
        return true;
    }
    public int undoSteps() { return steps(false); }
    public int redoSteps() { return steps(true); }

    private int steps(boolean redo) {
        if (target == null) return 0;
        int u = undoSteps, r = redoSteps, g = ackedGesture;
        for (Pending p : pending) if (p.session == session && p.seq > acked) {
            if (p.action instanceof PaintAction.Draw d && d.gesture() != g) { g = d.gesture(); u = Math.min(u + 1, PaintLedger.MAX_ACTIONS); r = 0; }
            else if (p.action instanceof PaintAction.Step s) { if (s.redo() ? r > 0 : u > 0) { u += s.redo() ? 1 : -1; r -= s.redo() ? 1 : -1; } }
        }
        return redo ? r : u;
    }

    /** Once per client tick. */
    public void tick() {
        if (target != null) send(false);
        List<Integer> again = null;
        for (Mirror m : handles.values()) if (m.waiting && ++m.waited > RETRY_TICKS) { m.waited = 0; m.incoming = null; if (again == null) again = new ArrayList<>(); again.add(m.handle); }
        if (again != null) request(again);
    }

    private void send(boolean all) {
        if (seq == sentSeq) return;
        int flying = 0, bytes = 0;
        List<PaintAction> batch = new ArrayList<>();
        int size = 0, first = sentSeq + 1;
        for (Pending p : pending) {
            if (p.session != session) continue;
            int n = p.action.bytes();
            if (p.seq <= sentSeq) { flying++; bytes += n; continue; }
            if (!all && (flying >= WINDOW_ACTIONS || bytes + n > WINDOW_BYTES && flying > 0)) break;
            if (!batch.isEmpty() && (batch.size() >= PACKET_ACTIONS || size + n > PACKET_BYTES)) { out.send(session, first, batch); first += batch.size(); batch = new ArrayList<>(); size = 0; }
            batch.add(p.action); size += n; flying++; bytes += n;
        }
        if (!batch.isEmpty()) { out.send(session, first, batch); first += batch.size(); }
        sentSeq = first - 1;
    }

    // ---- from the server ----
    /** Accepted ops in revision order, the first of them making revision first. player and form are only needed when the handle is new. */
    public void live(int handle, UUID player, String form, int first, List<PaintOp> ops) {
        Mirror m = handles.get(handle);
        if (m == null) {
            if (player == null) return; // dropped meanwhile
            m = adopt(new Def(handle, player, form, 0));
        }
        int rev = first;
        Set<Integer> touched = new HashSet<>();
        for (PaintOp op : ops) receive(m, rev++, op, touched);
        settle(m, touched);
    }

    private void receive(Mirror m, int rev, PaintOp op, Set<Integer> touched) {
        if (!m.waiting) {
            if (rev <= m.revision) return;
            if (rev == m.revision + 1) { server(m, op); touched.add(op.surface()); m.revision = m.shown.revision = rev; return; }
            m.waiting = true; m.waited = 0; m.incoming = null;
            request(List.of(m.handle));
        }
        if (m.late.size() >= MAX_BUFFER) m.late.clear(); // the hole is noticed after the snapshot and asks for another one
        m.late.add(new Late(rev, op));
    }

    private void server(Mirror m, PaintOp op) {
        int s = op.surface();
        Canvas c = m.pure.get(s);
        if (m.guessed.remove(s) && (c.w != op.w() || c.h != op.h())) { // somebody else fixed another size first: my guess was wrong
            m.shown.faces().put(s, new Canvas(op.w(), op.h()));
            m.pure.put(s, c = new Canvas(op.w(), op.h()));
            dirty(m, s, new Rect(0, 0, c.w, c.h));
        }
        if (c == null) {
            c = m.shown.open(s, op.w(), op.h());
            if (c != null) dirty(m, s, op.apply(c));
        } else op.apply(c);
    }

    private Mirror adopt(Def d) {
        Mirror m = mirror(d.player, d.form);
        if (m.handle != 0 && m.handle != d.handle) { remove(m); m = mirror(d.player, d.form); }
        m.handle = d.handle;
        handles.put(d.handle, m);
        return m;
    }

    /** Everything that exists on the server. Drops the rest, asks for what is missing or old. */
    public void index(List<Def> defs) {
        Set<Integer> known = new HashSet<>();
        for (Def d : defs) known.add(d.handle);
        for (Mirror m : new ArrayList<>(handles.values())) if (!known.contains(m.handle)) remove(m);
        List<Integer> need = new ArrayList<>();
        for (Def d : defs) {
            Mirror m = adopt(d);
            if (m.revision >= d.revision && !m.waiting) continue;
            m.waiting = true; m.waited = 0; m.incoming = null;
            need.add(d.handle);
        }
        request(need);
    }
    private void request(List<Integer> need) {
        for (int i = 0; i < need.size(); i += 256) out.resync(need.subList(i, Math.min(need.size(), i + 256)).stream().mapToInt(v -> v).toArray());
    }

    /** One part of a snapshot, in order. */
    public void snapshot(int handle, int revision, boolean first, boolean last, io.netty.buffer.ByteBuf tiles) {
        Mirror m = handles.get(handle);
        if (m == null) return;
        if (first) { m.incoming = new Painting(); m.incomingRevision = revision; m.waiting = true; }
        if (m.incoming == null || m.incomingRevision != revision) return;
        m.waited = 0;
        PaintCodec.readTiles(tiles, m.incoming);
        if (!last) return;
        Painting in = m.incoming;
        m.incoming = null; m.waiting = false;
        Set<Integer> touched = new HashSet<>();
        if (revision >= m.revision) {
            touched.addAll(m.shown.surfaces());
            for (int s : new ArrayList<>(m.shown.surfaces())) if (in.get(s) == null && !m.guessed.contains(s)) {
                if (m.pure.containsKey(s)) { Arrays.fill(m.pure.get(s).px, 0); m.guessed.add(s); } else blank(m, s);
            }
            in.faces().forEach((s, c) -> {
                touched.add(s);
                Canvas old = m.shown.get(s);
                if (old != null && (old.w != c.w || old.h != c.h)) { m.shown.faces().remove(s); m.pure.remove(s); old = null; }
                m.guessed.remove(s);
                if (m.pure.containsKey(s)) m.pure.put(s, c);
                else if (old == null) { m.shown.faces().put(s, c); dirty(m, s, new Rect(0, 0, c.w, c.h)); }
                else dirty(m, s, copy(c, old));
            });
            m.revision = m.shown.revision = revision;
        }
        List<Late> late = new ArrayList<>(m.late);
        m.late.clear();
        for (Late l : late) receive(m, l.revision, l.op, touched);
        settle(prune());
        settle(m, touched);
    }

    /** The server has dealt with every action up to seq, accepted or not. undo and redo count the steps after that. */
    public void ack(int session, int seq, int undo, int redo) {
        if (session == this.session && target != null) {
            for (Pending p : pending) if (p.session == session && p.seq <= seq && p.action instanceof PaintAction.Draw d) ackedGesture = d.gesture();
            acked = Math.max(acked, seq); undoSteps = undo; redoSteps = redo;
        }
        ackedUpTo.merge(session, seq, Math::max);
        settle(prune());
    }
    /** The server ended a session: whatever it had not confirmed is gone. */
    public void closed(int session) {
        ackedUpTo.put(session, Integer.MAX_VALUE);
        if (session == this.session) { target = null; drawing = false; lastPoint = null; }
        settle(prune());
    }

    /** Confirmed actions leave the queue, except on paintings that still wait for the snapshot containing them. */
    private Map<Mirror, Set<Integer>> prune() {
        Map<Mirror, Set<Integer>> touched = new HashMap<>();
        for (Iterator<Pending> it = pending.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            if (p.seq > ackedUpTo.getOrDefault(p.session, 0) || p.mirror.waiting) continue;
            it.remove();
            if (p.op() != null) touched.computeIfAbsent(p.mirror, k -> new HashSet<>()).add(p.op().surface());
        }
        ackedUpTo.keySet().removeIf(s -> s != session && pending.stream().noneMatch(p -> p.session == s));
        return touched;
    }
    private void settle(Map<Mirror, Set<Integer>> touched) { touched.forEach(this::settle); }

    /** Rebuilds shown pixels of faces where the server state or my queue changed; only real differences are reported. */
    private void settle(Mirror m, Set<Integer> surfaces) {
        for (int s : surfaces) {
            Canvas pure = m.pure.get(s), shown = m.shown.get(s);
            if (pure == null || shown == null) continue;
            Canvas want = null;
            boolean mine = false;
            for (Pending p : pending) if (p.mirror == m && p.op() != null && p.op().surface() == s && p.op().w() == pure.w && p.op().h() == pure.h) {
                mine = true;
                if (want == null) want = pure.copy();
                p.op().apply(want);
            }
            Rect changed = copy(mine ? want : pure, shown);
            if (!mine) { m.pure.remove(s); if (m.guessed.remove(s)) m.shown.faces().remove(s); }
            dirty(m, s, changed);
        }
    }

    private static Rect copy(Canvas from, Canvas to) {
        Rect.Builder r = new Rect.Builder();
        for (int i = 0; i < to.px.length; i++) if (from.px[i] != to.px[i]) { to.px[i] = from.px[i]; r.add(i % to.w, i / to.w); }
        return r.build();
    }
    private void blank(Mirror m, int s) {
        Canvas c = m.shown.faces().remove(s);
        if (c != null) dirty(m, s, new Rect(0, 0, c.w, c.h));
    }
    private void dirty(Mirror m, int s, Rect r) { if (r != null) out.dirty(m.key.player, m.key.form, s, r); }

    public void drop(int[] gone) { for (int h : gone) { Mirror m = handles.get(h); if (m != null) remove(m); } }

    private void remove(Mirror m) {
        handles.remove(m.handle);
        mirrors.remove(m.key);
        pending.removeIf(p -> p.mirror == m);
        for (int s : new ArrayList<>(m.shown.surfaces())) blank(m, s);
        if (target == m) { target = null; drawing = false; lastPoint = null; }
    }

    /** Leaving the server or the session. */
    public void clear() {
        for (Mirror m : new ArrayList<>(mirrors.values())) remove(m);
        mirrors.clear(); handles.clear(); pending.clear(); ackedUpTo.clear(); target = null; drawing = false; lastPoint = null;
    }
}
