package com.paintedprophunt.view;

import com.paintedprophunt.api.*;
import com.paintedprophunt.core.Phase;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Accounts for time in view. Clients measure, because only they know the picture; the server decides whether a report can be true: right match
 * and phase, a living seeker, time that has really passed, and for every hider a sight line that a camera behind this seeker could have.
 */
public final class ViewServer implements ViewService, GameListener {
    public static final ViewServer INSTANCE = new ViewServer();
    /** Longest boom of the gameplay camera with its lift (camera.Rig) plus movement since the report was made. */
    static final double CAMERA = 14;
    static final double RANGE = 256;
    /** Cosine of the widest half diagonal: field of view 110 on a 32:9 window is 79 degrees, plus rounding. */
    private static final double CONE = Math.cos(Math.toRadians(82));
    private static final int BURST = 120;
    /** How far a mesh may stay behind its collision boxes before honest reports are doubted. */
    private static final double MESH_SLACK = .2;

    private static final class Line { int seq = -1; double tokens = BURST; long tick; }

    private final ViewLedger<UUID> ledger = new ViewLedger<>();
    private final Map<UUID, Line> lines = new HashMap<>();
    private final Solids solids = new Solids();
    private final Rays rays = new Rays(solids);
    /** Reports that broke a rule, for tests and curious operators. */
    public long refused, doubted;

    private ViewServer() {}

    private static long now() { return Services.game.huntTicks() * ViewLedger.UNIT; }

    @Override public double viewTicks(UUID hider) {
        long now = now();
        Participant p = Services.game.get(hider);
        double t = ledger.units(hider, now) / (double) ViewLedger.UNIT;
        return Math.min(t, p != null && p.survivedTicks >= 0 ? p.survivedTicks : Services.game.huntTicks());
    }

    void accept(ServerPlayer sp, ViewNet.Report r) {
        GameService g = Services.game;
        if (!g.open() || g.phase() != Phase.HUNT || r.match() != g.matchId()) return; // simply late
        Participant me = g.of(sp);
        if (me == null || !me.livingSeeker() || me.player() != sp || !Services.maps.isGameLevel(sp.level())) return;
        Line l = lines.computeIfAbsent(me.id, k -> new Line());
        long tick = sp.server.getTickCount();
        l.tokens = Math.min(BURST, l.tokens + (tick - l.tick)); l.tick = tick;
        if (r.seq() <= l.seq || l.tokens < 1) { refused++; return; }
        l.seq = r.seq(); l.tokens--;
        List<ViewLedger.Seen<UUID>> seen = new ArrayList<>(r.seen().size());
        for (SightLog.Entry e : r.seen()) {
            Participant h = g.get(e.glimpse().hider());
            if (h == null || !h.livingHider()) continue;
            boolean ok = plausible(sp, h, e.glimpse());
            if (!ok) doubted++;
            seen.add(new ViewLedger.Seen<>(h.id, e.start(), e.end(), e.open(), ok));
        }
        if (!ledger.report(me.id, r.from(), r.to(), seen, now())) refused++;
    }

    private boolean plausible(ServerPlayer seeker, Participant h, SightLog.Glimpse g) {
        Entity body = h.body();
        if (body == null || body.level() != seeker.level()) return false;
        Vec3 eye = seeker.getEyePosition(), cam = new Vec3(g.ex(), g.ey(), g.ez()), at = new Vec3(g.px(), g.py(), g.pz());
        double d = cam.distanceTo(at);
        if (cam.distanceToSqr(eye) > CAMERA * CAMERA || d > RANGE || !bounds(body, h).contains(at)) return false;
        if (d > 1 && at.subtract(cam).dot(seeker.getLookAngle()) < d * CONE) return false;
        ServerLevel level = seeker.serverLevel(); solids.level = level; solids.chunk = null;
        // Boxes only follow a mesh roughly, so what the client saw past an edge is believed.
        rays.veil = (x, y, z, dx, dy, dz, len) -> Services.maps.solidHit(level, new Vec3(x, y, z), new Vec3(x + dx * len, y + dy * len, z + dz * len), MESH_SLACK) != null;
        try {
            // The boom starts a little above the eyes.
            return line(cam, at) && (line(cam, eye) || line(cam, eye.add(0, .35, 0)) || line(cam, eye.add(0, .65, 0)));
        } finally { solids.level = null; solids.chunk = null; rays.veil = null; }
    }

    private boolean line(Vec3 a, Vec3 b) {
        Vec3 d = b.subtract(a); double len = d.length();
        return len < .02 || rays.open(a.x, a.y, a.z, d.x / len, d.y / len, d.z / len, len - .01);
    }

    /** Everything the disguise can cover, with room for movement on the way here. */
    private static AABB bounds(Entity body, Participant h) {
        AABB b = body.getBoundingBox();
        Appearance a = h.appearance;
        if (a.kind() == Appearance.Kind.BLOCK) {
            Vec3 o = h.lock.isPresent() && h.lock.get().sunk() != null ? h.lock.get().sunk().origin() : h.lock.isPresent() ? Vec3.atBottomCenterOf(h.lock.get().cell()) : body.position();
            for (Appearance.Part p : a.parts()) {
                Vec3 c = o.add(p.offset().getX(), p.offset().getY(), p.offset().getZ());
                b = b.minmax(new AABB(c.x - .8, c.y - .2, c.z - .8, c.x + .8, c.y + 1.2, c.z + .8));
            }
        }
        return b.inflate(1.25);
    }

    /** Only blocks that fill their cell and hide everything behind them; the client judges the finer ones. */
    private static final class Solids implements Rays.Grid {
        ServerLevel level; LevelChunk chunk;
        private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        @Override public Quads at(int x, int y, int z) {
            if (chunk == null || chunk.getPos().x != x >> 4 || chunk.getPos().z != z >> 4) { chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4); if (chunk == null) return null; }
            var s = chunk.getBlockState(at.set(x, y, z));
            return !s.isAir() && s.isSolidRender(level, at) ? Quads.FULL : null;
        }
    }

    // GameListener

    @Override public void eliminated(Elimination e) { ledger.freeze(e.victim().id, now()); }
    @Override public void role(Participant p) {
        if (!p.livingSeeker()) ledger.drop(p.id);
        if (!p.livingHider()) ledger.end(p.id, now());
    }
    @Override public void left(Participant p) { ledger.drop(p.id); }
    /** A new connection counts its reports from the beginning. */
    @Override public void sync(Participant p) { lines.remove(p.id); }
    @Override public void removed(Participant p) { ledger.drop(p.id); ledger.end(p.id, now()); lines.remove(p.id); }
    @Override public void phase(Phase from, Phase to) {
        if (from == Phase.HUNT) for (Participant p : Services.game.all()) if (p.wasHider) ledger.freeze(p.id, now());
        if (to == Phase.PREPARE || to == Phase.HUNT || to == Phase.LOBBY) reset();
    }
    @Override public void reset() { ledger.clear(); lines.clear(); }
}
