package com.paintedprophunt.scenery;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One mesh file, format in docs/SCENERY.md. Read as a stream, because meshes are long lists of numbers. Without geometry only what the server
 * needs is kept; everything is checked either way, so a mesh that loads on the server loads on a client.
 */
public record MeshFile(List<Group> groups, List<AABB> collision, int quads, AABB bounds) {
    public static final int MAX_QUADS = 6000, MAX_BOXES = 256;
    static final double REACH = 96;
    public enum Mode { SOLID, CUTOUT, TRANSLUCENT, GLOW }
    /** vertices: x y z u v nx ny nz, 4 vertices per quad. shade: baked shadow per vertex, or null. */
    public record Group(ResourceLocation texture, Mode mode, boolean smooth, float[] vertices, float[] shade) { public int quads() { return vertices.length / 32; } }

    /** What is wrong with the file, in one sentence for its author. */
    public static final class Bad extends IOException { Bad(String s) { super(s); } }

    public static MeshFile read(Reader in, boolean geometry) throws IOException {
        List<Group> groups = new ArrayList<>(); List<AABB> boxes = new ArrayList<>(); float[] lim = {9e9f, 9e9f, 9e9f, -9e9f, -9e9f, -9e9f}; int[] quads = {0};
        try (JsonReader r = new JsonReader(in)) {
            r.beginObject();
            while (r.hasNext()) {
                String k = r.nextName();
                switch (k) {
                    case "groups" -> { r.beginArray(); while (r.hasNext()) groups.add(group(r, groups.size(), geometry, lim, quads)); r.endArray(); }
                    case "collision" -> { r.beginArray(); while (r.hasNext()) boxes.add(box(r, boxes.size())); r.endArray(); }
                    default -> { if (!k.startsWith("_")) throw new Bad(k + " is not a known field"); r.skipValue(); }
                }
            }
            r.endObject();
        } catch (IllegalStateException | NumberFormatException | com.google.gson.stream.MalformedJsonException e) { throw new Bad("is not valid: " + e.getMessage()); }
        if (groups.isEmpty()) throw new Bad("has no groups");
        if (quads[0] > MAX_QUADS) throw new Bad("has " + quads[0] + " quads, the limit is " + MAX_QUADS);
        if (boxes.size() > MAX_BOXES) throw new Bad("has " + boxes.size() + " collision boxes, the limit is " + MAX_BOXES);
        return new MeshFile(List.copyOf(groups), List.copyOf(boxes), quads[0], new AABB(lim[0], lim[1], lim[2], lim[3], lim[4], lim[5]));
    }

    private static Group group(JsonReader r, int index, boolean geometry, float[] lim, int[] quads) throws IOException {
        String at = "groups[" + index + "]"; ResourceLocation tex = null; Mode mode = null; boolean smooth = false; FloatArrayList v = null, shade = null;
        r.beginObject();
        while (r.hasNext()) {
            String k = r.nextName();
            switch (k) {
                case "texture" -> { String s = r.nextString(); tex = ResourceLocation.tryParse(s); if (tex == null || s.indexOf(':') < 1) throw new Bad(at + ".texture \"" + s + "\" must look like paintedprophunt:scenery/map/file"); }
                case "mode" -> { String s = r.nextString(); for (Mode m : Mode.values()) if (m.name().toLowerCase(Locale.ROOT).equals(s)) mode = m; if (mode == null) throw new Bad(at + ".mode \"" + s + "\" must be solid, cutout, translucent or glow"); }
                case "smooth" -> smooth = r.nextBoolean();
                case "vertices" -> v = numbers(r);
                case "shade" -> { if (r.peek() == JsonToken.NULL) r.nextNull(); else shade = numbers(r); }
                default -> { if (!k.startsWith("_")) throw new Bad(at + "." + k + " is not a known field"); r.skipValue(); }
            }
        }
        r.endObject();
        if (tex == null) throw new Bad(at + ".texture is missing");
        if (v == null || v.isEmpty()) throw new Bad(at + ".vertices is missing or empty");
        if (v.size() % 32 != 0) throw new Bad(at + ".vertices has " + v.size() + " numbers, quads need 32 each (4 vertices of x y z u v nx ny nz)");
        if (shade != null && shade.size() != v.size() / 8) throw new Bad(at + ".shade has " + shade.size() + " numbers, one per vertex would be " + v.size() / 8);
        for (int i = 0; i < v.size(); i += 8) {
            for (int a = 0; a < 3; a++) {
                float p = v.getFloat(i + a);
                if (!(Math.abs(p) <= REACH)) throw new Bad(at + " vertex " + i / 8 + " lies at " + p + ", the limit is " + (int) REACH + " blocks from the origin");
                lim[a] = Math.min(lim[a], p); lim[a + 3] = Math.max(lim[a + 3], p);
            }
            float s = v.getFloat(i + 3), t = v.getFloat(i + 4), nx = v.getFloat(i + 5), ny = v.getFloat(i + 6), nz = v.getFloat(i + 7), n = nx * nx + ny * ny + nz * nz;
            if (!(s >= -.01f && s <= 1.01f && t >= -.01f && t <= 1.01f)) throw new Bad(at + " vertex " + i / 8 + " has the texture coordinate " + s + " " + t + ", it must be between 0 and 1");
            if (!(n > .25f && n < 4)) throw new Bad(at + " vertex " + i / 8 + " has no usable normal");
        }
        if (shade != null) for (int i = 0; i < shade.size(); i++) if (!(shade.getFloat(i) >= 0 && shade.getFloat(i) <= 1)) throw new Bad(at + ".shade must be between 0 and 1");
        quads[0] += v.size() / 32;
        return new Group(tex, mode == null ? Mode.SOLID : mode, smooth, geometry ? v.toFloatArray() : new float[0], geometry && shade != null ? shade.toFloatArray() : null);
    }

    private static FloatArrayList numbers(JsonReader r) throws IOException {
        FloatArrayList l = new FloatArrayList(4096); r.beginArray();
        while (r.hasNext()) { l.add((float) r.nextDouble()); if (l.size() > MAX_QUADS * 32) throw new Bad("has more than " + MAX_QUADS + " quads"); }
        r.endArray(); return l;
    }

    private static AABB box(JsonReader r, int index) throws IOException {
        double[] v = new double[6]; int n = 0; r.beginArray(); while (r.hasNext()) { double d = r.nextDouble(); if (n < 6) v[n] = d; n++; } r.endArray();
        if (n != 6) throw new Bad("collision[" + index + "] needs six numbers");
        for (int a = 0; a < 3; a++) if (!(v[a] < v[a + 3] && v[a] >= -REACH && v[a + 3] <= REACH)) throw new Bad("collision[" + index + "] must go from the low to the high corner, at most " + (int) REACH + " blocks from the origin");
        return new AABB(v[0], v[1], v[2], v[3], v[4], v[5]);
    }
}
