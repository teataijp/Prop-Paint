package com.paintedprophunt.form;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.MapService.Canvas;
import com.paintedprophunt.api.Participant;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Role;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Where no living seeker's body may be: the map's ropes, and one block around every picture whatever the map says. For movement they are solid
 * boxes on both sides, so vanilla's own collision slides along them and the server's movement check agrees. Nothing else ever notices them.
 */
public final class Ropes {
    private Ropes() {}
    /** Distance a seeker keeps from a picture. */
    public static final double AWAY = 1;
    private static final double DOWN = 3;
    private static final int RENEW = 40;
    private record Known(long tick, List<AABB> ropes, List<Canvas> canvases, List<AABB> all) {}
    private static final Map<Level, Known> KNOWN = Collections.synchronizedMap(new WeakHashMap<>());

    public static List<AABB> of(Level level) {
        List<AABB> ropes = Services.maps.ropes(level); List<Canvas> art = Services.maps.canvases(level);
        if (ropes.isEmpty() && art.isEmpty()) return List.of();
        Known k = KNOWN.get(level); long now = level.getGameTime();
        if (k != null && now >= k.tick && now - k.tick < RENEW && k.ropes.equals(ropes) && k.canvases.equals(art)) return k.all;
        List<AABB> all = new ArrayList<>(ropes);
        for (Canvas c : art) all.add(around(level, c));
        KNOWN.put(level, new Known(now, List.copyOf(ropes), List.copyOf(art), List.copyOf(all)));
        return all;
    }

    /** One block to the front, the sides and up, and down to the floor, or a crawling seeker would look at the picture from below. */
    private static AABB around(Level level, Canvas c) {
        Direction f = c.facing(), r = f.getCounterClockWise(); double down = 0;
        for (double x : new double[]{0.1, c.w() / 2, c.w() - 0.1}) {
            Vec3 p = c.corner().add(r.getStepX() * x + f.getStepX() * 0.5, 0.01, r.getStepZ() * x + f.getStepZ() * 0.5), q = p.add(0, -DOWN - 0.01, 0);
            var h = level.clip(new ClipContext(p, q, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            double t = Math.min(h.getType() == HitResult.Type.MISS ? 2 : (p.y - h.getLocation().y) / (p.y - q.y), Trace.enter(Services.maps.solids(level, new AABB(p, q)), p, q));
            down = Math.max(down, t > 1 ? AWAY : t * (DOWN + 0.01) - 0.01);
        }
        Vec3 a = c.corner().add(-r.getStepX() * AWAY, -down, -r.getStepZ() * AWAY);
        return new AABB(a, c.corner().add(r.getStepX() * (c.w() + AWAY) + f.getStepX() * AWAY, c.h() + AWAY, r.getStepZ() * (c.w() + AWAY) + f.getStepZ() * AWAY));
    }

    /** Adds the ropes this body meets, or null. Who is already inside is not held there. */
    static List<VoxelShape> collisions(Level level, Entity mover, AABB box) {
        if (!(mover instanceof Player)) return null;
        List<AABB> all = of(level);
        if (all.isEmpty()) return null;
        BodyView v = BodyView.of(mover);
        if (v == null || !v.livingSeeker()) return null;
        List<VoxelShape> out = null; AABB is = mover.getBoundingBox().deflate(1e-4);
        for (AABB r : all) if (r.intersects(box) && !r.intersects(is)) { if (out == null) out = new ArrayList<>(); out.add(Shapes.create(r)); }
        return out;
    }

    // ---- server guard ----

    private static final Map<UUID, Vec3> GOOD = new HashMap<>();
    static void forget() { GOOD.clear(); }

    /** Every tick: a seeker who is inside all the same (a changed client, a conversion, a teleport) is put back in front of the rope. */
    static void guard() {
        for (Participant p : Services.game.all()) {
            ServerPlayer sp = p.player();
            if (sp == null || p.role != Role.SEEKER || !p.alive || p.body() != sp || !Services.maps.isGameLevel(sp.level())) { GOOD.remove(p.id); continue; }
            if (inside(sp.level(), body(sp, sp.position())) == null) { GOOD.put(p.id, sp.position()); continue; }
            Vec3 to = exit(sp);
            if (to == null) continue;
            sp.setDeltaMovement(Vec3.ZERO);
            sp.connection.teleport(to.x, to.y, to.z, sp.getYRot(), sp.getXRot(), RelativeMovement.ROTATION);
        }
    }

    private static AABB body(Entity e, Vec3 at) { return e.getDimensions(e.getPose()).makeBoundingBox(at).deflate(0.01); }
    private static AABB inside(Level l, AABB box) { for (AABB r : of(l)) if (r.intersects(box)) return r; return null; }

    private static Vec3 exit(ServerPlayer sp) {
        Level l = sp.level(); Vec3 at = sp.position(), good = GOOD.get(sp.getUUID());
        if (good != null && good.distanceToSqr(at) < 64 && fine(sp, l, good)) return good;
        double w = sp.getBbWidth() / 2 + 0.02; Vec3 best = null;
        AABB r = inside(l, body(sp, at));
        for (int hop = 0; hop < 2 && best == null; hop++) for (AABB o : of(l)) if (o == r || hop == 1 && o.distanceToSqr(at) < 16)
            for (Vec3 q : new Vec3[]{new Vec3(o.minX - w, at.y, at.z), new Vec3(o.maxX + w, at.y, at.z), new Vec3(at.x, at.y, o.minZ - w), new Vec3(at.x, at.y, o.maxZ + w)})
                if ((best == null || q.distanceToSqr(at) < best.distanceToSqr(at)) && fine(sp, l, q)) best = q;
        if (best != null) return best;
        var arena = Services.maps.arena();
        return arena == null || arena.level() != l ? null : arena.safe().pos();
    }
    private static boolean fine(ServerPlayer sp, Level l, Vec3 at) { AABB b = body(sp, at); return inside(l, b) == null && l.noCollision(sp, b); }
}
