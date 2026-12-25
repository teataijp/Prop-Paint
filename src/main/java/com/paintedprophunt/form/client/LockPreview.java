package com.paintedprophunt.form.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.FormActions;
import com.paintedprophunt.form.FormShape;
import com.paintedprophunt.form.Relief;
import com.paintedprophunt.form.Sink;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** While Shift is held: where the lock would put the form and what would carry it. Drawn on the owner's screen only, nothing of it is ever sent. */
public final class LockPreview {
    private LockPreview() {}
    private static final double FLAT = 0.004, INSET = 0.06;

    /** One thin plate per part that rests on the support, lying on the supporting face. */
    public static List<AABB> plates(BlockPos cell, List<BlockPos> offsets, Direction support) {
        Set<BlockPos> own = new HashSet<>();
        for (BlockPos o : offsets) own.add(cell.offset(o));
        List<AABB> out = new ArrayList<>();
        for (BlockPos p : own) if (!own.contains(p.relative(support))) out.add(plate(new AABB(p), support));
        return out;
    }

    private static AABB plate(AABB b, Direction side) {
        boolean far = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        return switch (side.getAxis()) {
            case X -> { double x = far ? b.maxX : b.minX; yield new AABB(x - FLAT, b.minY + INSET, b.minZ + INSET, x + FLAT, b.maxY - INSET, b.maxZ - INSET); }
            case Y -> { double y = far ? b.maxY : b.minY; yield new AABB(b.minX + INSET, y - FLAT, b.minZ + INSET, b.maxX - INSET, y + FLAT, b.maxZ - INSET); }
            case Z -> { double z = far ? b.maxZ : b.minZ; yield new AABB(b.minX + INSET, b.minY + INSET, z - FLAT, b.maxX - INSET, b.maxY - INSET, z + FLAT); }
        };
    }

    /** Outline of a body in a picture, or of a painting on the wall: one thin box per part, with a soft fill. */
    private static void flat(FormActions.Preview p, PoseStack pose, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, Vec3 cam, float r, float g, float b) {
        List<AABB> boxes;
        if (p.lock().sunk() != null) boxes = Relief.world(Sink.plates(p.look(), p.lock()), p.lock().sunk().origin(), p.lock().sunk().facing());
        else {
            double w = p.look().pictureW() / 2.0; boolean x = p.support().getAxis() == Direction.Axis.X;
            boxes = List.of(new AABB(p.pos().x - (x ? 1 / 32.0 : w), p.pos().y, p.pos().z - (x ? w : 1 / 32.0), p.pos().x + (x ? 1 / 32.0 : w), p.pos().y + p.look().pictureH(), p.pos().z + (x ? w : 1 / 32.0)));
        }
        for (AABB a : boxes) {
            AABB q = a.inflate(0.002).move(-cam.x, -cam.y, -cam.z);
            LevelRenderer.addChainedFilledBoxVertices(pose, buffers.getBuffer(RenderType.debugFilledBox()), q.minX, q.minY, q.minZ, q.maxX, q.maxY, q.maxZ, r, g, b, 0.3f);
            buffers.endBatch(RenderType.debugFilledBox());
        }
        for (AABB a : boxes) LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), a.inflate(0.003).move(-cam.x, -cam.y, -cam.z), r, g, b, 1);
        buffers.endBatch(RenderType.lines());
    }

    static void render(RenderLevelStageEvent e) {
        FormActions.Preview p = FormActions.preview;
        Minecraft mc = Minecraft.getInstance();
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || p == null || !FormActions.locking || FormActions.locked() || ClientServices.editor.isOpen() || mc.level == null || !Services.maps.isGameLevel(mc.level)) return;
        float r = p.valid() ? 1 : 0.92f, g = p.valid() ? 0.77f : 0.27f, b = p.valid() ? 0.18f : 0.19f;
        Vec3 cam = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        if (p.lock().sunk() != null || p.look().picture()) { flat(p, pose, buffers, cam, r, g, b); return; }
        boolean block = p.look().kind() == Appearance.Kind.BLOCK;
        AABB body = block ? null : FormShape.of(p.look()).free.makeBoundingBox(p.pos());

        // A strip of its own for every plate: the type draws connected triangles.
        for (AABB a : block ? plates(p.cell(), p.look().parts().stream().map(Appearance.Part::offset).toList(), p.support()) : List.of(plate(body, Direction.DOWN))) {
            AABB q = a.move(-cam.x, -cam.y, -cam.z);
            LevelRenderer.addChainedFilledBoxVertices(pose, buffers.getBuffer(RenderType.debugFilledBox()), q.minX, q.minY, q.minZ, q.maxX, q.maxY, q.maxZ, r, g, b, 0.45f);
            buffers.endBatch(RenderType.debugFilledBox());
        }
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        if (block) for (Appearance.Part part : p.look().parts()) {
            BlockPos c = p.cell().offset(part.offset());
            double x = c.getX() - cam.x, y = c.getY() - cam.y, z = c.getZ() - cam.z;
            PoseStack.Pose m = pose.last();
            part.state().getShape(EmptyBlockGetter.INSTANCE, c).forAllEdges((x0, y0, z0, x1, y1, z1) -> {
                float nx = (float) Math.signum(x1 - x0), ny = (float) Math.signum(y1 - y0), nz = (float) Math.signum(z1 - z0);
                lines.addVertex(m, (float) (x + x0), (float) (y + y0), (float) (z + z0)).setColor(r, g, b, 1).setNormal(m, nx, ny, nz);
                lines.addVertex(m, (float) (x + x1), (float) (y + y1), (float) (z + z1)).setColor(r, g, b, 1).setNormal(m, nx, ny, nz);
            });
        } else LevelRenderer.renderLineBox(pose, lines, body.move(-cam.x, -cam.y, -cam.z), r, g, b, 1);
        buffers.endBatch(RenderType.lines());
    }
}
