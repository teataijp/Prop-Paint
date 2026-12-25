package com.paintedprophunt.form;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.Lock;
import com.paintedprophunt.api.Lock.Sunk;
import com.paintedprophunt.api.MapService.Canvas;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.form.Bodies.Body;
import com.paintedprophunt.form.Relief.Plate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.List;

/** Rules for bodies inside pictures: getting in, sliding, turning, getting out. The same on both sides, changes nothing. */
public final class Sink {
    private Sink() {}
    /** The picture a line meets first from its front, and where. */
    public record Seen(Canvas canvas, Vec3 at) {}
    /** Frames and the like may stand out this far around a picture without hiding it. */
    private static final double RIM = 0.13;

    public static Seen look(Level level, Vec3 from, Vec3 to) {
        Seen best = null; double near = 2;
        for (Canvas c : Services.maps.canvases(level)) {
            Direction f = c.facing(), r = f.getCounterClockWise();
            double a = out(c, from), b = out(c, to);
            if (a <= 1e-6 || b >= a - 1e-9) continue;
            double t = a / (a - b);
            if (t > 1 + 1e-9 || t >= near) continue;
            Vec3 p = from.lerp(to, t), d = p.subtract(c.corner());
            double x = d.x * r.getStepX() + d.z * r.getStepZ();
            if (x < 0 || x > c.w() || d.y < 0 || d.y > c.h()) continue;
            best = new Seen(c, p); near = t;
        }
        return best;
    }
    private static double out(Canvas c, Vec3 p) { return (p.x - c.corner().x) * c.facing().getStepX() + (p.z - c.corner().z) * c.facing().getStepZ(); }

    /** Nothing solid between a pair of eyes and a point of the picture. */
    static boolean open(Level level, Entity self, Vec3 eye, Seen s) {
        double far = out(s.canvas, eye);
        if (far <= RIM) return true;
        Vec3 end = eye.lerp(s.at, 1 - RIM / far);
        if (level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, self)).getType() != HitResult.Type.MISS) return false;
        return Trace.enter(Services.maps.solids(level, new AABB(eye, end)), eye, end) > 1;
    }

    // ---- getting in ----

    /** Presses a form into the picture with its middle as near to the point as the edges allow, front to the room. */
    static Placement.Result press(Appearance a, Seen s, List<AABB> boxes, Collection<Body> others) {
        Canvas c = s.canvas; Direction in = c.facing().getOpposite();
        Appearance look = a; int turns = c.facing().get2DDataValue();
        if (a.kind() == Appearance.Kind.BLOCK) {
            // As it stood when it was copied: whoever looked at its front then shows the front now.
            int k = FormShape.quarter(in.toYRot() - a.baseYaw());
            look = a.withTurn(FormShape.turned(a.parts(), k), a.turns() + k, 0); turns = 0;
        }
        return place(look, turns, c, s.at, boxes, others);
    }

    private static Placement.Result place(Appearance look, int turns, Canvas c, Vec3 middle, List<AABB> boxes, Collection<Body> others) {
        List<Plate> plates = Relief.of(look, turns, c.facing(), boxes);
        double[] e = Relief.extent(plates); Direction r = c.facing().getCounterClockWise();
        Vec3 d = middle.subtract(c.corner());
        double x = d.x * r.getStepX() + d.z * r.getStepZ();
        Integer u = fit(x, e[0], e[2], c.w()), v = fit(d.y, e[1], e[3], c.h());
        Sunk s = new Sunk(c.id(), c.corner(), c.facing(), u == null ? 0 : u, v == null ? 0 : v, look.kind() == Appearance.Kind.ENTITY && !look.picture() ? boxes : List.of());
        Placement.Result out = new Placement.Result(new Lock(BlockPos.containing(s.feet()), c.facing().getOpposite(), turns, s), look, s.feet(), null);
        if (u == null || v == null) return out.because(Reason.TOO_BIG);
        return taken(c.id(), plates, u, v, others) ? out.because(Reason.OCCUPIED) : out;
    }

    /** Sixteenths at which something from lo to hi lies with its middle nearest to x inside 0..size. Null: it never fits. */
    static Integer fit(double x, double lo, double hi, double size) {
        int min = (int) Math.ceil(-lo * Sunk.STEPS - 1e-3), max = (int) Math.floor((size - hi) * Sunk.STEPS + 1e-3);
        return min > max ? null : Math.clamp(Math.round((x - (lo + hi) / 2) * Sunk.STEPS), min, max);
    }

    private static boolean taken(String canvas, List<Plate> plates, int u, int v, Collection<Body> others) {
        for (Body b : others) if (b.sunk() && b.lock().sunk().canvas().equals(canvas)) { Sunk o = b.lock().sunk(); if (Relief.overlap(plates, u, v, plates(b), o.u(), o.v())) return true; }
        return false;
    }
    static List<Plate> plates(Body b) { return plates(b.look(), b.lock()); }
    public static List<Plate> plates(Appearance a, Lock l) { return Relief.of(a, l.turns(), l.sunk().facing(), l.sunk().boxes()); }

    public static Canvas canvas(Level level, Sunk s) {
        for (Canvas c : Services.maps.canvases(level)) if (c.id().equals(s.canvas()) && c.facing() == s.facing() && c.corner().distanceToSqr(s.corner()) < 1e-8) return c;
        return null;
    }

    /** The picture still hangs there. */
    static Placement.Result still(Level level, Appearance a, Lock l) {
        Placement.Result r = new Placement.Result(l, a, l.sunk().feet(), null);
        return canvas(level, l.sunk()) == null ? r.because(Reason.NO_SUPPORT) : r;
    }

    // ---- moving ----

    /** Walks towards a place in single sixteenths, at most this many. Stops at the edges and beside others, slides along what blocks only one way. Returns the same lock when nothing moved. */
    public static Lock walk(Level level, Entity self, Appearance a, Lock l, int toU, int toV, int steps) {
        Canvas c = canvas(level, l.sunk());
        if (c == null) return l;
        List<Plate> plates = plates(a, l); double[] e = Relief.extent(plates);
        List<Body> others = Bodies.in(level).stream().filter(b -> b.entity() != self && b.sunk() && b.lock().sunk().canvas().equals(c.id())).toList();
        int u = l.sunk().u(), v = l.sunk().v();
        for (int i = 0; i < steps && (u != toU || v != toV); i++) {
            int du = Integer.signum(toU - u), dv = Integer.signum(toV - v);
            if (free(c, e, plates, u + du, v + dv, others)) { u += du; v += dv; }
            else if (du != 0 && dv != 0 && free(c, e, plates, u + du, v, others)) u += du;
            else if (du != 0 && dv != 0 && free(c, e, plates, u, v + dv, others)) v += dv;
            else break;
        }
        return u == l.sunk().u() && v == l.sunk().v() ? l : l.slid(u, v);
    }
    private static boolean free(Canvas c, double[] e, List<Plate> plates, int u, int v, List<Body> others) {
        double x = u / 16.0, y = v / 16.0;
        return x + e[0] >= -Relief.EPS && x + e[2] <= c.w() + Relief.EPS && y + e[1] >= -Relief.EPS && y + e[3] <= c.h() + Relief.EPS && !taken(c.id(), plates, u, v, others);
    }

    /** Steps for a key that has been held this many ticks: one at once, then slowly, then up to three a tick. */
    public static int pace(int held) { return held <= 0 ? 1 : held < 6 ? 0 : held < 18 ? held % 2 : held < 32 ? 1 : held < 50 ? 2 : 3; }
    public static final int FASTEST = 3;

    /** Shows another side, middle of the shape where it was. */
    static Placement.Result turn(Level level, Appearance a, Lock l, int by, Collection<Body> others) {
        Canvas c = canvas(level, l.sunk());
        if (c == null) return Placement.Result.no(Reason.NO_SUPPORT);
        double[] e = Relief.extent(plates(a, l));
        Vec3 middle = l.sunk().at(l.sunk().u() + (e[0] + e[2]) * 8, l.sunk().v() + (e[1] + e[3]) * 8);
        boolean block = a.kind() == Appearance.Kind.BLOCK;
        return place(block ? a.withTurn(FormShape.turned(a.parts(), by), a.turns() + by, 0) : a, block ? 0 : Math.floorMod(l.turns() + by, 4), c, middle, l.sunk().boxes(), others);
    }

    // ---- getting out ----

    /** Free place in front of the picture for a body of this size, as near as possible to where it was. Null: there is none. */
    static Vec3 out(Placement where, Appearance a, Lock l, EntityDimensions d) {
        double[] e = Relief.extent(plates(a, l)); Sunk s = l.sunk();
        Vec3 n = Vec3.atLowerCornerOf(s.facing().getNormal()), low = s.at(s.u() + (e[0] + e[2]) * 8, s.v() + e[1] * 16);
        Vec3 from = low.add(0, (e[3] - e[1]) / 2, 0).add(n.scale(RIM + 0.01));
        for (double go : new double[]{0.02, 0.25, 0.5, 1}) for (double up : new double[]{0, 0.25, 0.5, -0.25, -0.5, -1}) {
            Vec3 p = where.settle(d, low.add(n.scale(d.width() / 2 + go)).add(0, up, 0), 0.3);
            if (p != null && where.open(from, p.add(0, d.height() / 2, 0))) return p;
        }
        return null;
    }
}
