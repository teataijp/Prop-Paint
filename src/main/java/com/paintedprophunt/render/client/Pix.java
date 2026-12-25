package com.paintedprophunt.render.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/** Source texture pixels on the CPU, 0xAARRGGBB, row 0 on top. Animated sprites show their first frame. */
public record Pix(int w, int h, int[] argb) {
    private static final Map<ResourceLocation, Pix> TEXTURES = new LinkedHashMap<>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<ResourceLocation, Pix> e) { return size() > 96; }
    };
    private static final Map<TextureAtlasSprite, Pix> SPRITES = new HashMap<>();
    /** Replaced by the headless model check. */
    public static Function<ResourceLocation, Pix> textureSource = Pix::load;
    public static Function<TextureAtlasSprite, Pix> spriteSource = s -> {
        NativeImage i = s.contents().getOriginalImage();
        int w = Math.min(i.getWidth(), s.contents().width()), h = Math.min(i.getHeight(), s.contents().height()); int[] out = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) out[y * w + x] = swap(i.getPixelRGBA(x, y));
        return new Pix(w, h, out);
    };

    public int at(float u, float v) { return argb[Math.max(0, Math.min(h - 1, (int) Math.floor(v * h))) * w + Math.max(0, Math.min(w - 1, (int) Math.floor(u * w)))]; }

    public static Pix of(ResourceLocation id) { return id == null ? null : TEXTURES.computeIfAbsent(id, textureSource); }
    public static Pix of(TextureAtlasSprite s) { return SPRITES.computeIfAbsent(s, spriteSource); }
    public static void clear() { TEXTURES.clear(); SPRITES.clear(); }

    /** NativeImage keeps red in the low byte. */
    public static int swap(int c) { return c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF; }

    private static Pix load(ResourceLocation id) {
        Minecraft mc = Minecraft.getInstance();
        var res = mc.getResourceManager().getResource(id);
        if (res.isPresent()) try (var in = res.get().open(); NativeImage i = NativeImage.read(in)) { return copy(i); } catch (Exception e) { return null; }
        // downloaded skins live on the graphics card only
        RenderSystem.assertOnRenderThread();
        var t = mc.getTextureManager().getTexture(id, null);
        if (t == null) return null;
        t.bind();
        int w = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH), h = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        if (w < 1 || h < 1 || w > 2048 || h > 2048) return null;
        try (NativeImage i = new NativeImage(w, h, false)) { i.downloadTexture(0, false); return copy(i); }
    }
    private static Pix copy(NativeImage i) { int[] p = i.getPixelsRGBA(); for (int k = 0; k < p.length; k++) p[k] = swap(p[k]); return new Pix(i.getWidth(), i.getHeight(), p); }
}
