package com.paintedprophunt.render.client;

import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.core.SurfaceId;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * All faces one appearance can show, with their place in the paint atlas. Block faces are known at once. Animated models may bring out a new
 * part later (a hidden limb, a puffed-up fish); it is appended, and version tells the textures to lay themselves out again.
 */
public final class Shape {
    /** Render layers. Block layers use block shading, entity layers the entity shader. */
    static final int SOLID = 0, CUTOUT = 1, MIPPED = 2, TRANSLUCENT = 3, ENTITY = 4, ENTITY_TRANSLUCENT = 5, LAYERS = 6;
    /** Render types for bodies in pictures; no face has them as its layer. */
    static final int PRESSED = 6, PRESSED_TRANSLUCENT = 7, TYPES = 8;

    static final class Face {
        final int id, w, h, layer; final String name;
        boolean twoSided, shade = true, glow; BitSet mask; byte[] alpha; int[] base;
        int x, y;
        /** Which of the source quad's corners is this canvas' top left. */
        int rot;
        Face(String name, int w, int h, int layer) { this.name = name; this.w = w; this.h = h; this.layer = layer; id = SurfaceId.of(name); }
        boolean opaque() { return mask == null; }
    }

    /** Corner positions a, b, c, d and normals of every face at one moment. */
    static final class Pose {
        float[] p = new float[0], n = new float[0]; final BitSet on = new BitSet();
        void size(int faces) { if (p.length < faces * 12) { p = Arrays.copyOf(p, faces * 16); n = Arrays.copyOf(n, faces * 4); } }
        void set(int f, int corner, float x, float y, float z) { int i = f * 12 + corner * 3; p[i] = x; p[i + 1] = y; p[i + 2] = z; }
        void normal(int f, float x, float y, float z) { n[f * 3] = x; n[f * 3 + 1] = y; n[f * 3 + 2] = z; on.set(f); }
        Vector3f corner(int f, int c) { int i = f * 12 + c * 3; return new Vector3f(p[i], p[i + 1], p[i + 2]); }
    }

    final List<Face> faces = new ArrayList<>();
    final Map<String, Integer> byName = new HashMap<>();
    private final Map<Integer, Integer> byId = new HashMap<>();
    /** First face index per drawn place of a cube, for each part of a multi-block object. */
    final List<Map<CubeInfo, int[]>> cubes = new ArrayList<>();
    final List<int[]> raw = new ArrayList<>();
    private final Set<Object> merged = new HashSet<>();
    final Pose rest = new Pose();
    /** Bounds of the rest pose around the origin, for culling. */
    float radius = 1, minY, maxY = 1;
    int atlasW = 1, atlasH = 1, version, ids;
    boolean mips, used[] = new boolean[LAYERS];
    private boolean dirty = true;
    private FormMesh mesh;

    Shape(int parts) { for (int i = 0; i < Math.max(1, parts); i++) { cubes.add(new IdentityHashMap<>()); raw.add(new int[0]); } }

    int add(Face f) {
        if (byId.putIfAbsent(f.id, faces.size()) != null) ids++; // reported by RenderDebug, never seen in vanilla
        byName.put(f.name, faces.size()); faces.add(f); used[f.layer] = true; dirty = true;
        rest.size(faces.size());
        return faces.size() - 1;
    }
    int index(int id) { return byId.getOrDefault(id, -1); }
    int collisions() { return ids; }

    /** A second texture drawn over the same face (villager robe, grass side): the face is visible where either is. */
    boolean firstMerge(Object key) { return merged.add(key); }
    void merge(Face f, BitSet mask) {
        if (f.mask == null) return;
        BitSet old = f.mask;
        if (mask == null) f.mask = null; else { BitSet m = (BitSet) old.clone(); m.or(mask); f.mask = m.cardinality() == f.w * f.h ? null : m; }
        dirty = true;
    }

    /** Lays out the atlas when faces have been added. Call before texture coordinates are used. */
    void settle() {
        if (!dirty) return;
        dirty = false; version++; mesh = null;
        int pad = mips ? 8 : 1, al = mips ? 8 : 1; long area = 0; int widest = 0;
        Integer[] order = new Integer[faces.size()];
        for (int i = 0; i < order.length; i++) { order[i] = i; Face f = faces.get(i); int w = cell(f.w, pad, al), h = cell(f.h, pad, al); area += (long) w * h; widest = Math.max(widest, w); }
        Arrays.sort(order, (a, b) -> { Face x = faces.get(a), y = faces.get(b); return x.h != y.h ? y.h - x.h : x.w != y.w ? y.w - x.w : a - b; });
        int width = Integer.highestOneBit(Math.max(16, Math.max(widest, (int) Math.ceil(Math.sqrt(area)))) * 2 - 1);
        int x = 0, y = 0, row = 0;
        for (int i : order) {
            Face f = faces.get(i); int w = cell(f.w, pad, al), h = cell(f.h, pad, al);
            if (x + w > width) { x = 0; y += row; row = 0; }
            f.x = x + pad; f.y = y + pad; x += w; row = Math.max(row, h);
        }
        atlasW = width; atlasH = Math.max(16, y + row + 15 & ~15);
        bounds();
    }
    static int cell(int side, int pad, int align) { return (side + align - 1) / align * align + 2 * pad; }

    private void bounds() {
        radius = .1f; minY = 9e9f; maxY = -9e9f;
        for (int f = rest.on.nextSetBit(0); f >= 0; f = rest.on.nextSetBit(f + 1)) for (int c = 0; c < 4; c++) {
            int i = f * 12 + c * 3; radius = Math.max(radius, Math.max(Math.abs(rest.p[i]), Math.abs(rest.p[i + 2]))); minY = Math.min(minY, rest.p[i + 1]); maxY = Math.max(maxY, rest.p[i + 1]);
        }
        if (maxY < minY) { minY = 0; maxY = .1f; }
    }

    FormMesh mesh() { settle(); if (mesh == null) mesh = mesh(rest, 0, 0, 0); return mesh; }

    FormMesh mesh(Pose p, double ox, double oy, double oz) {
        List<FormMesh.Surface> out = new ArrayList<>(p.on.cardinality());
        for (int i = p.on.nextSetBit(0); i >= 0; i = p.on.nextSetBit(i + 1)) {
            Face f = faces.get(i); int k = i * 12;
            Vector3f[] c = new Vector3f[4];
            for (int j = 0; j < 4; j++) c[j] = new Vector3f((float) (p.p[k + j * 3] + ox), (float) (p.p[k + j * 3 + 1] + oy), (float) (p.p[k + j * 3 + 2] + oz));
            out.add(new FormMesh.Surface(f.id, f.name, f.w, f.h, c[0], c[1], c[2], c[3], new Vector3f(p.n[i * 3], p.n[i * 3 + 1], p.n[i * 3 + 2]), f.twoSided, f.mask, f.base));
        }
        return new FormMesh(out);
    }
}
