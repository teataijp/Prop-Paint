package com.paintedprophunt.scenery.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.paintedprophunt.api.MapService.Canvas;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.scenery.Decor;
import com.paintedprophunt.scenery.MeshFile.Mode;
import com.paintedprophunt.scenery.Scenery;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** The scenery of the level the player is in, as it lies on the graphics card. Built when level or placement change, closed afterwards. */
final class World {
    final Scenery.Placed placed; final ClientLevel level;
    private final BlockPos origin;
    private final List<Item> all = new ArrayList<>();
    private final List<Item.Solid> moving = new ArrayList<>();
    private final Map<Item, List<Batch.Slot>> slots = new HashMap<>(); private final Map<Batch.Slot, Batch> home = new HashMap<>();
    private record Look(ResourceLocation texture, Mode mode, boolean flush) {}
    private final Map<Look, Batch> batches = new LinkedHashMap<>();
    private final Map<Look, RenderType> types = new HashMap<>();
    private final Map<ResourceLocation, Tex> textures = new HashMap<>();
    private final Tex white = Tex.open(null);
    private final Map<Look, ByteBufferBuilder> memory = new HashMap<>();
    private final ByteBufferBuilder scratch = new ByteBufferBuilder(1 << 16);
    private final Picker picker = new Picker(textures);
    private final Bvh still; private final List<Item> stillItems = new ArrayList<>();
    final VertexFormat format;
    /** For the statistics: quads in the last frame, time spent in it on this thread, bakes since the start. */
    int quads, baked, waiting; long nanos;

    World(Scenery.Placed p, ClientLevel l, Function<String, Model> meshes, Function<Decor.Text, Model> texts) {
        placed = p; level = l; format = layout(); Decor d = p.decor();
        for (Decor.Piece x : d.pieces()) all.add(new Item.Solid(meshes.apply(x.mesh()), x, null, 0));
        for (Decor.Text x : d.texts()) { boolean two = x.bothSides() && x.sway().still() && !x.billboard(); all.add(new Item.Solid(texts.apply(x), null, x, two ? 1 : 0)); if (two) all.add(new Item.Solid(texts.apply(x), null, x, -1)); }
        for (Canvas x : d.canvases()) all.add(new Item.Picture(x));
        Vec3 mid = all.isEmpty() ? Vec3.ZERO : all.getFirst().box.getCenter(); origin = BlockPos.containing(mid);
        all.sort(Comparator.comparingLong(i -> order(i.box.getCenter())));
        for (Item i : all) {
            for (Model.Part x : i.parts()) if (x.texture() != null) textures.computeIfAbsent(x.texture(), Tex::open);
            if (i instanceof Item.Solid s && s.moving()) { moving.add(s); continue; }
            stillItems.add(i); List<Batch.Slot> mine = new ArrayList<>();
            for (int k = 0; k < i.parts().size(); k++) {
                Model.Part x = i.parts().get(k); Look look = new Look(x.texture(), x.mode(), i instanceof Item.Picture);
                Batch b = batches.computeIfAbsent(look, q -> new Batch(type(q), q.mode == Mode.TRANSLUCENT, format)); Batch.Slot s = b.add(i, k, x.quads() * 4); mine.add(s); home.put(s, b);
            }
            slots.put(i, mine);
        }
        float[] boxes = new float[stillItems.size() * 6]; int k = 0;
        for (Item i : stillItems) for (double v : new double[]{i.box.minX, i.box.minY, i.box.minZ, i.box.maxX, i.box.maxY, i.box.maxZ}) boxes[k++] = (float) v;
        still = new Bvh(boxes); waiting = stillItems.size();
    }

    /** What a builder makes of the block layout right now. */
    static VertexFormat layout() {
        try (ByteBufferBuilder m = new ByteBufferBuilder(512)) {
            BufferBuilder b = new BufferBuilder(m, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            for (int i = 0; i < 4; i++) b.addVertex(i & 1, i >> 1, 0, -1, 0, 0, 0, 0, 0, 0, 1);
            try (MeshData d = b.buildOrThrow()) { return d.drawState().format(); }
        }
    }

    private Tex texture(ResourceLocation t) { return t == null ? white : textures.get(t); }
    private RenderType type(Look l) { return types.computeIfAbsent(l, k -> Types.of(texture(k.texture).id, k.mode, k.flush)); }

    /** Interleaved bits of the position in 8-block steps: a curve that visits neighbours one after the other. */
    private static long order(Vec3 v) { long r = 0; int x = Mth.floor(v.x / 8) & 1023, y = Mth.floor(v.y / 8) & 1023, z = Mth.floor(v.z / 8) & 1023; for (int i = 0; i < 10; i++) r |= (x >> i & 1L) << i * 3 | (z >> i & 1L) << i * 3 + 1 | (y >> i & 1L) << i * 3 + 2; return r; }

    // ---- light

    /** Light or blocks changed in these sections: whatever may show it is baked again. */
    void dirty(LongSet sections) {
        for (Item i : all) {
            if (i.stale) continue; AABB b = i.box;
            int x0 = Mth.floor(b.minX - 1.5) >> 4, y0 = Mth.floor(b.minY - 1.5) >> 4, z0 = Mth.floor(b.minZ - 1.5) >> 4, x1 = Mth.floor(b.maxX + 1.5) >> 4, y1 = Mth.floor(b.maxY + 1.5) >> 4, z1 = Mth.floor(b.maxZ + 1.5) >> 4;
            for (int x = x0; x <= x1 && !i.stale; x++) for (int y = y0; y <= y1 && !i.stale; y++) for (int z = z0; z <= z1 && !i.stale; z++) i.stale = sections.contains(SectionPos.asLong(x, y, z));
        }
    }
    void allStale() { for (Item i : all) i.stale = true; }

    private boolean loaded(Item i) { Vec3 c = i.box.getCenter(); return level.getChunkSource().hasChunk(Mth.floor(c.x) >> 4, Mth.floor(c.z) >> 4); }

    /** Bakes stale things for a while. False when everything must be built anew. */
    boolean bake(long budget) {
        long end = System.nanoTime() + budget; waiting = 0;
        for (Item i : stillItems) {
            if (!i.stale) continue;
            boolean fresh = slots.get(i).isEmpty() || !slots.get(i).getFirst().ready;
            if (fresh && !loaded(i)) { waiting++; continue; }
            if (System.nanoTime() > end) { waiting++; continue; }
            i.look(level); i.stale = false; baked++;
            for (Batch.Slot s : slots.get(i)) if (!home.get(s).write(s, level, origin, scratch)) return false;
            i.done();
        }
        return true;
    }

    // ---- drawing

    void pose(double seconds, Vec3 cam) { for (Item.Solid s : moving) s.move(seconds, cam); }

    void draw(boolean blended, Matrix4f view, Matrix4f projection, Frustum f, Vec3 cam, int phase) {
        for (var e : batches.entrySet()) if (e.getValue().blended == blended) quads += e.getValue().draw(view, projection, f, cam, origin, phase);
        if (moving.isEmpty()) return;
        Map<Look, BufferBuilder> open = null;
        for (Item.Solid s : moving) {
            if ((s.phases >> phase & 1) == 0 || !f.isVisible(s.box) || !loaded(s)) continue;
            boolean seen = false;
            for (int k = 0; k < s.parts().size(); k++) {
                Model.Part p = s.parts().get(k); if ((p.mode() == Mode.TRANSLUCENT) != blended) continue;
                if (!seen) { s.look(level); s.stale = false; seen = true; }
                if (open == null) open = new LinkedHashMap<>();
                Look look = new Look(p.texture(), p.mode(), false);
                s.write(k, level, cam, open.computeIfAbsent(look, q -> new BufferBuilder(memory.computeIfAbsent(q, z -> new ByteBufferBuilder(1 << 16)), VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK))); quads += p.quads();
            }
        }
        if (open != null) for (var e : open.entrySet()) { MeshData m = e.getValue().build(); if (m != null) type(e.getKey()).draw(m); }
    }

    // ---- lines

    ClientServices.Decor.Hit sample(Vec3 from, Vec3 dir, double reach, int phase) {
        picker.aim(from.x, from.y, from.z, dir.x, dir.y, dir.z, false); trace(reach, phase);
        return picker.distance < 0 ? null : new ClientServices.Decor.Hit(picker.distance, picker.colour);
    }
    boolean hides(double x, double y, double z, double dx, double dy, double dz, double len, int phase) { picker.aim(x, y, z, dx, dy, dz, true); return trace(len, phase) < 0; }

    private int linePhase; private final Bvh.Leaf items = this::item;
    private double item(int i, double max) { Item it = stillItems.get(i); return (it.phases >> linePhase & 1) == 0 || !it.faces(picker.x, picker.y, picker.z) ? max : it.trace(picker, max); }
    private double trace(double max, int phase) {
        linePhase = phase; max = still.trace(picker.x, picker.y, picker.z, picker.dx, picker.dy, picker.dz, max, items);
        for (int i = 0; i < moving.size() && max >= 0; i++) if ((moving.get(i).phases >> phase & 1) != 0) max = moving.get(i).trace(picker, max);
        return max;
    }

    int things() { return all.size(); }

    void close() { for (Batch b : batches.values()) b.close(); for (Tex t : textures.values()) t.release(); white.release(); for (ByteBufferBuilder m : memory.values()) m.close(); scratch.close(); batches.clear(); textures.clear(); memory.clear(); }
}
