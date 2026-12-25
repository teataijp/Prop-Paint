package com.paintedprophunt.render.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.paintedprophunt.PaintedPropHunt;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/** Render types bound to a paint atlas, copies of the ones vanilla uses for the real thing. Built once per atlas slot and reused, because vanilla keeps outline types forever. */
abstract class PaintTypes extends RenderType {
    private PaintTypes() { super("", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {}); }
    private static final List<RenderType[]> SLOTS = new ArrayList<>();

    private static final LayeringStateShard BEFORE_PICTURE = new LayeringStateShard("pph_before_picture", () -> { RenderSystem.polygonOffset(-2, -20); RenderSystem.enablePolygonOffset(); },
            () -> { RenderSystem.polygonOffset(0, 0); RenderSystem.disablePolygonOffset(); });

    static ResourceLocation id(int slot) { return PaintedPropHunt.id("paint/" + slot); }
    static RenderType[] slot(int slot) { while (SLOTS.size() <= slot) SLOTS.add(make(id(SLOTS.size()))); return SLOTS.get(slot); }

    private static RenderType[] make(ResourceLocation id) {
        RenderType[] t = new RenderType[Shape.TYPES];
        t[Shape.SOLID] = block("solid", id, true, RENDERTYPE_SOLID_SHADER);
        t[Shape.CUTOUT] = block("cutout", id, false, RENDERTYPE_CUTOUT_SHADER);
        t[Shape.MIPPED] = block("cutout_mipped", id, true, RENDERTYPE_CUTOUT_MIPPED_SHADER);
        t[Shape.TRANSLUCENT] = create("pph_translucent", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 1536, false, true, CompositeState.builder().setLightmapState(LIGHTMAP)
                .setShaderState(RENDERTYPE_TRANSLUCENT_MOVING_BLOCK_SHADER).setTextureState(new TextureStateShard(id, false, true)).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setOutputState(ITEM_ENTITY_TARGET).createCompositeState(true));
        t[Shape.ENTITY] = create("pph_entity", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false, CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_CUTOUT_SHADER)
                .setTextureState(new TextureStateShard(id, false, false)).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        t[Shape.ENTITY_TRANSLUCENT] = create("pph_entity_translucent", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true, CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_CULL_SHADER)
                .setTextureState(new TextureStateShard(id, false, false)).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
        // In a picture: what pictures are drawn with (scenery Types), smaller texture levels included, and always nearer than the picture, which is itself pulled off its wall.
        t[Shape.PRESSED] = create("pph_pressed", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 1536, false, false, CompositeState.builder().setLightmapState(LIGHTMAP).setShaderState(RENDERTYPE_CUTOUT_SHADER)
                .setTextureState(new TextureStateShard(id, false, true)).setLayeringState(BEFORE_PICTURE).createCompositeState(true));
        t[Shape.PRESSED_TRANSLUCENT] = create("pph_pressed_translucent", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 1536, false, false, CompositeState.builder().setLightmapState(LIGHTMAP)
                .setShaderState(RENDERTYPE_TRANSLUCENT_MOVING_BLOCK_SHADER).setTextureState(new TextureStateShard(id, false, true)).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setLayeringState(BEFORE_PICTURE).createCompositeState(true));
        return t;
    }
    private static RenderType block(String name, ResourceLocation id, boolean mip, ShaderStateShard shader) {
        return create("pph_" + name, DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 1536, false, false,
                CompositeState.builder().setLightmapState(LIGHTMAP).setShaderState(shader).setTextureState(new TextureStateShard(id, false, mip)).createCompositeState(true));
    }

}
