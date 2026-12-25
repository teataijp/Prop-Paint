package com.paintedprophunt.camera.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.client.Aim;
import com.paintedprophunt.client.CameraHooks;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** A thin pencil line around what a hider would copy with a click right now. Depth tested, seen by that hider only, never on another player. */
final class CopyHint {
    private CopyHint() {}

    static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || !ClientState.hiding() || Director.mode() != Director.Mode.GAMEPLAY) return;
        Minecraft mc = Minecraft.getInstance();
        BodyView me = ClientState.me();
        if (me == null || me.lock().isPresent() || mc.options.hideGui || ClientServices.editor.isOpen()) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(true);
        Aim.Target t = Aim.target(mc.player.blockInteractionRange(), partial, v -> false);
        if (t == null || !CameraHooks.copyable.test(t)) return;
        VoxelShape shape;
        Vec3 at;
        if (t.block() != null) {
            BlockPos p = t.block().getBlockPos();
            BlockState s = mc.level.getBlockState(p);
            if (s.isAir() || s.getRenderShape() == RenderShape.INVISIBLE) return;
            shape = s.getShape(mc.level, p, CollisionContext.of(mc.player)); at = Vec3.atLowerCornerOf(p);
        } else if (t.entity() instanceof LivingEntity l) {
            at = l.getPosition(partial);
            AABB b = l.getBoundingBox().move(l.position().reverse());
            shape = Shapes.create(b);
        } else return;
        if (shape.isEmpty()) return;
        Vec3 c = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer v = buffers.getBuffer(RenderType.lines());
        PoseStack.Pose m = pose.last();
        double x = at.x - c.x, y = at.y - c.y, z = at.z - c.z;
        shape.forAllEdges((x0, y0, z0, x1, y1, z1) -> {
            float nx = (float) (x1 - x0), ny = (float) (y1 - y0), nz = (float) (z1 - z0), n = 1 / (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            v.addVertex(m, (float) (x0 + x), (float) (y0 + y), (float) (z0 + z)).setColor(0x70403028).setNormal(m, nx * n, ny * n, nz * n);
            v.addVertex(m, (float) (x1 + x), (float) (y1 + y), (float) (z1 + z)).setColor(0x70403028).setNormal(m, nx * n, ny * n, nz * n);
        });
        buffers.endBatch(RenderType.lines());
    }
}
