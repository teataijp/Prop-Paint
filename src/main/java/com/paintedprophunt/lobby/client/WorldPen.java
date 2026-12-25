package com.paintedprophunt.lobby.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.paintedprophunt.PaintedPropHunt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Records a board once and repeats it every frame until its content changes. */
final class WorldPen implements Pen {
    private static final ResourceLocation SHEET_TEXTURE = PaintedPropHunt.id("textures/lobby/sheet.png"), MARKER = PaintedPropHunt.id("marker_10"), HAND = PaintedPropHunt.id("hand_bold_10");
    /** Distance between two layers in points at 16 to the block: enough for the depth buffer from across the desk. */
    private static final float STEP = .22f;
    private record Quad(ResourceLocation texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int colour, int layer) {}
    private record Line(FormattedCharSequence text, float x, float y, float scale, int colour, int layer) {}

    private final List<Object> ops = new ArrayList<>();
    private final Font font = Minecraft.getInstance().font;
    private final float layerStep;
    /** The mod's own lettering when it is installed, the game's font otherwise. */
    private final boolean lettering = Minecraft.getInstance().getResourceManager().getResource(PaintedPropHunt.id("font/marker_10.json")).isPresent();

    private WorldPen(float perBlock) { layerStep = STEP * perBlock / 16; }
    static WorldPen record(float perBlock, Consumer<WorldPen> board) { WorldPen p = new WorldPen(perBlock); board.accept(p); return p; }

    @Override public void art(Art a, float x, float y, float w, float h, int c, int layer) {
        boolean flip = w < 0;
        if (flip) { x += w; w = -w; }
        float u0 = a.x / 512f, u1 = (a.x + a.w) / 512f;
        ops.add(new Quad(SHEET_TEXTURE, x, y, w, h, flip ? u1 : u0, a.y / 512f, flip ? u0 : u1, (a.y + a.h) / 512f, c, layer));
    }
    /** Whole texture, cut to the shape of the box. */
    void picture(ResourceLocation t, int tw, int th, float x, float y, float w, float h, int layer) {
        float k = Math.max(w / tw, h / th), u = w / k / tw / 2, v = h / k / th / 2;
        ops.add(new Quad(t, x, y, w, h, .5f - u, .5f - v, .5f + u, .5f + v, 0xFFFFFFFF, layer));
    }
    private FormattedCharSequence shape(String s, boolean marker) {
        return Component.literal(s).withStyle(lettering ? Style.EMPTY.withFont(marker ? MARKER : HAND) : Style.EMPTY.withBold(marker)).getVisualOrderText();
    }
    private float cap(boolean marker) { return lettering && marker ? 14 : 7; }
    @Override public void text(String s, float x, float y, float cap, boolean marker, int c, int layer) {
        if (s.isEmpty()) return;
        float scale = cap / cap(marker);
        ops.add(new Line(shape(s, marker), x, y + (cap(marker) - 7) * scale, scale, c, layer));
    }
    @Override public float width(String s, float cap, boolean marker) { return s.isEmpty() ? 0 : font.width(shape(s, marker)) * cap / cap(marker); }
    @Override public String tr(String key, Object... args) { return Component.translatable(key, args).getString(); }

    /** pose: origin at the middle of the board, x right, y down, z towards the wall is negative. */
    void draw(PoseStack pose, MultiBufferSource buffers, int light) { draw(pose, buffers, light, Float.MAX_VALUE); }
    /** strip: widest piece of a drawing in points; a curved page needs short ones. Letters are short enough by themselves. */
    void draw(PoseStack pose, MultiBufferSource buffers, int light, float strip) {
        for (Object o : ops) {
            pose.pushPose();
            if (o instanceof Quad q) {
                pose.translate(0, 0, q.layer * layerStep);
                Matrix4f m = pose.last().pose(); VertexConsumer b = buffers.getBuffer(RenderType.textPolygonOffset(q.texture));
                int n = q.w <= strip ? 1 : (int) Math.ceil(q.w / strip);
                for (int i = 0; i < n; i++) {
                    float x0 = q.x + q.w * i / n, x1 = q.x + q.w * (i + 1) / n, u0 = q.u0 + (q.u1 - q.u0) * i / n, u1 = q.u0 + (q.u1 - q.u0) * (i + 1) / n;
                    b.addVertex(m, x0, q.y, 0).setColor(q.colour).setUv(u0, q.v0).setLight(light); b.addVertex(m, x0, q.y + q.h, 0).setColor(q.colour).setUv(u0, q.v1).setLight(light);
                    b.addVertex(m, x1, q.y + q.h, 0).setColor(q.colour).setUv(u1, q.v1).setLight(light); b.addVertex(m, x1, q.y, 0).setColor(q.colour).setUv(u1, q.v0).setLight(light);
                }
            } else if (o instanceof Line l) {
                pose.translate(l.x, l.y, l.layer * layerStep); pose.scale(l.scale, l.scale, 1);
                font.drawInBatch(l.text, 0, 0, l.colour, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
            }
            pose.popPose();
        }
    }
}
