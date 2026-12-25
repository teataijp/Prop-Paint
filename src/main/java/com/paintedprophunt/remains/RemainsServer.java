package com.paintedprophunt.remains;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.*;
import com.paintedprophunt.core.Phase;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.*;

/**
 * The list of bodies of this round. Every client throws its own ragdoll from the same start, one client at a time is trusted to say where it came
 * to rest, and whoever was not there gets that answer. The server holds no entity, so nothing can be hit, copied, stood on or followed.
 */
public final class RemainsServer implements RemainsService, GameListener {
    public static final RemainsServer INSTANCE = new RemainsServer();
    static final int MAX = 512;
    /** Ticks a client has to answer before the next one is asked. */
    static final int PATIENCE = 260;

    private static final class Entry {
        RemainsNet.Body body;
        ServerLevel level;
        UUID reporter;
        final Set<UUID> asked = new HashSet<>();
        int since;
        Rest estimate;
    }
    private final Map<Integer, Entry> bodies = new LinkedHashMap<>();
    private int match = -1, ticks;
    private boolean pinned;

    private RemainsServer() {}

    @Override public int count() { return bodies.size(); }
    /** Where this body lies as far as the server knows, or null without such a body. */
    public Rest rest(int serial) { Entry e = bodies.get(serial); return e == null ? null : known(e); }

    @Override public void eliminated(Elimination e) {
        GameService g = Services.game;
        if (match != g.matchId()) { bodies.clear(); match = g.matchId(); }
        if (bodies.containsKey(e.serial()) || bodies.size() >= MAX) return;
        Entity b = e.victim().body();
        MapService.Arena arena = Services.maps.arena();
        ServerLevel level = b != null && b.level() instanceof ServerLevel l ? l : arena != null ? arena.level() : null;
        if (level == null) return;
        Vec3 dir = e.dir().lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : e.dir().normalize(), foot = e.pos(), back = dir;
        if (e.lock() != null && (e.lock().sunk() != null || e.snapshot().appearance().picture())) {
            // Out of the wall, into the room: the shot bounces off it, and the body starts with its back clear of the bricks.
            net.minecraft.core.Direction n = e.lock().support().getOpposite();
            dir = Launch.outward(dir, n.getStepX(), n.getStepZ()); back = new Vec3(-n.getStepX(), 0, -n.getStepZ()); foot = foot.add(n.getStepX() * 0.5, 0, n.getStepZ() * 0.5);
        }
        Launch.Start s = Launch.place(foot.add(0, Math.max(.05, e.height() / 2), 0), back, box -> free(level, box),
                (x, y) -> level.clip(new ClipContext(x, y, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS && Services.maps.solidHit(level, x, y) == null);
        Entry n = new Entry();
        n.level = level;
        n.body = new RemainsNet.Body(e.serial(), e.victim().id, e.victim().name, level.dimension().location(), s.torso(), e.yaw(), s.lying(), Launch.velocity(dir, e.yaw(), 31L * match + e.serial()), null);
        bodies.put(e.serial(), n);
        ServerPlayer first = e.shooter() == null ? null : e.shooter().player();
        if (!able(first, n)) first = next(n);
        assign(n, first);

        Appearance form = e.snapshot().appearance();
        Vec3 origin = e.pos(); float turn = e.snapshot().bodyYaw() - (form.kind() == Appearance.Kind.BLOCK ? form.baseYaw() : 0);
        BodyView v = BodyView.of(b);
        if (v != null && v.appearance().equals(form)) { origin = Services.forms.origin(b, v, 1); turn = Services.forms.yaw(b, v, 1); }
        for (Participant p : g.all()) {
            ServerPlayer sp = p.player();
            if (sp != null) Net.to(sp, new RemainsNet.Fall(match, n.body, form, origin, turn, e.height(), e.hit(), dir, sp == first));
        }
    }

    private static boolean free(ServerLevel l, AABB box) {
        for (VoxelShape s : l.getBlockCollisions(null, box)) if (!s.isEmpty()) return false;
        return Services.maps.solids(l, box).isEmpty();
    }

    // ---- where it came to rest

    private boolean able(ServerPlayer p, Entry e) {
        return p != null && p.level() == e.level && !e.asked.contains(p.getUUID()) && p.connection != null && NetworkRegistry.hasChannel(p.connection, RemainsNet.Report.TYPE.id());
    }
    /** The nearest player who has not been asked about this body yet, or null. */
    private ServerPlayer next(Entry e) {
        ServerPlayer best = null; double d = Double.MAX_VALUE;
        for (Participant p : Services.game.all()) {
            ServerPlayer sp = p.player();
            if (able(sp, e) && sp.distanceToSqr(e.body.torso()) < d) { d = sp.distanceToSqr(e.body.torso()); best = sp; }
        }
        return best;
    }
    private void assign(Entry e, ServerPlayer p) { e.reporter = p == null ? null : p.getUUID(); e.since = ticks; if (p != null) e.asked.add(p.getUUID()); }

    @Override public void tick() {
        ticks++;
        if (pinned && ticks % 100 == 0) pin(true); // its config file may have been read again
        if (ticks % 20 != 0) return;
        for (Entry e : bodies.values()) {
            if (e.body.rest() != null) continue;
            Participant r = e.reporter == null ? null : Services.game.get(e.reporter);
            if (r != null && r.player() != null && ticks - e.since < PATIENCE) continue;
            ServerPlayer n = next(e);
            if (e.reporter == null && n == null) continue;
            assign(e, n);
            if (n != null) Net.to(n, new RemainsNet.Ask(match, e.body.serial()));
        }
    }

    void report(ServerPlayer sp, RemainsNet.Report r) {
        Entry e = r.match() == match && match == Services.game.matchId() ? bodies.get(r.serial()) : null;
        if (e == null || e.body.rest() != null || !e.asked.contains(sp.getUUID()) || sp.level() != e.level || Services.game.of(sp) == null) return;
        MapService.Arena a = Services.maps.arena();
        if (!Settle.plausible(r.rest(), e.body.torso(), e.body.velocity(), a != null && a.level() == e.level ? a.play() : null) || !lies(e.level, r.rest().torso())) {
            if (sp.getUUID().equals(e.reporter)) e.since = ticks - PATIENCE; // ask somebody else at once
            return;
        }
        e.body = e.body.at(r.rest());
        for (Participant p : Services.game.all()) if (p.player() != null && p.player() != sp) Net.to(p.player(), new RemainsNet.Lies(match, r.serial(), r.rest()));
    }

    /** Something carries it, and it is not inside a wall. */
    private static boolean lies(ServerLevel l, Vec3 t) {
        return l.isLoaded(BlockPos.containing(t)) && free(l, AABB.ofSize(t, .1, .1, .1)) && (!free(l, new AABB(t.x - .9, t.y - 1.4, t.z - .9, t.x + .9, t.y, t.z + .9)) || !l.getFluidState(BlockPos.containing(t)).isEmpty());
    }

    /** The reported pose, or the server's own guess while there is none. */
    private Rest known(Entry e) {
        if (e.body.rest() != null) return e.body.rest();
        if (e.estimate == null) {
            RemainsNet.Body b = e.body;
            Tumble t = new Tumble(b.torso(), b.velocity(), (box, v) -> e.level.isLoaded(BlockPos.containing(box.getCenter().add(v))) ? Entity.collideBoundingBox(null, v, box, e.level, List.of()) : Vec3.ZERO);
            Vec3 end = t.settle(e.level.getMinBuildHeight());
            if (end.y <= e.level.getMinBuildHeight()) end = b.torso(); // out of the world: better where it began than nowhere
            e.estimate = Rest.lying(end.add(0, .16 - Tumble.HALF, 0), b.velocity().x, b.velocity().z);
        }
        return e.estimate;
    }

    // ---- match

    @Override public void sync(Participant p) {
        ServerPlayer sp = p.player();
        if (sp == null || match != Services.game.matchId() || bodies.isEmpty()) return;
        List<RemainsNet.Body> l = new ArrayList<>();
        for (Entry e : bodies.values()) l.add(e.body.at(known(e)));
        Net.to(sp, new RemainsNet.Bodies(match, l));
    }

    @Override public void phase(Phase from, Phase to) {
        if (to == Phase.LOBBY || to == Phase.PREPARE) clear();
        pin(to.inMatch());
    }
    @Override public void reset() { clear(); if (!Services.game.phase().inMatch()) pin(false); }
    void stop() { bodies.clear(); match = -1; pin(false); }

    private void clear() {
        if (!bodies.isEmpty()) for (Participant p : Services.game.all()) if (p.player() != null) Net.to(p.player(), new RemainsNet.Bodies(match, List.of()));
        bodies.clear();
    }

    /** Ragdollified's own features stay out of the game levels while a match runs. */
    private void pin(boolean on) {
        pinned = on;
        if (!ModList.get().isLoaded("ragdollified")) return;
        try {
            MinecraftServer s = ServerLifecycleHooks.getCurrentServer();
            Set<String> levels = new LinkedHashSet<>();
            if (on && Services.maps.arena() != null) levels.add(Services.maps.arena().level().dimension().location().toString());
            if (on && s != null) for (ServerLevel l : s.getAllLevels()) if (Services.maps.isGameLevel(l)) levels.add(l.dimension().location().toString());
            RagdollifiedPin.set(s, levels);
        } catch (Throwable t) { if (!complained) { complained = true; PaintedPropHunt.LOG.warn("Ragdollified's settings could not be adjusted: {}", t.toString()); } }
    }
    private boolean complained;
}
