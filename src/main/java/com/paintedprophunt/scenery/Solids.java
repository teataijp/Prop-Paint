package com.paintedprophunt.scenery;

import com.paintedprophunt.api.MapService.SolidHit;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Immutable set of boxes in a grid of 4-block cells. Safe for any thread; queries in empty places allocate nothing. */
public final class Solids {
    public static final Solids NONE = new Solids(List.of());
    private static final int BITS = 2;
    private final AABB[] boxes;
    private final Long2ObjectOpenHashMap<int[]> cells = new Long2ObjectOpenHashMap<>();
    /** Around everything, so most questions end here. */
    private double x0 = 9e9, y0 = 9e9, z0 = 9e9, x1 = -9e9, y1 = -9e9, z1 = -9e9;

    public Solids(List<AABB> all) {
        boxes = all.toArray(AABB[]::new);
        Long2ObjectOpenHashMap<IntArrayList> grow = new Long2ObjectOpenHashMap<>();
        for (int i = 0; i < boxes.length; i++) {
            AABB b = boxes[i];
            x0 = Math.min(x0, b.minX); y0 = Math.min(y0, b.minY); z0 = Math.min(z0, b.minZ); x1 = Math.max(x1, b.maxX); y1 = Math.max(y1, b.maxY); z1 = Math.max(z1, b.maxZ);
            for (int x = cell(b.minX); x <= cell(b.maxX); x++) for (int y = cell(b.minY); y <= cell(b.maxY); y++) for (int z = cell(b.minZ); z <= cell(b.maxZ); z++) grow.computeIfAbsent(key(x, y, z), k -> new IntArrayList()).add(i);
        }
        grow.forEach((k, l) -> cells.put(k.longValue(), l.toIntArray()));
    }

    public int count() { return boxes.length; }
    private static int cell(double v) { return Mth.floor(v) >> BITS; }
    private static long key(int x, int y, int z) { return (x & 0x1FFFFFL) << 42 | (y & 0x1FFFFFL) << 21 | z & 0x1FFFFFL; }

    /** Boxes that overlap this one; touching sides do not count. */
    public List<AABB> in(AABB q) {
        if (q.maxX <= x0 || q.minX >= x1 || q.maxY <= y0 || q.minY >= y1 || q.maxZ <= z0 || q.minZ >= z1) return List.of();
        int cx = cell(Math.max(q.minX, x0)), cy = cell(Math.max(q.minY, y0)), cz = cell(Math.max(q.minZ, z0)), ex = cell(Math.min(q.maxX, x1)), ey = cell(Math.min(q.maxY, y1)), ez = cell(Math.min(q.maxZ, z1));
        List<AABB> out = null;
        for (int x = cx; x <= ex; x++) for (int y = cy; y <= ey; y++) for (int z = cz; z <= ez; z++) {
            int[] l = cells.get(key(x, y, z)); if (l == null) continue;
            for (int i : l) {
                AABB b = boxes[i];
                // a box lies in several cells: it is reported in the first one the question looks at
                if (Math.max(cell(b.minX), cx) != x || Math.max(cell(b.minY), cy) != y || Math.max(cell(b.minZ), cz) != z || !b.intersects(q)) continue;
                if (out == null) out = new ArrayList<>(); out.add(b);
            }
        }
        return out == null ? List.of() : out;
    }

    /** First box the segment enters, or null. shrink makes every box that much smaller on each side. Starting inside is a hit at once. */
    public SolidHit clip(Vec3 a, Vec3 b, double shrink) {
        double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z, in = 0, out = 1;
        for (int i = 0; i < 3; i++) {
            double p = i == 0 ? a.x : i == 1 ? a.y : a.z, d = i == 0 ? dx : i == 1 ? dy : dz, lo = i == 0 ? x0 : i == 1 ? y0 : z0, hi = i == 0 ? x1 : i == 1 ? y1 : z1;
            if (Math.abs(d) < 1e-12) { if (p < lo || p > hi) return null; continue; }
            double u = (lo - p) / d, v = (hi - p) / d; in = Math.max(in, Math.min(u, v)); out = Math.min(out, Math.max(u, v));
        }
        if (in > out) return null;
        // cell by cell along the line, within the space that holds anything at all
        double px = a.x + dx * in, py = a.y + dy * in, pz = a.z + dz * in, size = 1 << BITS;
        int x = cell(px), y = cell(py), z = cell(pz), sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        double ix = Math.abs(dx) < 1e-12 ? 1e30 : size / Math.abs(dx), iy = Math.abs(dy) < 1e-12 ? 1e30 : size / Math.abs(dy), iz = Math.abs(dz) < 1e-12 ? 1e30 : size / Math.abs(dz);
        double tx = ix > 1e29 ? 1e30 : ((x + (sx > 0 ? 1 : 0)) * size - a.x) / dx, ty = iy > 1e29 ? 1e30 : ((y + (sy > 0 ? 1 : 0)) * size - a.y) / dy, tz = iz > 1e29 ? 1e30 : ((z + (sz > 0 ? 1 : 0)) * size - a.z) / dz;
        double best = 2; int face = -1, hit = -1;
        for (double t = in; t <= out && t <= best; ) {
            int[] l = cells.get(key(x, y, z));
            if (l != null) for (int i : l) {
                AABB q = boxes[i]; double lo = 0, hi = 1; int f = -1; boolean miss = false;
                for (int k = 0; k < 3 && !miss; k++) {
                    double p = k == 0 ? a.x : k == 1 ? a.y : a.z, d = k == 0 ? dx : k == 1 ? dy : dz, min = (k == 0 ? q.minX : k == 1 ? q.minY : q.minZ) + shrink, max = (k == 0 ? q.maxX : k == 1 ? q.maxY : q.maxZ) - shrink;
                    if (min > max) { miss = true; break; }
                    if (Math.abs(d) < 1e-12) { miss = p <= min || p >= max; continue; }
                    double u = (min - p) / d, v = (max - p) / d;
                    if (Math.min(u, v) > lo) { lo = Math.min(u, v); f = k * 2 + (d > 0 ? 0 : 1); }
                    hi = Math.min(hi, Math.max(u, v)); miss = lo >= hi;
                }
                if (!miss && lo < best) { best = lo; face = f; hit = i; }
            }
            if (tx <= ty && tx <= tz) { t = tx; tx += ix; x += sx; } else if (ty <= tz) { t = ty; ty += iy; y += sy; } else { t = tz; tz += iz; z += sz; }
        }
        if (hit < 0) return null;
        Direction side = switch (face) { case 0 -> Direction.WEST; case 1 -> Direction.EAST; case 2 -> Direction.DOWN; case 3 -> Direction.UP; case 4 -> Direction.NORTH; case 5 -> Direction.SOUTH; default -> null; };
        return new SolidHit(new Vec3(a.x + dx * best, a.y + dy * best, a.z + dz * best), side, best, boxes[hit]);
    }
}
