package com.paintedprophunt.form;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.Lock;
import com.paintedprophunt.api.Press;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The boxes of a form pressed into a picture, seen from the room. Everything here stands on right angles, so boxes stay boxes. Pure. */
public final class Relief {
    private Relief() {}
    /** Blocks relative to the form's origin: x to the viewer's right, y up, z out of the picture plane (already pressed). */
    public record Plate(double x0, double y0, double x1, double y1, double z0, double z1) {
        boolean meets(Plate o, double dx, double dy) { return x0 + EPS < o.x1 + dx && o.x0 + dx + EPS < x1 && y0 + EPS < o.y1 + dy && o.y0 + dy + EPS < y1; }
    }
    static final double EPS = 1e-4;

    /** Boxes of the upright, unturned form. boxes are those of a creature's model, or empty. */
    static List<AABB> rest(Appearance a, List<AABB> boxes) {
        if (a.kind() == Appearance.Kind.HUMANOID || a.kind() == Appearance.Kind.SEEKER) return FormShape.limbs(a.kind(), false).stream().map(FormShape.Limb::box).toList();
        FormShape s = FormShape.of(a);
        if (a.kind() == Appearance.Kind.BLOCK) { List<AABB> l = new ArrayList<>(); s.parts.forEach(l::addAll); return l.isEmpty() ? List.of(s.bounds) : l; }
        return boxes.isEmpty() || a.picture() ? List.of(s.bounds) : boxes;
    }

    /** turns: quarter turns still to be applied to the rest boxes (blocks carry theirs already). */
    public static List<Plate> of(Appearance a, int turns, Direction facing, List<AABB> boxes) {
        List<AABB> rest = rest(a, boxes);
        Direction right = facing.getCounterClockWise();
        double[][] all = new double[rest.size()][]; double lo = 9e9, hi = -9e9;
        for (int i = 0; i < all.length; i++) {
            AABB b = turned(rest.get(i), a.kind() == Appearance.Kind.BLOCK ? 0 : turns);
            double[] x = along(b, right), z = along(b, facing);
            all[i] = new double[]{x[0], b.minY, x[1], b.maxY, z[0], z[1]}; lo = Math.min(lo, z[0]); hi = Math.max(hi, z[1]);
        }
        List<Plate> out = new ArrayList<>(all.length);
        // A plate reaches back to the picture: nothing can slip in behind it.
        for (double[] p : all) out.add(new Plate(p[0], p[1], p[2], p[3], 0, Press.depth(p[5], lo, hi)));
        return out;
    }

    /** x0, y0, x1, y1 of everything together. */
    static double[] extent(List<Plate> l) {
        double[] e = {9e9, 9e9, -9e9, -9e9};
        for (Plate p : l) { e[0] = Math.min(e[0], p.x0); e[1] = Math.min(e[1], p.y0); e[2] = Math.max(e[2], p.x1); e[3] = Math.max(e[3], p.y1); }
        return e;
    }

    static boolean overlap(List<Plate> a, int u, int v, List<Plate> b, int bu, int bv) {
        double dx = (bu - u) / (double) Lock.Sunk.STEPS, dy = (bv - v) / (double) Lock.Sunk.STEPS;
        for (Plate p : a) for (Plate q : b) if (p.meets(q, dx, dy)) return true;
        return false;
    }

    /** A plate in the world, for a form whose origin is there. */
    static AABB world(Plate p, Vec3 origin, Direction facing) {
        Direction r = facing.getCounterClockWise();
        Vec3 a = origin.add(r.getStepX() * p.x0 + facing.getStepX() * p.z0, p.y0, r.getStepZ() * p.x0 + facing.getStepZ() * p.z0);
        return new AABB(a, origin.add(r.getStepX() * p.x1 + facing.getStepX() * p.z1, p.y1, r.getStepZ() * p.x1 + facing.getStepZ() * p.z1));
    }
    public static List<AABB> world(List<Plate> l, Vec3 origin, Direction facing) { return l.stream().map(p -> world(p, origin, facing)).toList(); }

    private static double[] along(AABB b, Direction d) {
        double lo = d.getAxis() == Direction.Axis.X ? b.minX : b.minZ, hi = d.getAxis() == Direction.Axis.X ? b.maxX : b.maxZ;
        return d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? new double[]{lo, hi} : new double[]{-hi, -lo};
    }

    /** Quarter turns clockwise from above, as FormShape.turn does for points. */
    static AABB turned(AABB b, int k) {
        return switch (k & 3) {
            case 1 -> new AABB(-b.maxZ, b.minY, b.minX, -b.minZ, b.maxY, b.maxX);
            case 2 -> new AABB(-b.maxX, b.minY, -b.maxZ, -b.minX, b.maxY, -b.minZ);
            case 3 -> new AABB(b.minZ, b.minY, -b.maxX, b.maxZ, b.maxY, -b.minX);
            default -> b;
        };
    }
}
