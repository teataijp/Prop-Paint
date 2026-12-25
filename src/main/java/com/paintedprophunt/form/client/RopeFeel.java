package com.paintedprophunt.form.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.FormActions;
import com.paintedprophunt.form.Ropes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** What a seeker sees who leans on a rope: a patch of velvet in the air where the body touches it, and now and then a word of the guard. Only for that player. */
final class RopeFeel {
    private RopeFeel() {}
    private static final int QUIET = 100, COLS = 20, ROWS = 14;
    private static final double WIDE = 0.95, HIGH = 0.8, TOUCH = 0.03;
    private static float strength, before;
    private static Vec3 at = Vec3.ZERO;
    /** The rope's face runs along x, otherwise along z. */
    private static boolean alongX;
    private static int quiet, age;

    static void reset() { strength = before = 0; quiet = 0; }

    static void tick(LocalPlayer p) {
        before = strength; age++;
        if (quiet > 0) quiet--;
        boolean on = p != null && ClientState.seeking() && lean(p);
        strength = on ? Math.min(1, strength + 0.34f) : Math.max(0, strength - 0.09f);
        if (on && quiet == 0) { quiet = QUIET; FormActions.reason = Component.translatable("paintedprophunt.form.rope"); FormActions.reasonAge = 0; }
    }

    /** Finds the face the body is walking against. */
    private static boolean lean(LocalPlayer p) {
        float f = p.input.forwardImpulse, l = p.input.leftImpulse;
        if (f * f + l * l < 1e-4) return false;
        double r = Math.toRadians(p.getYRot()), x = l * Math.cos(r) - f * Math.sin(r), z = f * Math.cos(r) + l * Math.sin(r), y = p.getY() + p.getEyeHeight() * 0.86;
        AABB b = p.getBoundingBox(), near = b.inflate(TOUCH, -0.01, TOUCH);
        for (AABB o : Ropes.of(p.level())) {
            if (!o.intersects(near)) continue;
            double gx = x > 0.05 && o.minX >= b.maxX - 1e-3 ? o.minX : x < -0.05 && o.maxX <= b.minX + 1e-3 ? o.maxX : Double.NaN, gz = z > 0.05 && o.minZ >= b.maxZ - 1e-3 ? o.minZ : z < -0.05 && o.maxZ <= b.minZ + 1e-3 ? o.maxZ : Double.NaN;
            if (Double.isNaN(gx) && Double.isNaN(gz)) continue;
            y = Math.clamp(y, o.minY, o.maxY);
            alongX = Double.isNaN(gx);
            at = alongX ? new Vec3(Math.clamp(p.getX(), o.minX, o.maxX), y, gz) : new Vec3(gx, y, Math.clamp(p.getZ(), o.minZ, o.maxZ));
            return true;
        }
        return false;
    }

    static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || strength <= 0 && before <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !Services.maps.isGameLevel(mc.level)) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(true), s = before + (strength - before) * partial, t = (age + partial) * 0.05f;
        Vec3 cam = e.getCamera().getPosition();
        PoseStack.Pose m = e.getPoseStack().last();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        for (int i = 0; i < COLS; i++) for (int j = 0; j < ROWS; j++) for (int k = 0; k < 4; k++) {
            double a = -1 + 2.0 * (i + (k == 1 || k == 2 ? 1 : 0)) / COLS, b = -1 + 2.0 * (j + (k >= 2 ? 1 : 0)) / ROWS, far = Math.min(1, a * a + b * b);
            // Folds of a heavy cloth that swings a little where it was touched.
            double fold = 0.5 + 0.5 * Math.sin(a * 15 + Math.sin(b * 1.7 + t * 2) * 0.7 + t), light = Math.pow(fold, 3), edge = (1 - far) * (1 - far);
            float alpha = (float) (s * edge * (0.24 + 0.26 * fold));
            double x = at.x - cam.x + (alongX ? a * WIDE : 0), z = at.z - cam.z + (alongX ? 0 : a * WIDE);
            out.addVertex(m, (float) x, (float) (at.y - cam.y + b * HIGH), (float) z).setColor((float) (0.62 + 0.36 * light), (float) (0.07 + 0.42 * light), (float) (0.13 + 0.12 * light), alpha);
        }
        buffers.endBatch(RenderType.debugQuads());
    }
}
