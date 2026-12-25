package com.paintedprophunt.seeker.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.seeker.Motion;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

/** The rifle as written by tools/assets/seeker.py: five parts of textured quads, 23 numbers each (four times x y z u v, then the normal). */
final class RifleMesh {
    private RifleMesh() {}
    static final ResourceLocation TEXTURE = PaintedPropHunt.id("textures/entity/rifle.png");
    private static final ResourceLocation FILE = PaintedPropHunt.id("rifle/rifle.json");
    /** Paint on the brush: crayons, tracers and puffs. */
    static final int[] COLOURS = {0xE8483F, 0xF6C62F, 0x27B0C9, 0x3FB068, 0xA052C8, 0xF58A2C, 0x2F7FE0};
    private static final int STRIDE = 23;
    private static Map<String, float[]> parts = Map.of();

    static int colour(int n) { return COLOURS[Math.floorMod(n, COLOURS.length)]; }

    static void load(ResourceManager m) {
        try (Reader r = m.openAsReader(FILE)) {
            JsonObject o = GsonHelper.parse(r);
            float size = o.get("atlas").getAsFloat();
            Map<String, float[]> now = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("parts").entrySet()) {
                JsonArray quads = e.getValue().getAsJsonArray();
                float[] f = new float[quads.size() * STRIDE];
                for (int q = 0, i = 0; q < quads.size(); q++) for (JsonElement n : quads.get(q).getAsJsonArray()) { boolean uv = i % STRIDE < 20 && i % STRIDE % 5 > 2; f[i++] = uv ? n.getAsFloat() / size : n.getAsFloat(); }
                now.put(e.getKey(), f);
            }
            parts = now;
        } catch (Exception e) { PaintedPropHunt.LOG.error("The rifle model cannot be read", e); }
    }

    /** Draws the whole rifle, frame at the shoulder, in rifle units. shot: ticks since it was fired; colour: of the crayon in it. */
    static void draw(PoseStack pose, MultiBufferSource buffers, int light, float shot, int spent, int fresh) {
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(TEXTURE));
        part("stock", pose, out, light, -1); part("barrel", pose, out, light, -1); part("magazine", pose, out, light, -1);
        float turn = Motion.turn(shot) * Motion.BOLT_TURN, back = Motion.back(shot) * Motion.BOLT_TRAVEL;
        pose.pushPose();
        pose.translate(0, Stance.AXIS.y, back); pose.mulPose(Axis.ZP.rotationDegrees(turn)); pose.translate(0, -Stance.AXIS.y, 0);
        part("bolt", pose, out, light, -1);
        pose.popPose();
        boolean old = Motion.spent(shot);
        if (!old && !Motion.fresh(shot)) return;
        pose.pushPose();
        if (old) pose.translate(0, 0.45f, -9.4f + back); else pose.translate(0, -1.6f + 2.05f * Motion.rise(shot), -9.4f - Math.max(0, Motion.smooth(shot, Motion.CLOSE, 28)) * 1.9f);
        part("cartridge", pose, out, light, old ? spent : fresh);
        pose.popPose();
    }

    static void crayon(PoseStack pose, MultiBufferSource buffers, int light, int colour) { part("cartridge", pose, buffers.getBuffer(RenderType.entityCutout(TEXTURE)), light, colour); }

    private static void part(String name, PoseStack pose, VertexConsumer out, int light, int rgb) {
        float[] f = parts.get(name);
        if (f == null) return;
        PoseStack.Pose m = pose.last();
        for (int q = 0; q < f.length; q += STRIDE) for (int v = q; v < q + 20; v += 5)
            out.addVertex(m, f[v], f[v + 1], f[v + 2]).setColor(0xFF000000 | rgb).setUv(f[v + 3], f[v + 4]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m, f[q + 20], f[q + 21], f[q + 22]);
    }
}
