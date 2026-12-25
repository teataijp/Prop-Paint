package com.paintedprophunt.scenery.client;

import com.paintedprophunt.scenery.Letters;
import com.paintedprophunt.scenery.MeshFile;
import com.paintedprophunt.scenery.MeshFile.Mode;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Geometry ready for drawing and for lines. Shared by all copies of a mesh. */
final class Model {
    /** texture null = white. v: x y z u v nx ny nz per vertex; shade per vertex or null; colour per quad or null. */
    record Part(ResourceLocation texture, Mode mode, float[] v, float[] shade, int[] colour) { int quads() { return v.length / 32; } }
    static final Model EMPTY = new Model(List.of());
    /** Longest edge without a vertex to catch the light, in blocks. */
    private static final float EDGE = 2;

    final List<Part> parts; final int quads;
    final float[] lim = {9e9f, 9e9f, 9e9f, -9e9f, -9e9f, -9e9f};
    /** Quads of all parts in a row. */
    final Bvh tree;
    private final int[] start;
    private final Map<Float, List<Part>> fine = new HashMap<>();

    private Model(List<Part> parts) {
        this.parts = parts; start = new int[parts.size() + 1]; int n = 0;
        for (int i = 0; i < parts.size(); i++) start[i + 1] = n += parts.get(i).quads();
        quads = n; float[] boxes = new float[n * 6]; int b = 0;
        for (Part p : parts) for (int q = 0; q < p.v.length; q += 32, b += 6) for (int a = 0; a < 3; a++) {
            float lo = Math.min(Math.min(p.v[q + a], p.v[q + 8 + a]), Math.min(p.v[q + 16 + a], p.v[q + 24 + a])), hi = Math.max(Math.max(p.v[q + a], p.v[q + 8 + a]), Math.max(p.v[q + 16 + a], p.v[q + 24 + a]));
            boxes[b + a] = lo; boxes[b + a + 3] = hi; lim[a] = Math.min(lim[a], lo); lim[a + 3] = Math.max(lim[a + 3], hi);
        }
        tree = new Bvh(boxes);
    }

    static Model of(MeshFile f) {
        List<Part> l = new ArrayList<>();
        for (MeshFile.Group g : f.groups()) {
            float[] v = g.vertices().clone();
            for (int q = 0; q < v.length; q += 32) {
                // the diagonals span the face, also when one side of it is a point
                float ax = v[q + 16] - v[q], ay = v[q + 17] - v[q + 1], az = v[q + 18] - v[q + 2], bx = v[q + 24] - v[q + 8], by = v[q + 25] - v[q + 9], bz = v[q + 26] - v[q + 10];
                float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, n = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                for (int i = q; i < q + 32; i += 8) {
                    float x = v[i + 5], y = v[i + 6], z = v[i + 7], k = 1 / (float) Math.sqrt(x * x + y * y + z * z);
                    if (!g.smooth() && n > 1e-9f) { x = nx; y = ny; z = nz; k = 1 / n; }
                    v[i + 5] = x * k; v[i + 6] = y * k; v[i + 7] = z * k;
                }
            }
            l.add(new Part(g.texture().withPath("textures/" + g.texture().getPath() + ".png"), g.mode(), v, g.shade(), null));
        }
        return new Model(List.copyOf(l));
    }
    static Model of(Letters.Solid s, boolean glow) { return new Model(List.of(new Part(null, glow ? Mode.GLOW : Mode.SOLID, s.vertices(), null, s.colours()))); }

    int part(int quad) { int i = 0; while (quad >= start[i + 1]) i++; return i; }
    int inPart(int quad, int part) { return quad - start[part]; }

    /** Parts with long faces cut, so that light and shadow can change along them when the mesh is drawn this large. */
    synchronized List<Part> lit(float scale) { return fine.computeIfAbsent(scale, s -> parts.stream().map(p -> p.mode == Mode.GLOW ? p : cut(p, EDGE / s)).toList()); }

    private static Part cut(Part p, float edge) {
        boolean any = false; for (int q = 0; q < p.v.length && !any; q += 32) any = steps(p.v, q, 0, 8, 24, 16, edge) > 1 || steps(p.v, q, 0, 24, 8, 16, edge) > 1;
        if (!any) return p;
        FloatArrayList v = new FloatArrayList(p.v.length * 2), shade = p.shade == null ? null : new FloatArrayList(); IntArrayList c = p.colour == null ? null : new IntArrayList();
        for (int q = 0; q < p.v.length; q += 32) {
            int n = steps(p.v, q, 0, 8, 24, 16, edge), m = steps(p.v, q, 0, 24, 8, 16, edge);
            for (int i = 0; i < n; i++) for (int j = 0; j < m; j++) {
                for (int k = 0; k < 4; k++) { float s = (i + (k == 1 || k == 2 ? 1f : 0)) / n, t = (j + (k >= 2 ? 1f : 0)) / m; for (int e = 0; e < 8; e++) v.add(mix(p.v, q + e, 8, s, t)); if (shade != null) shade.add(mix(p.shade, q / 8, 1, s, t)); }
                if (c != null) c.add(p.colour[q / 32]);
            }
        }
        return new Part(p.texture, p.mode, v.toFloatArray(), shade == null ? null : shade.toFloatArray(), c == null ? null : c.toIntArray());
    }
    /** s runs from vertex 0 to 1, t from vertex 0 to 3. */
    private static float mix(float[] v, int at, int step, float s, float t) { return (v[at] * (1 - s) + v[at + step] * s) * (1 - t) + (v[at + 3 * step] * (1 - s) + v[at + 2 * step] * s) * t; }
    private static int steps(float[] v, int q, int a, int b, int c, int d, float edge) { return Math.clamp((int) Math.ceil(Math.max(length(v, q + a, q + b), length(v, q + c, q + d)) / edge - .01f), 1, 64); }
    private static float length(float[] v, int a, int b) { float x = v[a] - v[b], y = v[a + 1] - v[b + 1], z = v[a + 2] - v[b + 2]; return (float) Math.sqrt(x * x + y * y + z * z); }
}
