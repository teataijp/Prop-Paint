package com.paintedprophunt.scenery;

import com.paintedprophunt.api.MapService.Canvas;
import com.paintedprophunt.map.Dims;
import com.paintedprophunt.map.Manifest;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The scenery that stands right now, per side and game level. Placed by the map module on the server, by the network on a client. */
public final class Scenery {
    private Scenery() {}
    public static final int DESK = 0, ARENA = 1;
    /** One level's scenery in world coordinates. version tells two placements apart. */
    public record Placed(int version, Decor decor, Solids solids) {}
    private static final Placed EMPTY = new Placed(0, Decor.NONE, Solids.NONE);
    private static final Placed[] SERVER = {EMPTY, EMPTY}, CLIENT = {EMPTY, EMPTY};
    private static int serial;

    public static Placed at(Level l) {
        if (l == null) return EMPTY;
        int kind = l.dimension() == Dims.ARENA ? ARENA : l.dimension() == Dims.DESK ? DESK : -1;
        return kind < 0 ? EMPTY : at(kind, l.isClientSide);
    }
    public static Placed at(int kind, boolean client) { return (client ? CLIENT : SERVER)[kind]; }

    /** Server thread. Clients learn of it within a tick. */
    public static void place(int kind, Decor d) { SERVER[kind] = placed(++serial, d); SceneryNet.changed(kind); }
    public static void clear(int kind) { if (SERVER[kind] != EMPTY) { SERVER[kind] = EMPTY; SceneryNet.changed(kind); } }
    /** Client thread. */
    public static void show(int kind, int version, Decor d) { CLIENT[kind] = d.empty() ? EMPTY : placed(version, d); }
    private static Placed placed(int version, Decor d) { return new Placed(version, d, d.pieces().isEmpty() ? Solids.NONE : new Solids(Bake.solids(d))); }

    /** Same boxes for checks before anything stands. */
    public static Solids solids(Decor d) { return new Solids(Bake.solids(d)); }

    // ---- checks a map has to pass

    public static final int MAX_QUADS = 150_000, MAX_MOVING = 12_000, MAX_SOLIDS = 20_000;

    /** Adds a sentence for every problem that needs the mesh files to be seen. */
    public static void check(Decor d, Manifest.Box bounds, List<String> bad) {
        Map<String, Integer> refused = new HashMap<>(); long quads = 0, moving = 0; int i = 0, before = bad.size();
        for (Decor.Piece p : d.pieces()) {
            String at = "scenery[" + i++ + "] (" + p.mesh() + ")"; Meshes.Head h = Meshes.head(p.mesh());
            if (h.mesh() == null) { if (refused.merge(p.mesh(), 1, Integer::sum) == 1) bad.add(at + ": the mesh " + h.problem()); continue; }
            quads += h.mesh().quads(); if (!p.sway().still()) moving += h.mesh().quads();
            String why = p.solid() && !h.mesh().collision().isEmpty() ? Bake.moving(p) : null; if (why != null) bad.add(at + " " + why);
        }
        if (quads > MAX_QUADS) bad.add("scenery has " + quads + " quads in total, the limit is " + MAX_QUADS);
        if (moving > MAX_MOVING) bad.add("moving scenery has " + moving + " quads in total, the limit is " + MAX_MOVING + ", they are computed anew in every frame");
        for (Canvas c : d.canvases()) {
            int[] s = Meshes.size(c.texture()); int w = (int) Math.round(c.w() * 16), h = (int) Math.round(c.h() * 16);
            if (s == null) bad.add("canvas " + c.id() + ": the picture assets/paintedprophunt/" + c.texture().getPath() + " is missing or not a PNG");
            else if (s[0] != w || s[1] != h) bad.add("canvas " + c.id() + ": the picture is " + s[0] + "x" + s[1] + " pixels, " + c.w() + "x" + c.h() + " blocks need " + w + "x" + h + " (16 per block)");
        }
        if (bad.size() == before && !d.pieces().isEmpty()) { int n = Bake.solids(d).size(); if (n > MAX_SOLIDS) bad.add("scenery has " + n + " collision boxes after turning, the limit is " + MAX_SOLIDS + ". Turn big meshes by quarter turns, or give copies \"solid\": false"); }
    }

    static List<AABB> in(Level l, AABB box) { return at(l).solids.in(box); }
    static com.paintedprophunt.api.MapService.SolidHit clip(Level l, Vec3 a, Vec3 b, double shrink) { return at(l).solids.clip(a, b, shrink); }
}
