package com.paintedprophunt.render.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.paintedprophunt.render.FaceGeo;
import com.paintedprophunt.render.mixin.SpriteCoordinateExpanderAccessor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SpriteCoordinateExpander;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Buffer source that a real renderer draws into. Nothing reaches the screen: every model cube and loose quad becomes faces of a Shape and
 * their positions in a Pose. Unknown faces are learnt on the way. Glow, text, armour, beams and the like are ignored. Render thread only.
 */
public final class Capture implements MultiBufferSource {
    public static Capture active;
    private static int serial;

    /** What matters about a render type. Its fields are not public, so they are read once from its description. */
    record Tex(boolean skip, boolean translucent, boolean noCull, ResourceLocation id, String name) {
        private static final Map<RenderType, Tex> CACHE = new WeakHashMap<>();
        private static final Pattern NAME = Pattern.compile("^RenderType\\[([a-z_0-9]+)"), IMAGE = Pattern.compile("texture\\[Optional\\[([a-z0-9_.:/-]+)]");
        private static final List<String> SKIP = List.of("eyes", "energy_swirl", "glint", "leash", "lightning", "text", "beacon_beam", "water_mask", "dragon", "outline", "line", "shadow", "crumbling", "debug", "emissive", "armor", "gui", "clouds");
        static Tex of(RenderType t) {
            return CACHE.computeIfAbsent(t, k -> {
                String s = k.toString(); Matcher n = NAME.matcher(s), i = IMAGE.matcher(s); String name = n.find() ? n.group(1) : s;
                boolean skip = k.mode() != com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS || SKIP.stream().anyMatch(name::contains);
                return new Tex(skip, name.contains("translucent") || name.equals("breeze_wind"), s.contains("cull[false]") || s.contains("no_cull") || name.equals("entity_translucent"), i.find() ? ResourceLocation.parse(i.group(1)) : null, name);
            });
        }
    }
    private record Merge(Object cube, Object texture) {}

    private final Shape shape; private final int part; private final Shape.Pose out; private final String prefix;
    private int rawCount; private final List<Sink> sinks = new java.util.ArrayList<>();
    /** PLAIN: no texture is looked at. SKIN: the source colours are kept as the base under the paint. */
    enum Source { MASK, PLAIN, SKIN }
    private final Source source;

    private Capture(Shape shape, int part, String prefix, Shape.Pose out, Source source) { this.source = source; this.shape = shape; this.part = part; this.prefix = prefix; this.out = out; serial++; }

    /** Runs a renderer and collects what it draws. prefix goes in front of learnt names (part offset of block entities, else empty). */
    static void run(Shape shape, int part, String prefix, Shape.Pose out, Source source, java.util.function.Consumer<MultiBufferSource> draw) {
        Capture old = active; Capture c = new Capture(shape, part, prefix, out, source);
        active = c;
        try { draw.accept(c); for (Sink s : c.sinks) if (s.n == 4) s.flush(); } finally { active = old; }
        shape.settle();
    }

    @Override public VertexConsumer getBuffer(RenderType t) { Sink s = new Sink(Tex.of(t)); if (!s.tex.skip) sinks.add(s); return s; }

    /** Called by the cube mixin. False when the buffer is somebody else's. */
    public boolean cube(CubeInfo ci, PoseStack.Pose pose, VertexConsumer buffer) {
        TextureAtlasSprite sprite = null;
        while (buffer instanceof SpriteCoordinateExpander) { var a = (SpriteCoordinateExpanderAccessor) buffer; sprite = a.getSprite(); buffer = a.getDelegate(); }
        if (!(buffer instanceof Sink s)) return false;
        if (s.tex.skip || ci.faces.isEmpty() || ci.name.contains("armor") && !ci.name.startsWith("armor_stand/")) return true;
        Matrix4f m = pose.pose(); Vector3f v = new Vector3f();
        if (ci.stamp != serial) { ci.stamp = serial; ci.uses = 0; }
        int[] slots = shape.cubes.get(part).computeIfAbsent(ci, k -> new int[0]);
        // the same cube at the same place again is another texture layer over it, not another surface
        Vector3f[] first = ci.faces.getFirst().p();
        for (int u = 0; u < ci.uses; u++) {
            boolean same = true; int rot = shape.faces.get(slots[u]).rot;
            for (int c = 0; c < 3 && same; c++) { m.transformPosition(first[c + rot & 3], v); int i = slots[u] * 12 + c * 3; same = Math.abs(out.p[i] - v.x) + Math.abs(out.p[i + 1] - v.y) + Math.abs(out.p[i + 2] - v.z) < 1e-5f; }
            if (!same) continue;
            if (shape.firstMerge(new Merge(ci, sprite != null ? sprite : s.tex.id))) for (int i = 0; i < ci.faces.size(); i++) {
                Shape.Face f = shape.faces.get(slots[u] + i); if (f.mask != null) { Shape.Face t = new Shape.Face("", f.w, f.h, f.layer); texture(t, turned(ci.faces.get(i).uv(), f.rot), sprite, s.tex); shape.merge(f, t.mask); }
            }
            return true;
        }
        int use = ci.uses++;
        if (use >= slots.length) { slots = Arrays.copyOf(slots, use + 1); slots[use] = learn(ci, use, sprite, s.tex, pose); shape.cubes.get(part).put(ci, slots); }
        int f = slots[use]; out.size(shape.faces.size());
        for (CubeInfo.Face face : ci.faces) {
            int rot = shape.faces.get(f).rot;
            for (int c = 0; c < 4; c++) { m.transformPosition(face.p()[c + rot & 3], v); out.set(f, c, v.x, v.y, v.z); }
            pose.transformNormal(face.normal().x, face.normal().y, face.normal().z, v); out.normal(f++, v.x, v.y, v.z);
        }
        return true;
    }

    /**
     * Upright faces of the resting form get canvases that stand upright, whichever way the model was built (chests are upside down). Tops and
     * bottoms keep the model's own direction, because up there "upright" would depend on the facing.
     */
    private int upright(CubeInfo.Face c, PoseStack.Pose pose) {
        if (out != shape.rest) return 0;
        Vector3f[] v = new Vector3f[4]; for (int i = 0; i < 4; i++) v[i] = pose.pose().transformPosition(c.p()[i], new Vector3f());
        Vector3f n = FaceGeo.normal(v); return Math.abs(n.y) > .75f ? 0 : FaceGeo.topLeft(v, n);
    }
    private static float[] turned(float[] uv, int rot) { if (rot == 0) return uv; float[] o = new float[8]; for (int i = 0; i < 8; i++) o[i] = uv[i + rot * 2 & 7]; return o; }

    private int learn(CubeInfo ci, int use, TextureAtlasSprite sprite, Tex t, PoseStack.Pose pose) {
        int first = shape.faces.size(); boolean solid = true;
        for (CubeInfo.Face c : ci.faces) {
            int rot = upright(c, pose), w = rot % 2 == 0 ? c.w() : c.h(), h = rot % 2 == 0 ? c.h() : c.w();
            Shape.Face f = new Shape.Face(prefix + ci.name + "/" + c.dir().getSerializedName() + "/" + w + "x" + h + (use > 0 ? "~" + use : ""), w, h, t.translucent ? Shape.ENTITY_TRANSLUCENT : Shape.ENTITY);
            f.rot = rot; texture(f, turned(c.uv(), rot), sprite, t); solid &= f.mask == null && f.alpha == null; shape.add(f);
        }
        if (t.noCull && !ci.flat && !(ci.closed && solid)) for (int i = first; i < shape.faces.size(); i++) shape.faces.get(i).twoSided = true;
        return first;
    }

    private void texture(Shape.Face f, float[] uv, TextureAtlasSprite sprite, Tex t) {
        if (source == Source.PLAIN) return;
        Pix p = sprite != null ? Pix.of(sprite) : TextureAtlas.LOCATION_BLOCKS.equals(t.id) ? null : Pix.of(t.id);
        apply(f, p, uv, t.translucent);
        if (source == Source.SKIN && p != null) { f.base = new int[f.w * f.h]; for (int i = 0; i < f.base.length; i++) f.base[i] = 0xFF000000 | pixel(p, uv, (i % f.w + .5f) / f.w, (i / f.w + .5f) / f.h); }
    }

    /** Opacity of the source on the paint grid. uv: canvas corners a, b, c, d. */
    static void apply(Shape.Face f, Pix p, float[] uv, boolean translucent) {
        if (p == null) return;
        BitSet mask = new BitSet(f.w * f.h); byte[] alpha = translucent ? new byte[f.w * f.h] : null; boolean partial = false;
        for (int y = 0; y < f.h; y++) for (int x = 0; x < f.w; x++) {
            int a = pixel(p, uv, (x + .5f) / f.w, (y + .5f) / f.h) >>> 24;
            if (a >= 26) mask.set(y * f.w + x);
            if (alpha != null) { alpha[y * f.w + x] = (byte) a; partial |= a < 250; }
        }
        f.mask = mask.cardinality() == f.w * f.h ? null : mask;
        if (partial) f.alpha = alpha;
    }
    static int pixel(Pix p, float[] uv, float s, float t) {
        float a = (1 - s) * (1 - t), b = (1 - s) * t, c = s * t, d = s * (1 - t);
        return p.at(uv[0] * a + uv[2] * b + uv[4] * c + uv[6] * d, uv[1] * a + uv[3] * b + uv[5] * c + uv[7] * d);
    }

    /** Loose quads: block models on mobs (mushrooms, a pumpkin head), portals. They keep the order they are drawn in. */
    private void quad(Vector3f[] v, float[] uv, TextureAtlasSprite sprite, Tex t) {
        Vector3f n = FaceGeo.normal(v);
        if (n.lengthSquared() < .5f) return;
        int k = rawCount++; int[] known = shape.raw.get(part);
        if (k >= known.length) {
            int w = FaceGeo.side(v[1].distance(v[2]), 0), h = FaceGeo.side(v[0].distance(v[1]), 0);
            Shape.Face f = new Shape.Face(prefix + "quad/" + k + "/" + w + "x" + h, w, h, t.translucent ? Shape.ENTITY_TRANSLUCENT : Shape.ENTITY);
            f.twoSided = t.noCull;
            if (sprite != null || t.id != null && !TextureAtlas.LOCATION_BLOCKS.equals(t.id)) texture(f, uv, sprite, t);
            known = Arrays.copyOf(known, k + 1); known[k] = shape.add(f); shape.raw.set(part, known);
        }
        out.size(shape.faces.size());
        for (int i = 0; i < 4; i++) out.set(known[k], i, v[i].x, v[i].y, v[i].z);
        out.normal(known[k], n.x, n.y, n.z);
    }

    final class Sink implements VertexConsumer {
        final Tex tex; private final Vector3f[] v = new Vector3f[4]; private final float[] uv = new float[8]; private int n;
        Sink(Tex t) { tex = t; }
        @Override public VertexConsumer addVertex(float x, float y, float z) {
            if (tex.skip) return this;
            if (n == 4) flush(); // the fourth vertex is complete when the next one starts, or at the normal
            v[n++] = new Vector3f(x, y, z); return this;
        }
        private void flush() { n = 0; quad(v.clone(), uv.clone(), null, tex); }
        @Override public VertexConsumer setUv(float a, float b) { if (n > 0) { uv[n * 2 - 2] = a; uv[n * 2 - 1] = b; } return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv1(int a, int b) { return this; }
        @Override public VertexConsumer setUv2(int a, int b) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { if (n == 4) flush(); return this; }
        @Override public void putBulkData(PoseStack.Pose pose, BakedQuad q, float r, float g, float b, float a, int light, int overlay) { baked(pose, q); }
        @Override public void putBulkData(PoseStack.Pose pose, BakedQuad q, float[] shade, float r, float g, float b, float a, int[] light, int overlay, boolean colour) { baked(pose, q); }
        private void baked(PoseStack.Pose pose, BakedQuad q) {
            if (tex.skip) return;
            int[] d = q.getVertices(); int stride = d.length / 4; TextureAtlasSprite s = q.getSprite();
            for (int i = 0; i < 4; i++) {
                v[i] = pose.pose().transformPosition(Float.intBitsToFloat(d[i * stride]), Float.intBitsToFloat(d[i * stride + 1]), Float.intBitsToFloat(d[i * stride + 2]), new Vector3f());
                uv[i * 2] = (Float.intBitsToFloat(d[i * stride + 4]) - s.getU0()) / (s.getU1() - s.getU0()); uv[i * 2 + 1] = (Float.intBitsToFloat(d[i * stride + 5]) - s.getV0()) / (s.getV1() - s.getV0());
            }
            quad(v.clone(), uv.clone(), s, tex);
        }
    }
}
