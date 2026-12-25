package com.paintedprophunt.paint;

import com.paintedprophunt.core.paint.*;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import java.util.*;

/** Prediction and reconciliation against a miniature server with latency, refusals and lost updates. */
public final class PaintReplicaTest {
    static final UUID OWNER = new UUID(9, 9);
    static final String FORM = "block/minecraft:furnace";
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    static final class Client implements PaintReplica.Out {
        final UUID id; final Server server; final PaintReplica replica = new PaintReplica(this);
        final TreeMap<Long, List<Runnable>> toServer = new TreeMap<>(), toMe = new TreeMap<>();
        /** What a renderer would hold if it uploaded only the reported rectangles. */
        final Map<Integer, Canvas> texture = new HashMap<>();
        final int lag; long now; boolean loseNext; int resyncs, maxPacket, packets, dirtyCalls;
        Client(UUID id, Server s, int lag) { this.id = id; server = s; this.lag = lag; s.clients.add(this); }
        void up(Runnable r) { toServer.computeIfAbsent(now + lag, k -> new ArrayList<>()).add(r); }
        void down(Runnable r) { toMe.computeIfAbsent(now + lag, k -> new ArrayList<>()).add(r); }
        @Override public void dirty(UUID p, String f, int s, Rect r) {
            dirtyCalls++;
            Painting g = replica.get(p, f); Canvas c = g == null ? null : g.get(s);
            if (c == null) { texture.remove(s); return; }
            Canvas t = texture.get(s); if (t == null || t.w != c.w || t.h != c.h) texture.put(s, t = new Canvas(c.w, c.h));
            for (int y = r.y(); y < r.y() + r.h(); y++) for (int x = r.x(); x < r.x() + r.w(); x++) t.set(x, y, c.get(x, y));
        }
        @Override public void resync(int[] h) { resyncs++; up(() -> server.snapshot(this)); }
        @Override public void send(int session, int first, List<PaintAction> a) {
            ByteBuf b = Unpooled.buffer(); for (PaintAction x : a) PaintAction.write(b, x);
            maxPacket = Math.max(maxPacket, b.readableBytes()); packets++;
            List<PaintAction> copy = new ArrayList<>(); while (b.isReadable()) copy.add(PaintAction.read(b));
            up(() -> server.edit(this, session, first, copy));
        }
        void run(TreeMap<Long, List<Runnable>> q) { while (!q.isEmpty() && q.firstKey() <= now) q.pollFirstEntry().getValue().forEach(Runnable::run); }
    }

    static final class Server {
        final List<Client> clients = new ArrayList<>(); final PaintLedger ledger = new PaintLedger(); final Random r = new Random(77);
        final List<PaintOp> tick = new ArrayList<>(); final List<Runnable> acks = new ArrayList<>(); int refuse, first = 1; boolean refuseAll;
        void edit(Client c, int session, int firstSeq, List<PaintAction> actions) {
            for (PaintAction a : actions) switch (a) {
                case PaintAction.Draw d -> { if (!refuseAll && r.nextInt(100) >= refuse && ledger.apply(c.id, d.gesture(), d.op())) tick.add(d.op()); }
                case PaintAction.End e -> ledger.commit(c.id);
                case PaintAction.Step s -> tick.addAll(ledger.undo(c.id, s.redo()));
            }
            int seq = firstSeq + actions.size() - 1;
            acks.add(() -> { int u = ledger.undoSteps(c.id), re = ledger.redoSteps(c.id); c.down(() -> c.replica.ack(session, seq, u, re)); });
        }
        void snapshot(Client c) {
            Painting p = ledger.painting.copy();
            PaintCodec.Tiles t = new PaintCodec.Tiles(p);
            boolean start = true;
            int delay = 0;
            do {
                ByteBuf b = Unpooled.buffer(); if (!t.done()) t.next(b);
                boolean f = start, l = t.done(); start = false;
                c.toMe.computeIfAbsent(c.now + c.lag + delay++ / 2, k -> new ArrayList<>()).add(() -> c.replica.snapshot(1, p.revision, f, l, b));
            } while (!t.done());
        }
        void flush() {
            if (!tick.isEmpty()) {
                List<PaintOp> ops = new ArrayList<>(tick); int f = first; first += ops.size(); tick.clear();
                for (Client c : clients) { if (c.loseNext) { c.loseNext = false; continue; } c.down(() -> c.replica.live(1, OWNER, FORM, f, ops)); }
            }
            acks.forEach(Runnable::run); acks.clear();
        }
    }

    static void tick(Server s) { for (Client c : s.clients) { c.replica.tick(); c.now++; c.run(c.toServer); } s.flush(); for (Client c : s.clients) c.run(c.toMe); }

    static void same(Server s, Client c, String what) {
        Painting p = c.replica.get(OWNER, FORM);
        Map<Integer, Canvas> have = p == null ? Map.of() : p.faces();
        check(have.equals(s.ledger.painting.faces()), what + ": pixels differ");
        have.forEach((k, v) -> check(v.blank() && c.texture.get(k) == null || v.equals(c.texture.get(k)), what + ": reported rectangles missed a change"));
        check(c.replica.pendingActions() == 0, what + ": queue empty");
    }

    public static void main(String[] a) {
        immediate(); fuzz(0, false, 0); fuzz(0, false, 25); fuzz(3, true, 0); fuzz(6, true, 15); refused(); fastDrag(); bigPaste(); undoCounters(); dropped();
    }

    static void immediate() {
        Server s = new Server(); Client c = new Client(OWNER, s, 5);
        c.replica.open(OWNER, FORM);
        check(c.replica.stroke(1, 64, 64, -1, 3, 10, 10), "drawn");
        check(c.replica.stroke(1, 64, 64, -1, 3, 30, 10) && !c.replica.stroke(2, 64, 64, -1, 3, 5, 5), "a drag stays on its face");
        check(c.replica.get(OWNER, FORM).get(1).get(20, 10) == -1, "shown before any answer");
        Canvas object = c.replica.get(OWNER, FORM).get(1);
        for (int i = 0; i < 30; i++) tick(s);
        c.replica.endGesture(); for (int i = 0; i < 30; i++) tick(s);
        same(s, c, "after the answer"); check(c.replica.get(OWNER, FORM).get(1) == object, "same canvas object");
        check(c.dirtyCalls == 2, "confirmation of a correct guess redraws nothing: " + c.dirtyCalls);
    }

    static void fuzz(int lag, boolean lossy, int refuse) {
        for (int seed = 0; seed < 25; seed++) {
            Random r = new Random(seed * 31L + lag);
            Server s = new Server(); s.refuse = refuse;
            Client[] cs = {new Client(new UUID(1, 0), s, lag), new Client(new UUID(2, 0), s, lag * 2), new Client(new UUID(3, 0), s, lag)};
            for (int i = 0; i < 2; i++) cs[i].replica.open(OWNER, FORM);
            for (int t = 0; t < 250; t++) {
                for (int i = 0; i < 2; i++) {
                    PaintReplica p = cs[i].replica;
                    if (p.session() == 0) p.open(OWNER, FORM);
                    int f = 1 + r.nextInt(3), w = 40 + f * 30, h = 64, col = r.nextInt(4) == 0 ? 0 : 0xFF000000 | r.nextInt(1 << 24);
                    switch (r.nextInt(12)) {
                        case 0 -> p.fill(f, w, h, col);
                        case 1 -> p.step(false);
                        case 2 -> p.step(true);
                        case 3 -> p.endGesture();
                        case 4 -> { int[] px = new int[100 * 30]; for (int k = 0; k < px.length; k++) px[k] = r.nextInt(3) == 0 ? 0 : 0xFF000000 | r.nextInt(99); p.paste(f, w, h, r.nextInt(150) - 50, r.nextInt(80) - 20, 100, 30, px); }
                        case 5 -> { if (r.nextInt(8) == 0) { p.close(); } }
                        default -> { int n = 1 + r.nextInt(3); for (int k = 0; k < n; k++) p.stroke(f, w, h, col, 1 + r.nextInt(20), r.nextInt(w), r.nextInt(h)); }
                    }
                }
                if (lossy && r.nextInt(40) == 0) cs[r.nextInt(3)].loseNext = true;
                tick(s);
            }
            for (int i = 0; i < 2; i++) { if (cs[i].replica.session() == 0) cs[i].replica.open(OWNER, FORM); cs[i].replica.endGesture(); }
            for (Client c : cs) c.loseNext = false;
            for (int t = 0; t < 40; t++) tick(s);
            cs[0].replica.fill(9, 8, 8, -1); // a lost last packet shows up with the next one
            s.refuse = 0; for (int t = 0; t < 400; t++) tick(s);
            for (Client c : cs) same(s, c, "seed " + seed + " lag " + lag);
            if (!lossy) for (Client c : cs) check(c.resyncs == 0, "no needless resync");
        }
    }

    static void refused() {
        Server s = new Server(); Client c = new Client(OWNER, s, 2); s.refuseAll = true;
        c.replica.open(OWNER, FORM); c.replica.stroke(1, 64, 64, -1, 3, 10, 10);
        check(c.replica.get(OWNER, FORM) != null, "guess shown");
        for (int i = 0; i < 20; i++) tick(s);
        check(c.replica.get(OWNER, FORM) == null && c.texture.isEmpty(), "guess taken back completely");
        s.refuseAll = false; c.replica.stroke(1, 64, 64, -1, 3, 10, 10); c.replica.stroke(1, 64, 64, -1, 3, 20, 10);
        int session = c.replica.session();
        c.replica.closed(session);
        check(c.replica.get(OWNER, FORM) == null && c.replica.session() == 0 && !c.replica.stroke(1, 64, 64, -1, 1, 5, 5), "a session ended by the server takes its guesses along");
    }

    /** 144 frames per second with an 1000 Hz mouse for ten seconds. */
    static void fastDrag() {
        Server s = new Server(); Client c = new Client(OWNER, s, 4), viewer = new Client(new UUID(5, 5), s, 1);
        c.replica.open(OWNER, FORM);
        Canvas expect = new Canvas(64, 64); int[] last = null; int most = 0;
        for (int t = 0; t < 200; t++) {
            for (int k = 0; k < 50; k++) { double q = (t * 50 + k) / 90.0; int[] p = {(int) (32 + 30 * Math.sin(q)), (int) (32 + 30 * Math.sin(q * 1.7))}; c.replica.stroke(1, 64, 64, 0xFF000000 | t / 10, 5, p); new PaintOp.Stroke(1, 64, 64, 0xFF000000 | t / 10, 5, last == null ? p : new int[]{last[0], last[1], p[0], p[1]}).apply(expect); last = p; }
            check(c.replica.get(OWNER, FORM).get(1).equals(expect), "every sample visible at once");
            tick(s); most = Math.max(most, c.replica.pendingActions());
        }
        c.replica.endGesture(); for (int i = 0; i < 20; i++) tick(s);
        same(s, c, "fast drag"); same(s, viewer, "fast drag seen by others");
        check(s.ledger.undoSteps(OWNER) == 1 && c.packets <= 201, "one step, one packet per tick " + c.packets);
        System.out.println("1000 Hz drag: " + c.maxPacket + " bytes per tick at most, " + most + " actions in flight at 400 ms round trip");
    }

    static void bigPaste() {
        Random r = new Random(2);
        Server s = new Server(); Client c = new Client(OWNER, s, 3), v = new Client(new UUID(5, 5), s, 3);
        c.replica.open(OWNER, FORM);
        check(c.replica.paste(1, 512, 512, 0, 0, 512, 512, PaintCoreTest.noise(r, 512 * 512)), "pasted");
        for (int i = 0; i < 100; i++) tick(s);
        same(s, c, "512x512 noise"); same(s, v, "512x512 noise, viewer");
        check(c.maxPacket <= 16000 && s.ledger.undoSteps(OWNER) == 1, "small packets " + c.maxPacket);
        Client late = new Client(new UUID(6, 6), s, 1);
        late.replica.index(List.of(new PaintReplica.Def(1, OWNER, FORM, s.ledger.painting.revision)));
        for (int i = 0; i < 60; i++) { c.replica.stroke(1, 512, 512, -1, 9, r.nextInt(512), r.nextInt(512)); tick(s); }
        c.replica.endGesture(); for (int i = 0; i < 30; i++) tick(s);
        same(s, late, "joined while somebody paints"); check(late.resyncs == 1, "one snapshot is enough: " + late.resyncs);
    }

    static void undoCounters() {
        Server s = new Server(); Client c = new Client(OWNER, s, 3);
        c.replica.open(OWNER, FORM);
        check(c.replica.undoSteps() == 0 && !c.replica.step(false), "nothing yet");
        for (int i = 0; i < 5; i++) { c.replica.stroke(1, 64, 64, 0xFF000000 | i, 3, i * 9, 10); c.replica.endGesture(); check(c.replica.undoSteps() == i + 1, "counts at once"); }
        c.replica.step(false); c.replica.step(false); check(c.replica.undoSteps() == 3 && c.replica.redoSteps() == 2, "and back");
        for (int i = 0; i < 20; i++) { tick(s); check(c.replica.undoSteps() == 3 && c.replica.redoSteps() == 2, "steady while confirmed"); }
        c.replica.stroke(1, 64, 64, -1, 3, 60, 60); check(c.replica.redoSteps() == 0 && c.replica.undoSteps() == 4, "fresh edit");
        for (int i = 0; i < 20; i++) tick(s);
        same(s, c, "undo"); check(c.replica.undoSteps() == 4, "running drag counts once");
        c.replica.close(); for (int i = 0; i < 20; i++) tick(s); c.replica.open(OWNER, FORM);
    }

    static void dropped() {
        Server s = new Server(); Client c = new Client(OWNER, s, 0);
        c.replica.open(OWNER, FORM); c.replica.fill(1, 64, 64, -1); for (int i = 0; i < 5; i++) tick(s);
        c.replica.fill(1, 64, 64, 0xFF123456);
        c.replica.drop(new int[]{1});
        check(c.replica.get(OWNER, FORM) == null && c.texture.isEmpty() && c.replica.session() == 0 && c.replica.pendingActions() == 0, "round reset");
        c.replica.live(1, null, null, 5, List.of(new PaintOp.Fill(1, 64, 64, -1)));
        check(c.replica.get(OWNER, FORM) == null, "stragglers of an old painting are ignored");
        c.replica.live(2, OWNER, FORM, 1, List.of(new PaintOp.Fill(1, 8, 8, -1)));
        check(c.replica.get(OWNER, FORM).get(1).w == 8, "new painting, new size");
    }
}
