package com.paintedprophunt.seeker.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.client.CameraFrame;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.seeker.Ballistics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Crayon stroke of a shot, the puff at the muzzle, and the spent crayon. Nothing here touches the world, and nothing marks what was hit. */
final class Effects {
    private Effects() {}
    private static final ResourceLocation TEXTURE = PaintedPropHunt.id("textures/entity/shot_fx.png");
    private static final RandomSource RANDOM = RandomSource.create();
    private static final int STROKE = 7, SHELL = 60, MOST = 48;

    private record Stroke(Vec3 from, Vec3 to, float born, int colour) {}
    private record Puff(Vec3 at, Vec3 speed, float size, float life, float born, int colour, int shape, float spin) {}
    private static final class Shell { Vec3 at, old, speed; final Quaternionf turn = new Quaternionf(); final Vector3f axis = new Vector3f(); float rate, angle, angleO, scale; int age, bounces, colour; }
    private static final List<Stroke> STROKES = new ArrayList<>();
    private static final List<Puff> PUFFS = new ArrayList<>();
    private static final List<Shell> SHELLS = new ArrayList<>();

    static void clear() { STROKES.clear(); PUFFS.clear(); SHELLS.clear(); }

    /** from: where the bullet starts by the rules. The picture starts at the barrel as drawn. */
    static void shot(Gunner g, Vec3 from, Vec3 to, boolean firstPerson, float partial) {
        Vec3 muzzle = g.drawn() && g.muzzle.distanceToSqr(from) < 9 ? g.muzzle : from;
        int colour = g.spent();
        float now = Gunner.now(partial);
        if (STROKES.size() < MOST && muzzle.distanceToSqr(to) > 0.1 && to.subtract(muzzle).dot(to.subtract(from)) > 0) STROKES.add(new Stroke(muzzle, to, now, colour));
        Vec3 dir = to.subtract(from).normalize();
        float size = firstPerson ? 0.5f : 1;
        for (int i = 0; i < 11 && PUFFS.size() < MOST * 11; i++) {
            float out = 0.02f + RANDOM.nextFloat() * 0.16f;
            Vec3 speed = dir.scale(out).add((RANDOM.nextFloat() - 0.5) * 0.11, (RANDOM.nextFloat() - 0.4) * 0.10, (RANDOM.nextFloat() - 0.5) * 0.11).scale(size);
            PUFFS.add(new Puff(muzzle.add(dir.scale(0.06)), speed, (0.09f + RANDOM.nextFloat() * 0.13f) * size, 5 + RANDOM.nextFloat() * 6, now, i < 4 ? colour : i < 9 ? RifleMesh.colour(RANDOM.nextInt(7)) : 0xFFF8E8, RANDOM.nextInt(4), (RANDOM.nextFloat() - 0.5f) * 0.3f));
        }
    }

    static void eject(Gunner g, Entity e, BodyView v) {
        if (SHELLS.size() >= MOST) SHELLS.removeFirst();
        float yaw = e.getYHeadRot() * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw)), ahead = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Shell s = new Shell();
        s.at = s.old = g.drawn() && g.port != null ? g.port : Ballistics.shoulder(e.getEyePosition(), e.getYHeadRot(), v.prone()).add(ahead.scale(0.8));
        s.speed = right.scale(0.13 + RANDOM.nextFloat() * 0.05).add(ahead.scale(-0.03 - RANDOM.nextFloat() * 0.03)).add(0, 0.17 + RANDOM.nextFloat() * 0.05, 0).add(e.getDeltaMovement().multiply(0.6, 0, 0.6));
        s.scale = g.drawn() ? g.scale : Stance.UNIT;
        s.turn.rotationY(-yaw + Mth.PI); s.axis.set(RANDOM.nextFloat() - 0.5f, 0.4f, RANDOM.nextFloat() - 0.5f).normalize(); s.rate = 0.7f + RANDOM.nextFloat() * 0.4f; s.colour = g.spent();
        SHELLS.add(s);
    }

    static void tick(Minecraft mc) {
        STROKES.removeIf(s -> Gunner.clock - s.born > STROKE); PUFFS.removeIf(p -> Gunner.clock - p.born > p.life); SHELLS.removeIf(s -> s.age >= SHELL);
        for (Shell s : SHELLS) {
            s.age++; s.old = s.at; s.angleO = s.angle; s.angle += s.rate;
            s.speed = s.speed.add(0, -0.045, 0).scale(0.98);
            AABB box = AABB.ofSize(s.at, 0.1, 0.1, 0.1);
            // Exactly what stops a dropped thing: blocks, and disguises that stand in for solid ones.
            Vec3 go = Entity.collideBoundingBox(null, s.speed, box, mc.level, mc.level.getEntityCollisions(null, box.expandTowards(s.speed)));
            s.at = s.at.add(go);
            boolean x = go.x != s.speed.x, y = go.y != s.speed.y, z = go.z != s.speed.z;
            if (!x && !y && !z) continue;
            if (y && s.speed.y < -0.05 && ++s.bounces == 1) Noise.CASING.at(s.at);
            double up = y ? s.speed.y < -0.12 ? -s.speed.y * 0.38 : 0 : s.speed.y;
            s.speed = new Vec3(s.speed.x * (x ? -0.4 : y ? 0.6 : 1), up, s.speed.z * (z ? -0.4 : y ? 0.6 : 1));
            s.rate *= up == 0 && y ? 0.35f : 0.75f;
        }
    }

    static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || STROKES.isEmpty() && PUFFS.isEmpty() && SHELLS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(true), pt = ClientState.paused ? 0 : partial, now = Gunner.now(partial);
        Vec3 cam = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        for (Shell s : SHELLS) {
            Vec3 p = s.old.lerp(s.at, pt);
            float k = s.scale * Math.min(1, (SHELL - s.age - pt) / 8f);
            if (k <= 0) continue;
            pose.pushPose(); pose.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
            pose.mulPose(new Quaternionf().rotationAxis(Mth.lerp(pt, s.angleO, s.angle), s.axis).mul(s.turn)); pose.scale(k, k, k);
            RifleMesh.crayon(pose, buffers, LevelRenderer.getLightColor(mc.level, BlockPos.containing(p)), s.colour);
            pose.popPose();
        }
        if (!SHELLS.isEmpty()) buffers.endBatch(RenderType.entityCutout(RifleMesh.TEXTURE));
        if (STROKES.isEmpty() && PUFFS.isEmpty()) return;
        RenderType type = RenderType.entityTranslucentEmissive(TEXTURE);
        VertexConsumer out = buffers.getBuffer(type);
        PoseStack.Pose m = pose.last();
        for (Stroke s : STROKES) stroke(s, now - s.born, cam, m, out);
        Quaternionf face = e.getCamera().rotation();
        Vector3f a = new Vector3f();
        for (Puff p : PUFFS) {
            float t = now - p.born, life = t / p.life;
            if (t < 0 || life >= 1) continue;
            double go = (1 - Math.exp(-0.28 * t)) / 0.28;
            float size = p.size * (0.5f + 0.9f * (float) Math.sqrt(life)), spin = p.spin * t, c = Mth.cos(spin) * size, n = Mth.sin(spin) * size;
            float x = (float) (p.at.x + p.speed.x * go - cam.x), y = (float) (p.at.y + p.speed.y * go - 0.004 * t * t - cam.y), z = (float) (p.at.z + p.speed.z * go - cam.z), u = p.shape * 0.25f;
            int colour = (int) (255 * Math.min(1, (1 - life) * 2.2f)) << 24 | p.colour;
            for (int i = 0; i < 4; i++) {
                float sx = i < 2 ? -1 : 1, sy = i == 0 || i == 3 ? 1 : -1;
                face.transform(a.set(sx * c - sy * n, sx * n + sy * c, 0));
                vertex(out, m, x + a.x, y + a.y, z + a.z, colour, u + (i < 2 ? 0 : 0.25f), i == 0 || i == 3 ? 0.5f : 0.75f);
            }
        }
        buffers.endBatch(type);
    }

    /** The whole line shows at once and its tail runs after the bullet. A wide coloured ribbon with a pale core. */
    private static void stroke(Stroke s, float t, Vec3 cam, PoseStack.Pose m, VertexConsumer out) {
        if (t < 0 || t > STROKE) return;
        double len = s.from.distanceTo(s.to), start = len * Math.pow(Math.max(0, (t - 0.6) / (STROKE - 0.6)), 0.7);
        Vec3 d = s.to.subtract(s.from).scale(1 / len);
        int alpha = (int) (255 * Math.min(1, (STROKE - t) / 4));
        for (int layer = 0; layer < 2; layer++) {
            int colour = alpha << 24 | (layer == 0 ? s.colour : 0xFFF8E8);
            double step = 3;
            for (double at = start; at < len; at += step) {
                double end = Math.min(len, at + step);
                Vec3 p = s.from.add(d.scale(at)).subtract(cam), q = s.from.add(d.scale(end)).subtract(cam);
                // Never thinner than about a pixel and a half far away.
                Vec3 a = side(d, p, layer), b = side(d, q, layer);
                float u0 = (float) (at / step), u1 = (float) (end / step), v0 = layer == 0 ? 0 : 0.09f, v1 = layer == 0 ? 0.25f : 0.16f;
                vertex(out, m, p.add(a), colour, u0, v0); vertex(out, m, p.subtract(a), colour, u0, v1); vertex(out, m, q.subtract(b), colour, u1, v1); vertex(out, m, q.add(b), colour, u1, v0);
            }
        }
    }
    private static Vec3 side(Vec3 d, Vec3 p, int layer) {
        Vec3 s = d.cross(p);
        double l = s.length(), w = Math.max(0.045, p.length() * 0.0024) * (layer == 0 ? 1 : 0.35);
        return l < 1e-4 ? new Vec3(0, w, 0) : s.scale(w / l);
    }
    private static void vertex(VertexConsumer out, PoseStack.Pose m, Vec3 p, int colour, float u, float v) { vertex(out, m, (float) p.x, (float) p.y, (float) p.z, colour, u, v); }
    private static void vertex(VertexConsumer out, PoseStack.Pose m, float x, float y, float z, int colour, float u, float v) {
        out.addVertex(m, x, y, z).setColor(colour).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(m, 0, 1, 0);
    }

    /** Camera space of the hand picture (always 70 degrees) to the world as seen with the real field of view. */
    static Vec3 fromHand(Vector3f p, Vec3 camera) {
        CameraFrame f = CameraFrame.last();
        float k = (float) (Math.tan(Math.toRadians(f.fov()) / 2) / Math.tan(Math.toRadians(35)));
        Vector3f v = f.rotation().transform(new Vector3f(p.x * k, p.y * k, p.z));
        return camera.add(v.x, v.y, v.z);
    }
}
