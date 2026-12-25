package com.paintedprophunt.scenery.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Everything that stands still and shares a texture and a mode, in one vertex buffer. Each thing keeps its own stretch of it, which can be written
 * again when its light changes. Neighbours in the buffer are neighbours in the world, so what is in view comes down to a few draw calls.
 */
final class Batch {
    static final class Slot {
        final Item item; final int part, first, count; boolean ready;
        Slot(Item i, int part, int first, int count) { item = i; this.part = part; this.first = first; this.count = count; }
    }
    static int live;

    final RenderType type; final boolean blended; final List<Slot> slots = new ArrayList<>();
    private int vertices, vao = -1, vbo = -1; private final VertexFormat format;

    /** format: what a BufferBuilder really writes at the moment. Shader mods add attributes of their own. */
    Batch(RenderType type, boolean blended, VertexFormat format) { this.type = type; this.blended = blended; this.format = format; }

    Slot add(Item i, int part, int count) { Slot s = new Slot(i, part, vertices, count); slots.add(s); vertices += count; return s; }

    private void allocate() {
        vao = GlStateManager._glGenVertexArrays(); vbo = GlStateManager._glGenBuffers(); live++;
        VertexBuffer.unbind(); GlStateManager._glBindVertexArray(vao); GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        GlStateManager._glBufferData(GL15.GL_ARRAY_BUFFER, (long) vertices * format.getVertexSize(), GL15.GL_DYNAMIC_DRAW); format.setupBufferState();
        GlStateManager._glBindVertexArray(0);
    }

    /** Writes one stretch. False when the vertex layout has changed, then everything has to be built anew. */
    boolean write(Slot s, ClientLevel level, BlockPos origin, ByteBufferBuilder memory) {
        if (vao < 0) allocate();
        BufferBuilder b = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        s.item.write(s.part, level, Vec3.atLowerCornerOf(origin), b);
        try (MeshData m = b.build()) {
            if (m == null) return true;
            if (m.drawState().format() != format || m.drawState().vertexCount() != s.count) return false;
            ByteBuffer d = m.vertexBuffer(); GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo); GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, (long) s.first * format.getVertexSize(), d); s.ready = true;
        }
        return true;
    }

    /** Draws what is in view. Returns the number of quads. */
    int draw(Matrix4f view, Matrix4f projection, Frustum f, Vec3 cam, BlockPos origin, int phase) {
        if (vao < 0) return 0;
        List<Slot> seen = null;
        for (Slot s : slots) if (s.ready && (s.item.phases >> phase & 1) != 0 && s.item.faces(cam.x, cam.y, cam.z) && f.isVisible(s.item.box)) { if (seen == null) seen = new ArrayList<>(); seen.add(s); }
        if (seen == null) return 0;
        if (blended) seen.sort((a, b) -> Double.compare(b.item.box.distanceToSqr(cam), a.item.box.distanceToSqr(cam)));
        type.setupRenderState();
        ShaderInstance shader = RenderSystem.getShader(); shader.setDefaultUniforms(VertexFormat.Mode.QUADS, view, projection, Minecraft.getInstance().getWindow());
        if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set((float) (origin.getX() - cam.x), (float) (origin.getY() - cam.y), (float) (origin.getZ() - cam.z));
        shader.apply();
        VertexBuffer.unbind(); GlStateManager._glBindVertexArray(vao);
        RenderSystem.AutoStorageIndexBuffer index = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS); index.bind(vertices / 4 * 6);
        int quads = 0;
        for (int i = 0; i < seen.size(); ) {
            int from = seen.get(i).first, to = from + seen.get(i++).count;
            while (i < seen.size() && seen.get(i).first == to) to += seen.get(i++).count;
            GlStateManager._drawElements(GL11.GL_TRIANGLES, (to - from) / 4 * 6, index.type().asGLType, (long) from / 4 * 6 * index.type().bytes); quads += (to - from) / 4; calls++;
        }
        if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(0f, 0f, 0f);
        shader.clear(); VertexBuffer.unbind(); type.clearRenderState();
        return quads;
    }
    /** Draw calls since the last reset, for the statistics. */
    static int calls;

    void close() { if (vao >= 0) { RenderSystem.glDeleteVertexArrays(vao); RenderSystem.glDeleteBuffers(vbo); vao = vbo = -1; live--; } }
}
