package com.paintedprophunt.render.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.render.BlockCanon;
import com.paintedprophunt.render.FaceGeo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.EnchantingTableBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** A block or multi-block object: its baked quads, plus what its block entity renderer draws. */
final class BlockForm extends Form {
    private static final Direction[] SIDES = Direction.values();
    /** One kept quad. tl: which vertex is the canvas' top left. */
    private record Quad(BakedQuad src, Direction side, int face, int tl) {}
    private static final class Part {
        BlockPos offset; BlockState state; BakedModel model; String prefix; final List<Quad> quads = new ArrayList<>(); BlockEntity entity; final Painted[] painted = new Painted[Shape.ENTITY];
        /** Quarter turns the state itself cannot express (planks, a lantern): the geometry is turned instead, so shape and paint still turn together. */
        int spin;
    }
    private final List<Part> parts = new ArrayList<>();
    private int paintedVersion = -1;

    /** models is the block model lookup, entities whether block entity renderers take part (not in the headless check). */
    BlockForm(Appearance a, Function<BlockState, BakedModel> models, boolean entities) {
        super(new Shape(a.parts().size()));
        BlockCanon anchor = BlockCanon.of(a.anchor(), a.turns());
        for (Appearance.Part ap : a.parts()) {
            Part p = new Part(); p.offset = ap.offset(); p.state = ap.state(); p.prefix = anchor.offset(ap.offset()); parts.add(p);
            p.spin = p.state.rotate(net.minecraft.world.level.block.Rotation.CLOCKWISE_90) == p.state ? a.turns() : 0;
            if (p.state.getRenderShape() == RenderShape.MODEL) { p.model = models.apply(p.state); quads(p, a.turns()); }
            if (entities) p.entity = entity(ap);
        }
        rest();
    }

    private void quads(Part p, int turns) {
        BlockCanon canon = BlockCanon.of(p.state, turns); RandomSource random = RandomSource.create(42);
        for (RenderType rt : p.model.getRenderTypes(p.state, random, ModelData.EMPTY)) {
            int layer = rt == RenderType.solid() ? Shape.SOLID : rt == RenderType.cutout() ? Shape.CUTOUT : rt == RenderType.cutoutMipped() ? Shape.MIPPED : Shape.TRANSLUCENT;
            for (int i = 0; i <= 6; i++) {
                Direction side = i < 6 ? SIDES[i] : null;
                random.setSeed(42); // no position goes in, so every client picks the same variant
                for (BakedQuad q : p.model.getQuads(p.state, side, random, ModelData.EMPTY, rt)) add(p, canon, spin(q, p.spin), side == null ? null : spin(side, p.spin), layer);
            }
        }
    }

    private static Direction spin(Direction d, int turns) { for (int i = 0; i < turns; i++) d = d.getAxis() == Direction.Axis.Y ? d : d.getClockWise(); return d; }
    private static BakedQuad spin(BakedQuad q, int turns) {
        if (turns == 0) return q;
        int[] d = q.getVertices().clone(); int stride = d.length / 4; float[] ext = {9, -9, 9, -9, 9, -9}; Direction dir = spin(q.getDirection(), turns);
        for (int i = 0; i < 4; i++) {
            float x = Float.intBitsToFloat(d[i * stride]) - .5f, y = Float.intBitsToFloat(d[i * stride + 1]), z = Float.intBitsToFloat(d[i * stride + 2]) - .5f;
            for (int t = 0; t < turns; t++) { float o = x; x = -z; z = o; }
            x += .5f; z += .5f; d[i * stride] = Float.floatToRawIntBits(x); d[i * stride + 2] = Float.floatToRawIntBits(z); if (stride > 7) d[i * stride + 7] = 0; // baked normal: take the direction
            ext[0] = Math.min(ext[0], y); ext[1] = Math.max(ext[1], y); ext[2] = Math.min(ext[2], z); ext[3] = Math.max(ext[3], z); ext[4] = Math.min(ext[4], x); ext[5] = Math.max(ext[5], x);
        }
        // smooth lighting expects each direction's own starting corner
        FaceInfo.VertexInfo first = FaceInfo.fromFacing(dir).getVertexInfo(0); int start = 0; float best = 9e9f;
        for (int i = 0; i < 4; i++) {
            float e = Math.abs(Float.intBitsToFloat(d[i * stride]) - ext[first.xFace]) + Math.abs(Float.intBitsToFloat(d[i * stride + 1]) - ext[first.yFace]) + Math.abs(Float.intBitsToFloat(d[i * stride + 2]) - ext[first.zFace]);
            if (e < best - 1e-4f) { best = e; start = i; }
        }
        int[] o = new int[d.length]; for (int i = 0; i < 4; i++) System.arraycopy(d, ((start + i) & 3) * stride, o, i * stride, stride);
        return new BakedQuad(o, q.getTintIndex(), dir, q.getSprite(), q.isShade(), q.hasAmbientOcclusion());
    }

    private void add(Part p, BlockCanon canon, BakedQuad q, Direction side, int layer) {
        int[] d = q.getVertices(); int stride = d.length / 4; Vector3f[] v = new Vector3f[4], c = new Vector3f[4]; float[] uv = new float[8]; TextureAtlasSprite s = q.getSprite();
        for (int i = 0; i < 4; i++) {
            v[i] = new Vector3f(Float.intBitsToFloat(d[i * stride]), Float.intBitsToFloat(d[i * stride + 1]), Float.intBitsToFloat(d[i * stride + 2])); c[i] = canon.point(new Vector3f(v[i]));
        }
        Vector3f n = FaceGeo.normal(v), cn = FaceGeo.normal(c);
        if (n.lengthSquared() < .5f || v[0].distance(v[1]) < 1e-4f || v[1].distance(v[2]) < 1e-4f) return; // no area
        canon.level(c, cn);
        int tl = FaceGeo.topLeft(c, cn);
        for (int k = 0; k < 4; k++) {
            int i = (tl + k) & 3;
            uv[k * 2] = (Float.intBitsToFloat(d[i * stride + 4]) - s.getU0()) / (s.getU1() - s.getU0()); uv[k * 2 + 1] = (Float.intBitsToFloat(d[i * stride + 5]) - s.getV0()) / (s.getV1() - s.getV0());
        }
        int b = (tl + 1) & 3, e = (tl + 3) & 3;
        int w = FaceGeo.side(c[tl].distance(c[e]), 16 * Math.max(Math.abs(uv[6] - uv[0]), Math.abs(uv[7] - uv[1]))), h = FaceGeo.side(c[tl].distance(c[b]), 16 * Math.max(Math.abs(uv[2] - uv[0]), Math.abs(uv[3] - uv[1])));
        String name = FaceGeo.name(p.prefix, c, cn, w, h);
        Shape.Face f = new Shape.Face(name, w, h, layer);
        if (layer != Shape.SOLID) Capture.apply(f, Pix.of(s), uv, layer == Shape.TRANSLUCENT);
        Integer same = shape.byName.get(name);
        if (same != null) { shape.merge(shape.faces.get(same), f.mask); return; } // an overlay on the very same plane
        f.shade = q.isShade(); f.glow = p.state.emissiveRendering(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        shape.mips |= layer != Shape.CUTOUT;
        p.quads.add(new Quad(q, side, shape.add(f), tl));
    }

    private static BlockEntity entity(Appearance.Part p) {
        Minecraft mc = Minecraft.getInstance();
        if (!(p.state().getBlock() instanceof EntityBlock b) || mc.level == null) return null;
        try {
            BlockEntity e = b.newBlockEntity(BlockPos.ZERO, p.state());
            if (e == null || mc.getBlockEntityRenderDispatcher().getRenderer(e) == null) return null;
            if (!p.visual().isEmpty()) e.loadWithComponents(p.visual(), mc.level.registryAccess());
            e.setLevel(mc.level);
            return e;
        } catch (RuntimeException x) { PaintedPropHunt.LOG.warn("no block entity shape for {}: {}", p.state(), x.toString()); return null; }
    }

    @Override void pose(Shape.Pose out, Motion m) {
        out.on.clear(); out.size(shape.faces.size());
        PoseStack stack = turned(m.locked ? 0 : m.yaw);
        Matrix4f mat = stack.last().pose(); Vector3f v = new Vector3f();
        for (int i = 0; i < parts.size(); i++) {
            Part p = parts.get(i); Vec3 off = m.locked && m.level != null ? p.state.getOffset(m.level, m.cell.offset(p.offset)) : Vec3.ZERO;
            float ox = p.offset.getX() - .5f + (float) off.x, oy = p.offset.getY() + (float) off.y, oz = p.offset.getZ() - .5f + (float) off.z;
            for (Quad q : p.quads) {
                int[] d = q.src.getVertices(); int stride = d.length / 4;
                for (int k = 0; k < 4; k++) { int j = ((q.tl + k) & 3) * stride; mat.transformPosition(Float.intBitsToFloat(d[j]) + ox, Float.intBitsToFloat(d[j + 1]) + oy, Float.intBitsToFloat(d[j + 2]) + oz, v); out.set(q.face, k, v.x, v.y, v.z); }
                int o = q.face * 12; float[] a = out.p; // outward normal from the corners a, b, d
                float ux = a[o + 3] - a[o], uy = a[o + 4] - a[o + 1], uz = a[o + 5] - a[o + 2], wx = a[o + 9] - a[o], wy = a[o + 10] - a[o + 1], wz = a[o + 11] - a[o + 2];
                v.set(uy * wz - uz * wy, uz * wx - ux * wz, ux * wy - uy * wx).normalize(); out.normal(q.face, v.x, v.y, v.z);
            }
            if (p.entity != null) entity(p, i, out, m, stack);
        }
    }

    private <E extends BlockEntity> void entity(Part p, int index, Shape.Pose out, Motion m, PoseStack stack) {
        @SuppressWarnings("unchecked") E e = (E) p.entity; Minecraft mc = Minecraft.getInstance();
        BlockEntityRenderer<E> r = mc.getBlockEntityRenderDispatcher().getRenderer(e);
        if (r == null || mc.level == null) return;
        e.setLevel(mc.level); ((com.paintedprophunt.render.mixin.BlockEntityAccessor) e).pph$setPos(m.cell.offset(p.offset));
        stack.pushPose(); stack.translate(p.offset.getX() - .5f, p.offset.getY(), p.offset.getZ() - .5f);
        if (p.spin != 0) { stack.translate(.5f, 0, .5f); stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-90 * p.spin)); stack.translate(-.5f, 0, -.5f); }
        try { Capture.run(shape, index, p.prefix + "/", out, Capture.Source.MASK, b -> r.render(e, m.partial, stack, b, FULL_LIGHT, OverlayTexture.NO_OVERLAY)); }
        catch (RuntimeException x) { p.entity = null; PaintedPropHunt.LOG.warn("cannot draw the block entity of {}", p.state, x); }
        finally { while (!stack.clear()) stack.popPose(); } // back to the turned base, also after an exception
    }

    /** Idle animation of block entities that have one. */
    void tick(BlockPos cell) {
        for (Part p : parts) if (p.entity instanceof EnchantingTableBlockEntity t && t.getLevel() != null) EnchantingTableBlockEntity.bookAnimationTick(t.getLevel(), cell.offset(p.offset), p.state, t);
    }

    private static final boolean SODIUM = ModList.get() != null && ModList.get().isLoaded("sodium");

    /**
     * Draws the quads as blocks of the world: same light, ambient occlusion, directional shade and hidden sides as a real block in that cell.
     * The pose stack stands on the anchor cell's corner.
     */
    void drawAsBlocks(BlockAndTintGetter level, BlockPos cell, PoseStack pose, MultiBufferSource buffers, PaintTexture tex) {
        if (paintedVersion != shape.version) { paint(); paintedVersion = shape.version; }
        Minecraft mc = Minecraft.getInstance(); RandomSource random = RandomSource.create(42);
        for (int layer = 0; layer < Shape.ENTITY; layer++) for (Part p : parts) {
            if (p.painted[layer] == null) continue;
            BlockPos pos = cell.offset(p.offset);
            pose.pushPose(); pose.translate(p.offset.getX(), p.offset.getY(), p.offset.getZ());
            if (SODIUM && p.state.hasOffsetFunction()) { Vec3 o = p.state.getOffset(level, pos); pose.translate(o.x, o.y, o.z); } // Sodium steps in before vanilla adds it
            // the short form is the one Sodium takes over with its own light, which its terrain uses too
            VertexConsumer out = buffers.getBuffer(tex.type(layer));
            if (!SODIUM && p.state.getLightEmission(level, pos) > 0 && !p.state.emissiveRendering(level, pos)) out = new WorldLight(out, level, pos);
            mc.getBlockRenderer().getModelRenderer().tesselateBlock(level, p.painted[layer], p.state, pos, pose, out, true, random, 42, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }

    /**
     * A copied lit furnace or lantern gives no light, but vanilla would still draw it as bright as the lamp it imitates, glowing in a dark corner.
     * This takes the light of the world around the cell instead, as Sodium does.
     */
    private record WorldLight(VertexConsumer out, BlockAndTintGetter level, BlockPos pos) implements VertexConsumer {
        @Override public void putBulkData(PoseStack.Pose pose, BakedQuad q, float[] shade, float r, float g, float b, float a, int[] light, int overlay, boolean colours) {
            Direction d = q.getDirection(); int[] v = q.getVertices(); int stride = v.length / 4; float edge = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0; boolean outside = true;
            for (int i = 0; i < 4; i++) outside &= Math.abs(Float.intBitsToFloat(v[i * stride + d.getAxis().ordinal()]) - edge) < 1e-3f;
            int l = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, outside ? pos.relative(d) : pos);
            out.putBulkData(pose, q, shade, r, g, b, a, new int[]{l, l, l, l}, overlay, colours);
        }
        @Override public VertexConsumer addVertex(float x, float y, float z) { return out.addVertex(x, y, z); }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return out.setColor(r, g, b, a); }
        @Override public VertexConsumer setUv(float u, float v) { return out.setUv(u, v); }
        @Override public VertexConsumer setUv1(int u, int v) { return out.setUv1(u, v); }
        @Override public VertexConsumer setUv2(int u, int v) { return out.setUv2(u, v); }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return out.setNormal(x, y, z); }
    }

    /** Light of what block entity renderers draw: flat per object, the brightest of its cells, as beds and double chests do it. */
    int light(BlockAndTintGetter level, BlockPos cell) {
        int block = 0, sky = 0;
        for (Part p : parts) if (p.entity != null) { int l = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, cell.offset(p.offset)); block = Math.max(block, l & 0xFFFF); sky = Math.max(sky, l >>> 16); }
        return sky << 16 | block;
    }

    private void paint() {
        for (Part p : parts) {
            java.util.Arrays.fill(p.painted, null);
            for (Quad q : p.quads) {
                Shape.Face f = shape.faces.get(q.face); int[] d = q.src.getVertices().clone(); int stride = d.length / 4;
                for (int k = 0; k < 4; k++) {
                    int j = ((q.tl + k) & 3) * stride;
                    d[j + 3] = -1; d[j + 4] = Float.floatToRawIntBits(u(shape, f, k)); d[j + 5] = Float.floatToRawIntBits(v(shape, f, k));
                }
                if (p.painted[f.layer] == null) p.painted[f.layer] = new Painted(p.model);
                p.painted[f.layer].sides[q.side == null ? 6 : q.side.ordinal()].add(new BakedQuad(d, -1, q.src.getDirection(), q.src.getSprite(), q.src.isShade(), q.src.hasAmbientOcclusion()));
            }
        }
    }
    /** Texture coordinate of canvas corner k (a, b, c, d), a hair inside the face so rounding never reaches the border. */
    static float u(Shape s, Shape.Face f, int k) { return (k == 0 || k == 1 ? f.x + .03f : f.x + f.w - .03f) / s.atlasW; }
    static float v(Shape s, Shape.Face f, int k) { return (k == 0 || k == 3 ? f.y + .03f : f.y + f.h - .03f) / s.atlasH; }

    /** Brightness of a freely turned face, NeoForge's formula. */
    static float shade(float x, float y, float z) { return Math.min(x * x * .6f + y * y * ((3 + y) / 4) + z * z * .8f, 1); }

    /** Quads of one part and layer on the atlas. Public methods below that BakedModel does not know belong to Fabric's model API, which Sodium brings along. */
    static final class Painted implements BakedModel {
        @SuppressWarnings("unchecked") final List<BakedQuad>[] sides = new List[7]; private final BakedModel src;
        Painted(BakedModel src) { this.src = src; for (int i = 0; i < 7; i++) sides[i] = new ArrayList<>(2); }
        /** Not a plain vanilla model: Sodium then renders it with its own block pipeline. */
        public boolean isVanillaAdapter() { return false; }
        @Override public List<BakedQuad> getQuads(BlockState s, Direction side, RandomSource r) { return sides[side == null ? 6 : side.ordinal()]; }
        @Override public boolean useAmbientOcclusion() { return src.useAmbientOcclusion(); }
        @Override public net.neoforged.neoforge.common.util.TriState useAmbientOcclusion(BlockState s, ModelData d, RenderType t) { return src.useAmbientOcclusion(s, d, t); }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return src.getParticleIcon(); }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }

    /** Quads of a real block with their source texture, for the eyedropper. */
    interface Hit { void quad(Vector3f[] v, float[] uv, BakedQuad q); }
    static void eachQuad(BakedModel model, BlockState s, long seed, ModelData data, Hit hit) {
        RandomSource random = RandomSource.create();  random.setSeed(seed);
        for (RenderType rt : model.getRenderTypes(s, random, data)) for (int i = 0; i <= 6; i++) {
            random.setSeed(seed);
            for (BakedQuad q : model.getQuads(s, i < 6 ? SIDES[i] : null, random, data, rt)) {
                int[] d = q.getVertices(); int stride = d.length / 4; Vector3f[] v = new Vector3f[4]; float[] uv = new float[8]; TextureAtlasSprite t = q.getSprite();
                for (int k = 0; k < 4; k++) {
                    int j = k * stride; v[k] = new Vector3f(Float.intBitsToFloat(d[j]), Float.intBitsToFloat(d[j + 1]), Float.intBitsToFloat(d[j + 2]));
                    uv[k * 2] = (Float.intBitsToFloat(d[j + 4]) - t.getU0()) / (t.getU1() - t.getU0()); uv[k * 2 + 1] = (Float.intBitsToFloat(d[j + 5]) - t.getV0()) / (t.getV1() - t.getV0());
                }
                hit.quad(v, uv, q);
            }
        }
    }
}
