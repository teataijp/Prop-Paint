package com.paintedprophunt.render.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.core.paint.Canvas;
import com.paintedprophunt.core.paint.Painting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Vector3f;

/** The eyedropper: colour of the texel under a ray before light, shade and fog. Texture times biome tint for the world, the texel of scenery meshes and pictures, paint for painted forms. */
final class Sampler {
    private final Vec3 from, dir; private double best; private int colour = -1;
    private Sampler(Vec3 from, Vec3 dir, double reach) { this.from = from; this.dir = dir; best = reach; }

    static int sample(Vec3 from, Vec3 dir, double reach, float partial) {
        Minecraft mc = Minecraft.getInstance(); ClientLevel level = mc.level;
        if (level == null || dir.lengthSqr() < 1e-9) return -1;
        Sampler s = new Sampler(from, dir.normalize(), Math.min(reach, 256));
        s.world(mc, level);
        // a picture lies on the wall itself, so it may be a hair behind what the wall gave
        ClientServices.Decor.Hit d = ClientServices.decor.sample(from, s.dir, s.best, partial);
        if (d != null) { s.best = Math.min(s.best, d.distance()); s.colour = d.colour(); }
        s.entities(mc, level, partial);
        return s.colour;
    }

    /** Walks the cells along the ray. */
    private void world(Minecraft mc, ClientLevel level) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos((int) Math.floor(from.x), (int) Math.floor(from.y), (int) Math.floor(from.z));
        int sx = dir.x > 0 ? 1 : -1, sy = dir.y > 0 ? 1 : -1, sz = dir.z > 0 ? 1 : -1;
        double dx = 1 / Math.max(1e-9, Math.abs(dir.x)), dy = 1 / Math.max(1e-9, Math.abs(dir.y)), dz = 1 / Math.max(1e-9, Math.abs(dir.z));
        double tx = (sx > 0 ? p.getX() + 1 - from.x : from.x - p.getX()) * dx, ty = (sy > 0 ? p.getY() + 1 - from.y : from.y - p.getY()) * dy, tz = (sz > 0 ? p.getZ() + 1 - from.z : from.z - p.getZ()) * dz;
        double enter = 0;
        while (enter <= best) {
            BlockState s = level.getBlockState(p);
            if (!s.isAir()) cell(mc, level, p.immutable(), s);
            if (tx < ty && tx < tz) { enter = tx; tx += dx; p.move(sx, 0, 0); } else if (ty < tz) { enter = ty; ty += dy; p.move(0, sy, 0); } else { enter = tz; tz += dz; p.move(0, 0, sz); }
        }
    }

    private void cell(Minecraft mc, ClientLevel level, BlockPos pos, BlockState s) {
        if (s.getRenderShape() == RenderShape.MODEL) {
            BakedModel m = mc.getBlockRenderer().getBlockModel(s); Vec3 o = s.getOffset(level, pos);
            ModelData data = m.getModelData(level, pos, s, java.util.Objects.requireNonNullElse(level.getModelData(pos), ModelData.EMPTY));
            BlockForm.eachQuad(m, s, s.getSeed(pos), data, (v, uv, q) -> {
                for (Vector3f c : v) c.add((float) o.x, (float) o.y, (float) o.z);
                quad(v, uv, Pix.of(q.getSprite()), pos.getX(), pos.getY(), pos.getZ(), true, tint(mc, level, pos, s, q));
            });
        }
        if (s.getBlock() instanceof EntityBlock && level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.BlockEntity e) blockEntity(mc, e, pos);
        FluidState f = s.getFluidState();
        if (!f.isEmpty()) {
            float h = level.getFluidState(pos.above()).getType().isSame(f.getType()) ? 1 : f.getHeight(level, pos);
            AABB box = new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + h, pos.getZ() + 1);
            var hit = box.clip(from, from.add(dir.scale(best)));
            boolean inside = box.contains(from);
            if (hit.isPresent() && !inside && !level.getFluidState(BlockPos.containing(hit.get().subtract(dir.scale(.01)))).getType().isSame(f.getType())) {
                IClientFluidTypeExtensions x = IClientFluidTypeExtensions.of(f);
                Vec3 at = hit.get(); double fx = at.x - pos.getX(), fz = at.z - pos.getZ(), fy = at.y - pos.getY(); boolean top = fy > h - 1e-4;
                Pix t = Pix.of(mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(x.getStillTexture(f, level, pos)));
                best = at.distanceTo(from); colour = times(t.at((float) (top || fx > 1e-4 && fx < .9999 ? fx : fz), (float) (top ? fz : 1 - fy)), x.getTintColor(f, level, pos));
            }
        }
    }
    private static int tint(Minecraft mc, ClientLevel l, BlockPos p, BlockState s, BakedQuad q) { return q.isTinted() ? mc.getBlockColors().getColor(s, l, p, q.getTintIndex()) : -1; }

    private <E extends net.minecraft.world.level.block.entity.BlockEntity> void blockEntity(Minecraft mc, E e, BlockPos pos) {
        var r = mc.getBlockEntityRenderDispatcher().getRenderer(e);
        if (r == null) return;
        captured(b -> r.render(e, 1, new com.mojang.blaze3d.vertex.PoseStack(), b, Form.FULL_LIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY), pos.getX(), pos.getY(), pos.getZ());
    }

    /** One quad, corners counterclockwise with their texture coordinates, offset by o. */
    private void quad(Vector3f[] v, float[] uv, Pix t, double ox, double oy, double oz, boolean cull, int tint) {
        double ux = v[3].x - v[0].x, uy = v[3].y - v[0].y, uz = v[3].z - v[0].z, wx = v[1].x - v[0].x, wy = v[1].y - v[0].y, wz = v[1].z - v[0].z;
        double nx = wy * uz - wz * uy, ny = wz * ux - wx * uz, nz = wx * uy - wy * ux, nd = nx * dir.x + ny * dir.y + nz * dir.z;
        if (Math.abs(nd) < 1e-12 || cull && nd > 0) return;
        double px = from.x - ox - v[0].x, py = from.y - oy - v[0].y, pz = from.z - oz - v[0].z, d = -(px * nx + py * ny + pz * nz) / nd;
        // later quads on the same plane (grass overlay) lie on top
        if (d < 0 || d > best + 1e-6) return;
        px += dir.x * d; py += dir.y * d; pz += dir.z * d;
        double uu = ux * ux + uy * uy + uz * uz, ww = wx * wx + wy * wy + wz * wz, uw = ux * wx + uy * wy + uz * wz, pu = px * ux + py * uy + pz * uz, pw = px * wx + py * wy + pz * wz, det = uu * ww - uw * uw;
        if (det < 1e-14) return;
        double a = (pu * ww - pw * uw) / det, b = (pw * uu - pu * uw) / det;
        if (a < 0 || a > 1 || b < 0 || b > 1) return;
        int c = t == null ? -1 : Capture.pixel(t, uv, (float) a, (float) b);
        if (c >>> 24 < 26) return;
        best = Math.min(best, d); colour = times(c, tint);
    }
    private static int times(int c, int tint) { return (c >> 16 & 255) * (tint >> 16 & 255) / 255 << 16 | (c >> 8 & 255) * (tint >> 8 & 255) / 255 << 8 | (c & 255) * (tint & 255) / 255; }

    private void entities(Minecraft mc, ClientLevel level, float partial) {
        AABB box = new AABB(from, from.add(dir.scale(best))).inflate(3);
        for (Entity e : level.entitiesForRendering()) {
            BodyView v = BodyView.of(e);
            if (v != null && Bodies.participant(e)) {
                if (!v.alive() || FormsImpl.INSTANCE.suppressed(v.id()) || e == mc.player && ClientServices.cameras.firstPerson() && !ClientServices.editor.isOpen()) continue;
                FormMesh.Hit h = FormsImpl.INSTANCE.posed(e, v, partial).trace(from, dir, best);
                if (h == null) continue;
                Painting p = ClientServices.paints.get(v.id(), v.appearance().formKey()); Canvas c = p == null ? null : p.get(h.surface().id()); int i = h.y() * h.surface().w() + h.x();
                int paint = c == null || c.w != h.surface().w() || c.h != h.surface().h() ? 0 : c.px[i];
                best = h.distance(); colour = (paint != 0 ? paint : h.surface().base() != null ? h.surface().base()[i] : -1) & 0xFFFFFF;
            } else if (!e.isInvisible() && box.intersects(e.getBoundingBoxForCulling()) && e.getBoundingBoxForCulling().inflate(1).clip(from, from.add(dir.scale(best))).isPresent()) plain(mc, e, partial);
        }
    }

    private <E extends Entity> void plain(Minecraft mc, E e, float partial) {
        var r = mc.getEntityRenderDispatcher().getRenderer(e); Vec3 p = e.getPosition(partial), o = r.getRenderOffset(e, partial);
        captured(b -> r.render(e, e.getViewYRot(partial), partial, new com.mojang.blaze3d.vertex.PoseStack(), b, Form.FULL_LIGHT), p.x + o.x, p.y + o.y, p.z + o.z);
    }

    /** Lets a renderer draw into a throwaway shape that keeps its source colours. */
    private void captured(java.util.function.Consumer<net.minecraft.client.renderer.MultiBufferSource> draw, double x, double y, double z) {
        Shape s = new Shape(1);
        try { Capture.run(s, 0, "", s.rest, Capture.Source.SKIN, draw); } catch (RuntimeException ex) { return; }
        FormMesh.Hit h = s.mesh().trace(from.subtract(x, y, z), dir, best);
        if (h != null && h.surface().base() != null) { best = h.distance(); colour = h.surface().base()[h.y() * h.surface().w() + h.x()] & 0xFFFFFF; }
    }
}
