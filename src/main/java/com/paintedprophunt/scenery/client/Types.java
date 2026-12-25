package com.paintedprophunt.scenery.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.paintedprophunt.scenery.MeshFile.Mode;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** The states vanilla draws its blocks with, on a texture of our own. */
abstract class Types extends RenderType {
    private Types() { super("", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {}); }

    /** flush: lies on a block face and wins against it from any distance. */
    static RenderType of(ResourceLocation texture, Mode mode, boolean flush) {
        CompositeState.CompositeStateBuilder s = CompositeState.builder().setLightmapState(LIGHTMAP).setTextureState(new TextureStateShard(texture, false, true));
        switch (mode) {
            case SOLID -> s.setShaderState(RENDERTYPE_SOLID_SHADER);
            case CUTOUT, GLOW -> s.setShaderState(RENDERTYPE_CUTOUT_MIPPED_SHADER);
            case TRANSLUCENT -> s.setShaderState(RENDERTYPE_TRANSLUCENT_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setWriteMaskState(COLOR_WRITE); // a beam of light must not hide what is drawn after it
        }
        if (flush) s.setLayeringState(POLYGON_OFFSET_LAYERING);
        return create("pph_scenery_" + mode.name().toLowerCase(java.util.Locale.ROOT), DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 1536, false, false, s.createCompositeState(false));
    }
}
