package com.paintedprophunt.render.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Vanilla's glow outline (its silhouette target and its shader), but only where the body is really in sight. Silhouettes are collected and
 * drawn right before vanilla runs the effect, when everything that can stand in front has left its depth.
 */
public final class Glow {
    private Glow() {}
    /** Same team, other team, as seen by the local player. */
    static final int FRIEND = 0xFF00FFFF, FOE = 0xFFFF2020;

    private static final Map<RenderType, RenderType> SEEN = new IdentityHashMap<>();
    private static final Map<RenderType, ByteBufferBuilder> MEMORY = new IdentityHashMap<>();
    private static final Map<RenderType, BufferBuilder> OPEN = new LinkedHashMap<>();

    /** Draws as usual and adds everything to the silhouette. */
    static MultiBufferSource around(MultiBufferSource main, int argb) {
        return type -> {
            RenderType outline = type.outline().orElse(null);
            return outline == null ? main.getBuffer(type) : VertexMultiConsumer.create(new Flat(collect(SEEN.computeIfAbsent(outline, Seen::new)), argb), main.getBuffer(type));
        };
    }

    private static BufferBuilder collect(RenderType t) {
        return OPEN.computeIfAbsent(t, k -> new BufferBuilder(MEMORY.computeIfAbsent(k, x -> new ByteBufferBuilder(1536)), k.mode(), k.format()));
    }

    /** Called where vanilla draws its own silhouettes. */
    public static void flush() {
        if (OPEN.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance(); var target = mc.levelRenderer.entityTarget();
        if (target != null) { target.copyDepthFrom(mc.getMainRenderTarget()); mc.getMainRenderTarget().bindWrite(false); }
        OPEN.forEach((type, b) -> { MeshData m = b.build(); if (m == null) return; if (target != null) type.draw(m); else m.close(); });
        OPEN.clear();
    }

    /** Vanilla's outline type for a texture with the depth test switched on. */
    private static final class Seen extends RenderType {
        Seen(RenderType v) {
            super("pph_glow", v.format(), v.mode(), v.bufferSize(), false, false, () -> {
                v.setupRenderState();
                // The body lies exactly on its own depth, so the silhouette comes a hair nearer.
                RenderSystem.enableDepthTest(); RenderSystem.depthFunc(515); RenderSystem.depthMask(false); RenderSystem.enablePolygonOffset(); RenderSystem.polygonOffset(-1, -10);
            }, () -> {
                RenderSystem.polygonOffset(0, 0); RenderSystem.disablePolygonOffset(); RenderSystem.depthMask(true); RenderSystem.disableDepthTest();
                v.clearRenderState();
            });
        }
        @Override public boolean isOutline() { return true; }
    }

    /** Position and texture of the original vertex in one flat colour. */
    private record Flat(VertexConsumer to, int argb) implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { to.addVertex(x, y, z).setColor(argb); return this; }
        @Override public VertexConsumer setUv(float u, float v) { to.setUv(u, v); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }
}
