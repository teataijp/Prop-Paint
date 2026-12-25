package com.paintedprophunt.map;

import com.paintedprophunt.map.Manifest.Box;
import com.paintedprophunt.map.Manifest.Spot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Arrays;
import java.util.List;
import java.util.function.IntPredicate;

/** Checks a manifest against its blocks: spawns have room, the waiting room is closed until release and open afterwards. */
public final class Geometry {
    private Geometry() {}
    /** Standing 1.5x seeker, and a hider at half size. */
    private static final double SEEKER_W = 0.9, SEEKER_H = 2.7, HIDER_W = 0.3, HIDER_H = 0.9;

    public static void check(Manifest m, Blueprint b, com.paintedprophunt.scenery.Solids solid, List<String> bad) {
        if (b.solidCells == 0) { bad.add("the build is empty"); return; }
        spots(m, b, solid, m.hiders(), "hider spawn", HIDER_W, HIDER_H, bad);
        spots(m, b, solid, m.seekers(), "seeker spawn", SEEKER_W, SEEKER_H, bad);
        spots(m, b, solid, m.conversions(), "conversion spot", SEEKER_W, SEEKER_H, bad);
        spots(m, b, solid, List.of(m.safe()), "safe point", SEEKER_W, SEEKER_H, bad);
        for (Spot s : m.seekers()) if (!m.waiting().has(s.pos(), 0)) bad.add("seeker spawn at " + Manifest.at(s.pos()) + " is not inside the waiting area");
        for (Spot s : m.hiders()) if (m.waiting().has(s.pos(), 0)) bad.add("hider spawn at " + Manifest.at(s.pos()) + " is inside the seekers' waiting area");
        for (Manifest.Door d : m.doors()) {
            if (d.motion().kind() == Manifest.Kind.SLIDE && d.region().sizeY() < 3) bad.add("door " + d.id() + " is " + d.region().sizeY() + " blocks high, seekers are 2.7 blocks tall and need 3");
            boolean any = false;
            for (BlockPos p : d.region().cells()) any |= !b.at(p).isAir();
            if (!any) bad.add("door " + d.id() + " has no blocks in its region, build it closed");
        }
        if (bad.isEmpty()) room(m, b, bad);
    }

    private static void spots(Manifest m, Blueprint b, com.paintedprophunt.scenery.Solids solid, List<Spot> l, String what, double w, double h, List<String> bad) {
        for (Spot s : l) {
            String at = what + " at " + Manifest.at(s.pos());
            if (!m.play().has(s.pos(), 0)) { bad.add(at + " is outside the play area"); continue; }
            for (Manifest.Region r : m.guarded()) if (r.box().has(s.pos(), 0)) bad.add(at + " is inside the protected region " + r.name());
            BlockPos hit = blocked(b, box(s.pos(), w, h));
            if (hit != null) { bad.add(at + " is inside a block (" + name(b.at(hit)) + " at " + hit.toShortString() + ")" + (h > 2 ? ", it needs 2.7 blocks of height" : "")); continue; }
            if (!solid.in(box(s.pos(), w, h)).isEmpty()) { bad.add(at + " is inside the collision of a mesh"); continue; }
            if (blocked(b, box(s.pos(), w, h).move(0, -0.6, 0)) == null && solid.in(box(s.pos(), w, h).move(0, -0.6, 0)).isEmpty()) bad.add(at + " floats, there is no floor below it");
        }
    }

    private static String name(BlockState s) { return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString(); }
    private static AABB box(Vec3 p, double w, double h) { return new AABB(p.x - w / 2, p.y, p.z - w / 2, p.x + w / 2, p.y + h, p.z + w / 2).deflate(1e-3); }
    private static VoxelShape shape(BlockState s) { return s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO); }

    private static BlockPos blocked(Blueprint b, AABB box) {
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY - 1, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ)))
            if (!b.at(p).isAir()) for (AABB a : shape(b.at(p)).toAabbs()) if (a.move(p.getX(), p.getY(), p.getZ()).intersects(box)) return p.immutable();
        return null;
    }

    /** Two floods from the seekers: where a body could go and what an eye could see. */
    private static void room(Manifest m, Blueprint b, List<String> bad) {
        byte[] walls = new byte[b.cells()];
        for (int i = 0; i < walls.length; i++) walls[i] = b.at(i).isAir() ? 0 : walls(b.at(i));
        int[] seekers = starts(b, m.seekers()), hiders = starts(b, m.hiders());
        Box w = m.waiting();
        int[] from = flood(b, seekers, walls, 0, i -> !has(w, b, i));
        if (from != null) { BlockPos p = b.pos(from[0]); bad.add("the waiting room is not closed: seekers can leave it at " + p.toShortString() + " before the doors open"); return; }
        boolean[] seen = new boolean[b.cells()];
        for (int h : hiders) seen[h] = true;
        spread(b, hiders, walls, 3, seen);
        int[] leak = flood(b, seekers, walls, 3, i -> seen[i]);
        if (leak != null) {
            int out = leak[0];
            for (int i = leak.length - 1; i >= 0; i--) if (!has(w, b, leak[i])) { out = leak[Math.min(i + 1, leak.length - 1)]; break; }
            bad.add("the waiting room has a view into the play area through " + name(b.at(out)) + " at " + b.pos(out).toShortString() + ", close it with full opaque blocks"); return;
        }
        for (Manifest.Door d : m.doors()) for (BlockPos p : d.region().cells()) walls[b.cell(p.getX(), p.getY(), p.getZ())] = 0;
        boolean[] goal = new boolean[b.cells()];
        for (int h : hiders) goal[h] = true;
        spread(b, hiders, walls, 0, goal);
        if (flood(b, seekers, walls, 0, i -> goal[i] && !has(w, b, i)) == null) bad.add("opening the doors does not connect the waiting room with the hider spawns");
    }

    private static boolean has(Box w, Blueprint b, int cell) { return w.has(b.pos(cell)); }
    private static int[] starts(Blueprint b, List<Spot> l) { return l.stream().mapToInt(s -> { BlockPos p = BlockPos.containing(s.pos().x, s.pos().y + 0.55, s.pos().z); return b.cell(p.getX(), Math.min(p.getY(), b.box.y1()), p.getZ()); }).toArray(); }

    /** Bits 0-2: the shape spans the whole cell across x, y, z, so nothing passes along that axis. Bit 3: hides everything behind it. */
    private static byte walls(BlockState s) {
        int f = s.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? 8 : 0;
        VoxelShape v = shape(s);
        if (v.isEmpty()) return (byte) f;
        AABB a = v.bounds();
        boolean x = a.minX < 0.01 && a.maxX > 0.99, y = a.minY < 0.01 && a.maxY > 0.99, z = a.minZ < 0.01 && a.maxZ > 0.99;
        return (byte) (f | (y && z ? 1 : 0) | (x && z ? 2 : 0) | (x && y ? 4 : 0));
    }

    private static boolean open(byte[] walls, int a, int c, Direction d, int mode) {
        if (mode == 3) return (walls[c] & 8) == 0;
        int bit = 1 << d.getAxis().ordinal();
        return ((walls[a] | walls[c]) & bit) == 0;
    }

    private static void spread(Blueprint b, int[] start, byte[] walls, int mode, boolean[] seen) { run(b, start, walls, mode, seen, null, i -> false); }

    /** Path from the first cell that matches back to a start, or null. mode 0 bodies, 3 sight. */
    private static int[] flood(Blueprint b, int[] start, byte[] walls, int mode, IntPredicate stop) {
        boolean[] seen = new boolean[b.cells()]; int[] parent = new int[b.cells()];
        for (int s : start) { seen[s] = true; parent[s] = -1; if (stop.test(s)) return new int[]{s}; }
        int end = run(b, start, walls, mode, seen, parent, stop);
        if (end < 0) return null;
        int n = 0; for (int i = end; i >= 0; i = parent[i]) n++;
        int[] path = new int[n]; for (int i = end, k = 0; i >= 0; i = parent[i]) path[k++] = i;
        return path;
    }

    private static int run(Blueprint b, int[] start, byte[] walls, int mode, boolean[] seen, int[] parent, IntPredicate stop) {
        int[] q = Arrays.copyOf(start, Math.max(1024, start.length)); int h = 0, t = start.length, sx = b.box.sizeX(), sz = b.box.sizeZ(), layer = sx * sz;
        while (h < t) {
            int c = q[h++], x = c % sx, z = c / sx % sz;
            for (Direction d : Direction.values()) {
                if (d == Direction.WEST && x == 0 || d == Direction.EAST && x == sx - 1 || d == Direction.NORTH && z == 0 || d == Direction.SOUTH && z == sz - 1) continue;
                int n = c + d.getStepX() + d.getStepZ() * sx + d.getStepY() * layer;
                if (n < 0 || n >= seen.length || seen[n] || !open(walls, c, n, d, mode)) continue;
                seen[n] = true; if (parent != null) parent[n] = c;
                if (stop.test(n)) return n;
                if (t == q.length) q = Arrays.copyOf(q, t * 2);
                q[t++] = n;
            }
        }
        return -1;
    }
}
