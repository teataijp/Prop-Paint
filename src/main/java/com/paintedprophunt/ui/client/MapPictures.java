package com.paintedprophunt.ui.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.client.ClientState.MapCard;
import com.paintedprophunt.client.Ui;
import com.paintedprophunt.client.UiArt;
import com.paintedprophunt.client.UiBox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/** Map previews as textures, decoded once. */
final class MapPictures {
    record Pic(ResourceLocation texture, int w, int h, byte[] source) {}
    static final Map<String, Pic> CACHE = new HashMap<>();
    private static final Pic NONE = new Pic(null, 0, 0, null);
    private static int serial;
    private MapPictures() {}

    private static Pic of(MapCard m) {
        Pic p = CACHE.get(m.id());
        if (p != null && p.source == m.preview()) return p;
        release(p);
        p = new Pic(null, 0, 0, m.preview());
        // The header is checked first: a small file can describe a gigantic picture.
        byte[] b = m.preview();
        if (b != null && b.length > 24 && b[1] == 'P' && size(b, 16) <= 2048 && size(b, 20) <= 2048 && size(b, 16) > 0 && size(b, 20) > 0) {
            try {
                NativeImage im = NativeImage.read(new java.io.ByteArrayInputStream(b)); // the byte[] variant copies onto a 64 KB stack and dies on a larger picture
                ResourceLocation id = PaintedPropHunt.id("map_preview/" + serial++);
                DynamicTexture t = new DynamicTexture(im);
                t.setFilter(true, false);
                Minecraft.getInstance().getTextureManager().register(id, t);
                p = new Pic(id, im.getWidth(), im.getHeight(), b);
            } catch (java.io.IOException | RuntimeException e) { PaintedPropHunt.LOG.warn("Unreadable preview of map {}: {}", m.id(), e.toString()); }
        }
        CACHE.put(m.id(), p);
        return p;
    }
    private static int size(byte[] b, int at) { return (b[at] & 255) << 24 | (b[at + 1] & 255) << 16 | (b[at + 2] & 255) << 8 | b[at + 3] & 255; }
    private static void release(Pic p) { if (p != null && p.texture != null) Minecraft.getInstance().getTextureManager().release(p.texture); }
    static void clear() { CACHE.values().forEach(MapPictures::release); CACHE.clear(); }

    /** Like a photo stuck on the sheet: white border, picture inside. Without a preview an empty sketch. */
    static void draw(GuiGraphics g, MapCard m, UiBox b, float alpha) {
        Ui.card(g, b, Ui.SHEET);
        UiBox in = b.inset(3);
        Pic p = m == null ? NONE : of(m);
        if (p.texture != null) { Ui.picture(g, p.texture, p.w, p.h, in, Ui.alpha(Ui.WHITE, alpha)); return; }
        Ui.fill(g, in.x(), in.y(), in.w(), in.h(), 0xFFEBDDC2);
        int s = Math.min(48, in.h() - 6) / 16 * 16;
        if (s > 0) Ui.art(g, UiArt.I_MAP, in.midX() - s / 2, in.midY() - s / 2, s, s, 0x90FFFFFF);
    }
}
