package com.paintedprophunt.scenery.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.paintedprophunt.PaintedPropHunt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MipmapGenerator;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;

/**
 * A mesh texture or picture: hard texels near by, two smaller levels for the distance like the block atlas has, and its texels in memory for the
 * eyedropper. Registered under a name of its own, so nobody else's copy of the file is touched. Reloading resources loads it again.
 */
final class Tex extends AbstractTexture {
    /** file null: one white texel, for lettering. */
    private final ResourceLocation file;
    final ResourceLocation id;
    int w = 1, h = 1; int[] argb = {-1};
    /** Rises with every load. */
    static int live;

    private Tex(ResourceLocation file) { this.file = file; id = PaintedPropHunt.id("scenery_texture/" + (file == null ? "white" : file.getNamespace() + "/" + file.getPath())); }
    static Tex open(ResourceLocation file) { Tex t = new Tex(file); Minecraft.getInstance().getTextureManager().register(t.id, t); live++; return t; }
    void release() { Minecraft.getInstance().getTextureManager().release(id); live--; }

    @Override public void load(ResourceManager m) {
        NativeImage img = null;
        if (file != null) try (var in = m.getResourceOrThrow(file).open()) { img = NativeImage.read(in); } catch (IOException e) { PaintedPropHunt.LOG.warn("Scenery texture {} cannot be read: {}", file, e.toString()); }
        if (img == null) { img = new NativeImage(4, 4, false); for (int i = 0; i < 16; i++) img.setPixelRGBA(i & 3, i >> 2, file == null ? -1 : ((i ^ i >> 2) & 2) == 0 ? 0xFFFF00FF : 0xFF000000); }
        w = img.getWidth(); h = img.getHeight(); argb = img.getPixelsRGBA(); for (int i = 0; i < argb.length; i++) { int c = argb[i]; argb[i] = c & 0xFF00FF00 | (c & 255) << 16 | c >> 16 & 255; }
        int levels = w % 4 == 0 && h % 4 == 0 && w >= 8 && h >= 8 ? 2 : 0; NativeImage[] all = MipmapGenerator.generateMipLevels(new NativeImage[]{img}, levels);
        TextureUtil.prepareImage(getId(), levels, w, h); bind();
        for (int i = 0; i <= levels; i++) all[i].upload(i, 0, 0, 0, 0, all[i].getWidth(), all[i].getHeight(), false, true, levels > 0, true);
        setFilter(false, levels > 0);
    }

    int at(double u, double v) { return argb[Math.clamp((int) Math.floor(v * h), 0, h - 1) * w + Math.clamp((int) Math.floor(u * w), 0, w - 1)]; }
}
