package com.paintedprophunt.form;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.FormService;
import com.paintedprophunt.api.GameListener;
import com.paintedprophunt.api.Lock;
import com.paintedprophunt.api.Net;
import com.paintedprophunt.api.Participant;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Role;
import com.paintedprophunt.form.Bodies.Body;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** The only writer of Participant.appearance and Participant.lock. Server thread; trace, origin, yaw and height work on both sides. */
public final class FormServer implements FormService, GameListener {
    public static final FormServer INSTANCE = new FormServer();
    public static final int LOCK_TICKS = 40;
    /** Sideways room a new form may take to clear a wall beside it. */
    private static final double NUDGE = 0.6;

    private static final class Hold { Vec3 aim; float yaw; Placement.Result target; int ticks; int sent; }
    private final Map<UUID, Hold> holds = new HashMap<>();
    private final Map<UUID, Integer> lastChange = new HashMap<>();
    /** Tick of the last release that found no room. */
    private final Map<UUID, Integer> stuck = new HashMap<>();
    private boolean dirty;
    private int ticks;

    // ---- requests ----

    static void act(ServerPlayer sp, FormNet.Act a) { INSTANCE.handle(sp, a); }

    private void handle(ServerPlayer sp, FormNet.Act a) {
        Participant p = Services.game.of(sp);
        if (p == null || p.body() != sp || !Services.game.open() || a.matchId() != Services.game.matchId() || !Services.maps.isGameLevel(sp.level())) return;
        if (a.op() == FormNet.Op.LET_GO) { drop(p); return; }
        if (!finite(a) || !Services.game.mayHide(p)) { Services.game.changed(p); return; } // a refused prediction is put right
        switch (a.op()) {
            case COPY_BLOCK, COPY_MOB -> { if (!tooFast(p, 3)) copy(p, sp, a); }
            case REVERT -> { if (!tooFast(p, 3)) { Reason no = become(p, Appearance.HUMANOID); if (no != null) refuse(sp, no); } }
            case HOLD -> {
                if (p.lock.isPresent()) return;
                Hold h = holds.computeIfAbsent(p.id, i -> new Hold());
                h.aim = a.aim(); h.yaw = a.yaw();
            }
            case UNLOCK -> {
                if (p.lock.isEmpty()) return;
                // Success ends the lock, so only refusals can repeat, and looking for room is not free.
                Integer last = stuck.get(p.id);
                if (last != null && ticks - last < 4) { Services.game.changed(p); return; }
                if (letGo(p, a.yaw(), false)) { stuck.remove(p.id); settleSupports(); }
                else { stuck.put(p.id, ticks); refuse(sp, Reason.NO_ROOM); Services.game.changed(p); }
            }
            case LEFT, RIGHT -> { if (p.lock.isPresent() && !tooFast(p, 1)) turn(p, sp, a.op() == FormNet.Op.RIGHT ? 1 : -1); }
            default -> {}
        }
    }

    private static boolean finite(FormNet.Act a) { return Double.isFinite(a.aim().x) && Double.isFinite(a.aim().y) && Double.isFinite(a.aim().z) && Float.isFinite(a.yaw()) && Math.abs(a.yaw()) < 1e7; }

    private boolean tooFast(Participant p, int gap) {
        Integer last = lastChange.get(p.id);
        if (last != null && ticks - last < gap && ticks >= last) return true;
        lastChange.put(p.id, ticks);
        return false;
    }

    private static void refuse(ServerPlayer sp, Reason r) { Net.to(sp, new FormNet.Refused(r.ordinal())); }

    private void copy(Participant p, ServerPlayer sp, FormNet.Act a) {
        Level level = sp.level();
        Vec3 eye = sp.getEyePosition();
        Sources.Aimed seen = Sources.look(level, sp, eye, a.aim(), sp.blockInteractionRange(), sp.entityInteractionRange());
        Appearance look = null;
        if (a.op() == FormNet.Op.COPY_MOB) {
            // The mob may have walked on since the click: near enough and in plain sight is fair.
            if (level.getEntity(a.entity()) instanceof Mob m && (m == seen.mob() || Sources.copyable(m) && reachable(sp, m, sp.entityInteractionRange() + 0.5))) look = Sources.mob(m);
        } else if (seen.block() != null && Sources.whole(level, seen.block()).contains(a.cell())) {
            look = Sources.block(level, seen.block());
            if (look == null) { refuse(sp, Reason.NOT_COPYABLE); return; }
        }
        Reason no = look != null ? become(p, look) : seen.refusal() != null ? seen.refusal() : Reason.OUT_OF_SIGHT;
        if (no != null) refuse(sp, no);
    }

    private static boolean reachable(ServerPlayer sp, Mob m, double reach) {
        Vec3 eye = sp.getEyePosition();
        AABB b = m.getBoundingBox();
        if (b.distanceToSqr(eye) > reach * reach) return false;
        return sp.level().clip(new ClipContext(eye, b.getCenter(), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, sp)).getType() == HitResult.Type.MISS && Services.maps.solidHit(sp.level(), eye, b.getCenter()) == null;
    }

    // ---- changing form ----

    /** Takes a new form where the old one stands. Null when done, otherwise nothing at all has changed. */
    private Reason become(Participant p, Appearance look) {
        Entity body = p.body();
        if (body == null) return Reason.NOTHING;
        Placement place = new Placement(body.level(), body);
        EntityDimensions d = FormShape.of(look).free;
        Vec3 at = body.position(), to;
        if (p.lock.isPresent() && p.appearance.kind() == Appearance.Kind.BLOCK) {
            Vec3 cell = Vec3.atBottomCenterOf(p.lock.get().cell());
            to = place.settle(d, cell.subtract(FormShape.of(p.appearance).rest), NUDGE);
            if (to == null) to = place.settle(d, cell, NUDGE);
        } else to = place.settle(d, at, NUDGE);
        if (to == null) return Reason.NO_ROOM;
        float yaw = body instanceof ServerPlayer sp ? sp.getYRot() : Bodies.bodyYaw(body, 1);
        set(p, look.kind() == Appearance.Kind.BLOCK ? look.withTurn(look.parts(), 0, yaw) : look, null);
        if (!to.equals(at)) move(body, to, true);
        settleSupports();
        return null;
    }

    private void set(Participant p, Appearance look, Lock lock) {
        dirty |= p.lock.isPresent() || lock != null;
        p.appearance = look; p.lock = Optional.ofNullable(lock);
        drop(p);
        Entity body = p.body();
        if (body != null) {
            body.setDeltaMovement(Vec3.ZERO); body.fallDistance = 0;
            if (body instanceof ServerPlayer sp && look.kind() == Appearance.Kind.BLOCK) sp.yBodyRotO = sp.yBodyRot = sp.getYRot();
            else if (body instanceof ServerPlayer sp && lock != null) sp.yBodyRotO = sp.yBodyRot = lock.turns() * 90;
            Bodies.refresh(body);
        }
        Services.game.changed(p);
    }

    private static void move(Entity body, Vec3 to, boolean tell) {
        if (body instanceof ServerPlayer sp && tell) sp.connection.teleport(to.x, to.y, to.z, sp.getYRot(), sp.getXRot(), RelativeMovement.ROTATION);
        else {
            body.setPos(to);
            if (body instanceof ServerPlayer sp) sp.connection.resetPosition();
        }
    }

    /**
     * Ends a lock. forced: the support is gone, so it always happens, as the bare humanoid if the form itself has no room. Otherwise the owner
     * asked and has already predicted the same result, so no teleport is sent. False = asked for, but there is no room.
     */
    private boolean letGo(Participant p, float yaw, boolean forced) {
        Entity body = p.body();
        Lock lock = p.lock.orElseThrow();
        if (body == null || !Bodies.active(p)) { set(p, p.appearance, null); return true; }
        Placement place = new Placement(body.level(), body);
        Vec3 to = place.release(p.appearance, lock);
        Appearance look = p.appearance;
        if (to == null) {
            if (!forced) return false;
            look = Appearance.HUMANOID;
            Vec3 cell = Vec3.atBottomCenterOf(lock.cell());
            to = place.settle(FormShape.of(look).free, cell, NUDGE);
            if (to == null) to = cell;
        }
        Vec3 from = body.position();
        set(p, look.kind() == Appearance.Kind.BLOCK ? look.withTurn(look.parts(), look.turns(), yaw) : look, null);
        if (!to.equals(from)) move(body, to, forced);
        return true;
    }

    private void force(Participant p) {
        Entity b = p.body();
        letGo(p, b == null ? 0 : b instanceof ServerPlayer sp ? sp.getYRot() : Bodies.bodyYaw(b, 1), true);
    }

    private void turn(Participant p, ServerPlayer sp, int by) {
        Lock lock = p.lock.orElseThrow();
        List<Body> all = Bodies.in(sp.level());
        Set<UUID> ids = new HashSet<>();
        for (Body b : all) ids.add(b.id());
        ids.removeAll(dependents(p.id, all));
        Placement.Result r = new Placement(sp.level(), sp, all).carriedBy(ids).turn(p.appearance, lock, by);
        if (!r.ok()) { refuse(sp, Reason.CANNOT_TURN); return; }
        set(p, r.look(), r.lock());
        settleSupports();
    }

    /** Everybody who stands on this body, directly or not, and the body itself. */
    private static Set<UUID> dependents(UUID id, List<Body> all) {
        Map<BlockPos, UUID> owner = new HashMap<>();
        for (Body b : all) if (b.lockedBlock()) for (Appearance.Part part : b.look().parts()) owner.put(b.lock().cell().offset(part.offset()), b.id());
        Set<UUID> out = new HashSet<>(Set.of(id));
        for (boolean more = true; more; ) {
            more = false;
            for (Body b : all) {
                if (b.lock() == null || out.contains(b.id())) continue;
                boolean on = false;
                if (b.lockedBlock()) for (Appearance.Part part : b.look().parts()) on |= out.contains(owner.get(b.lock().cell().offset(part.offset()).relative(b.lock().support())));
                else on = out.contains(owner.get(BlockPos.containing(b.entity().position().add(0, -0.01, 0))));
                if (on) more = out.add(b.id());
            }
        }
        return out;
    }

    // ---- locks over time ----

    /** Keeps every lock that rests on the world, directly or through others that do; lets go of the rest. Loops can therefore never hold themselves up. */
    private void settleSupports() {
        dirty = false;
        Map<Level, List<Participant>> byLevel = new HashMap<>();
        for (Participant p : Services.game.all()) if (p.lock.isPresent() && p.body() != null && Services.game.mayHide(p)) byLevel.computeIfAbsent(p.body().level(), l -> new ArrayList<>()).add(p);
        for (var e : byLevel.entrySet()) {
            List<Participant> open = e.getValue();
            Set<UUID> firm = new HashSet<>();
            List<Body> all = Bodies.in(e.getKey());
            for (boolean more = true; more; ) {
                more = false;
                for (var it = open.iterator(); it.hasNext(); ) {
                    Participant p = it.next();
                    Body b = Bodies.body(p, p.body());
                    if (!inPlace(b) || !new Placement(e.getKey(), b.entity(), all).carriedBy(firm).still(b).ok()) continue;
                    firm.add(p.id); it.remove(); more = true;
                }
            }
            for (Participant p : open) force(p);
        }
        dirty = false;
    }

    private static boolean inPlace(Body b) {
        Vec3 at = Vec3.atBottomCenterOf(b.lock().cell()), is = b.entity().position();
        return Math.abs(at.x - is.x) < 0.01 && Math.abs(at.z - is.z) < 0.01 && (!b.lockedBlock() || Math.abs(at.y - is.y) < 0.01);
    }

    private void drop(Participant p) {
        Hold h = holds.remove(p.id);
        if (h != null && h.sent != 0 && p.player() != null) Net.to(p.player(), new FormNet.Progress(0));
    }

    private void hold(Participant p, Hold h) {
        ServerPlayer sp = p.player();
        if (sp == null || p.lock.isPresent() || !Services.game.mayHide(p) || p.body() != sp || !Services.maps.isGameLevel(sp.level())) { drop(p); return; }
        Placement.Result r = new Placement(sp.level(), sp).aim(p.appearance, sp.getEyePosition(), h.aim, sp.blockInteractionRange(), h.yaw);
        boolean same = r.ok() && h.target != null && h.target.lock().equals(r.lock()) && h.target.look().equals(r.look());
        h.ticks = !r.ok() ? 0 : same ? h.ticks + 1 : 1;
        h.target = r.ok() ? r : null;
        if (h.ticks >= LOCK_TICKS) {
            Vec3 from = sp.position();
            set(p, r.look(), r.lock());
            if (!r.pos().equals(from)) move(sp, r.pos(), true);
        } else if (h.ticks != h.sent) { h.sent = h.ticks; Net.to(sp, new FormNet.Progress(h.ticks)); }
    }

    // ---- GameListener ----

    @Override public void tick() {
        ticks++;
        if (!Services.game.paused()) {
            if (!holds.isEmpty()) for (var e : List.copyOf(holds.entrySet())) {
                Participant p = Services.game.get(e.getKey());
                if (p == null) holds.remove(e.getKey()); else hold(p, e.getValue());
            }
            // Doors and other scripted features may take a support away without telling us.
            if (dirty || ticks % 5 == 0) settleSupports();
        }
        for (Participant p : Services.game.all()) { Entity b = p.body(); if (b != null) Bodies.refresh(b); }
    }

    @Override public void sync(Participant p) { if (p.body() != null) Bodies.refresh(p.body()); }
    @Override public void left(Participant p) { holds.remove(p.id); if (p.body() != null) Bodies.refresh(p.body()); }
    @Override public void removed(Participant p) { holds.remove(p.id); lastChange.remove(p.id); stuck.remove(p.id); dirty = true; }
    @Override public void eliminated(com.paintedprophunt.api.Elimination e) { drop(e.victim()); dirty = true; }
    @Override public void reset() { holds.clear(); lastChange.clear(); stuck.clear(); dirty = true; }

    // ---- FormService ----

    @Override public void resetForm(Participant p) { set(p, p.role == Role.SEEKER ? Appearance.SEEKER : Appearance.HUMANOID, null); }
    @Override public void unlock(Participant p) { if (p.lock.isPresent()) { force(p); dirty = true; } }

    @Override public Hit trace(Level level, Vec3 from, Vec3 to, Predicate<BodyView> filter) {
        Trace.BodyHit h = Trace.nearest(level, from, to, b -> { BodyView v = BodyView.of(b.entity()); return v != null && filter.test(v); });
        return h == null ? null : new Hit(h.body().entity(), BodyView.of(h.body().entity()), h.point(), h.distance());
    }

    @Override public float height(BodyView v) { return FormShape.of(v.appearance()).dims(v.lock().isPresent(), v.prone()).height(); }
    @Override public Vec3 origin(Entity body, BodyView v, float partial) { return Bodies.origin(body, v.appearance(), v.lock().orElse(null), partial); }
    @Override public float yaw(Entity body, BodyView v, float partial) { return Bodies.yaw(body, v.appearance(), v.lock().orElse(null), partial); }
}
