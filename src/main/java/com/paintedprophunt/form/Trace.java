package com.paintedprophunt.form;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.form.Bodies.Body;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

/** Hits on the shapes people actually see. Nothing is inflated. */
public final class Trace {
    private Trace() {}
    public record BodyHit(Body body, Vec3 point, double distance) {}

    public static BodyHit nearest(Level level, Vec3 from, Vec3 to, Predicate<Body> filter) {
        BodyHit best = null;
        double len = from.distanceTo(to);
        if (len < 1e-7) return null;
        for (Body b : Bodies.in(level)) {
            double t = far(b, from, to) || !filter.test(b) ? 2 : hit(b, from, to);
            if (t > 1 || best != null && t * len >= best.distance) continue;
            best = new BodyHit(b, from.lerp(to, t), t * len);
        }
        return best;
    }

    /** Nothing of a form is farther from its origin than its bounds reach. */
    private static boolean far(Body b, Vec3 from, Vec3 to) {
        if (b.sunk()) return false;
        AABB s = b.shape().bounds;
        double r = 2 + Math.max(Math.max(-s.minX, s.maxX), Math.max(s.maxY, Math.max(-s.minZ, s.maxZ))) * 2;
        return !AABB.ofSize(b.origin(1), r * 2, r * 2, r * 2).intersects(from, to);
    }

    /** Fraction of the segment at the first touch, 2 for a miss. */
    static double hit(Body b, Vec3 from, Vec3 to) {
        Vec3 o = b.origin(1);
        Appearance a = b.look();
        if (b.sunk()) {
            double t = 2;
            for (Relief.Plate p : Sink.plates(b)) t = Math.min(t, enter(Relief.world(p, o, b.lock().sunk().facing()), from, to));
            return t;
        }
        FormShape shape = b.shape();
        if (a.kind() == Appearance.Kind.ENTITY && !a.picture()) return enter(shape.bounds, from.subtract(o), to.subtract(o));
        float yaw = b.yaw(1);
        Vec3 f = FormShape.turn(from.subtract(o), -yaw), t = FormShape.turn(to.subtract(o), -yaw);
        if (a.picture()) return enter(shape.bounds, f, t);
        double best = 2;
        if (a.kind() == Appearance.Kind.BLOCK) {
            for (int i = 0; i < shape.parts.size(); i++) {
                BlockState s = a.parts().get(i).state();
                Vec3 d = Vec3.ZERO;
                if (b.lock() != null && s.hasOffsetFunction()) d = offset(s, b.lock().cell().offset(a.parts().get(i).offset()));
                Vec3 pf = f.subtract(d), pt = t.subtract(d);
                for (AABB box : shape.parts.get(i)) best = Math.min(best, enter(box, pf, pt));
            }
            return best;
        }
        double neck = FormShape.NECK * (a.kind() == Appearance.Kind.SEEKER ? FormShape.SEEKER : FormShape.HIDER);
        for (FormShape.Limb l : FormShape.limbs(a.kind(), b.prone())) best = Math.min(best, l.head() ? enter(l.box().move(0, -neck, 0), nod(f, neck, b, yaw), nod(t, neck, b, yaw)) : enter(l.box(), f, t));
        return best;
    }

    static Vec3 offset(BlockState s, BlockPos cell) { return s.getOffset(EmptyBlockGetter.INSTANCE, cell); }

    /** Body frame to head frame: undo the head's own yaw and pitch about the neck. */
    private static Vec3 nod(Vec3 p, double neck, Body b, float bodyYaw) {
        Entity e = b.entity();
        // A locked body keeps its head still, looking around must not show.
        float yaw = b.lock() != null ? 0 : Mth.clamp(Mth.wrapDegrees(e.getYHeadRot() - bodyYaw), -90, 90), pitch = b.lock() != null ? 0 : e.getXRot();
        Vec3 v = FormShape.turn(new Vec3(p.x, p.y - neck, p.z), -yaw);
        double c = Math.cos(Math.toRadians(pitch)), s = Math.sin(Math.toRadians(pitch));
        return new Vec3(v.x, v.y * c + v.z * s, v.z * c - v.y * s);
    }

    /** Slab test; starting inside counts as an immediate hit. */
    static double enter(AABB b, Vec3 f, Vec3 t) {
        double lo = 0, hi = 1;
        for (int i = 0; i < 3; i++) {
            double p = i == 0 ? f.x : i == 1 ? f.y : f.z, d = (i == 0 ? t.x : i == 1 ? t.y : t.z) - p;
            double min = i == 0 ? b.minX : i == 1 ? b.minY : b.minZ, max = i == 0 ? b.maxX : i == 1 ? b.maxY : b.maxZ;
            if (Math.abs(d) < 1e-12) { if (p < min || p > max) return 2; continue; }
            double u = (min - p) / d, v = (max - p) / d;
            lo = Math.max(lo, Math.min(u, v)); hi = Math.min(hi, Math.max(u, v));
            if (lo > hi) return 2;
        }
        return lo;
    }

    static double enter(List<AABB> boxes, Vec3 f, Vec3 t) {
        double best = 2;
        for (AABB b : boxes) best = Math.min(best, enter(b, f, t));
        return best;
    }
}
