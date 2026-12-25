package com.paintedprophunt.render.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.paintedprophunt.core.paint.Canvas;
import com.paintedprophunt.core.paint.Painting;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;

import java.util.BitSet;

/**
 * The paint atlas of one painting on one shape, on the CPU and the graphics card. Every face owns its rectangle plus a border that repeats its
 * edge pixels, so neighbours never bleed. Block atlases carry mipmaps mixed like vanilla's, two levels deeper because paint is four times as fine.
 */
final class PaintTexture extends AbstractTexture {
    private static final BitSet SLOTS = new BitSet();
    private static final float[] TO_LINEAR = new float[256];
    private static final byte[] FROM_LINEAR = new byte[4097];
    static { for (int i = 0; i < 256; i++) TO_LINEAR[i] = (float) Math.pow(i / 255f, 2.2); for (int i = 0; i <= 4096; i++) FROM_LINEAR[i] = (byte) (Math.pow(i / 4096.0, 1 / 2.2) * 255 + .5); }

    private final int slot; private int[][] px = new int[0][]; private int w, h;
    private Shape shape; private int version = -1, revision; private Painting painting; private boolean live; private Hem hem;
    private final Int2ObjectOpenHashMap<int[]> dirty = new Int2ObjectOpenHashMap<>();
    long lastUse;

    PaintTexture() { slot = SLOTS.nextClearBit(0); SLOTS.set(slot); Minecraft.getInstance().getTextureManager().register(PaintTypes.id(slot), this); }
    void free() { px = new int[0][]; if (SLOTS.get(slot)) { SLOTS.clear(slot); Minecraft.getInstance().getTextureManager().release(PaintTypes.id(slot)); } }
    @Override public void load(ResourceManager m) {}

    RenderType type(int layer) { return PaintTypes.slot(slot)[layer]; }
    Painting painting() { return painting; }

    void dirty(int surface, int x, int y, int w, int h) {
        live = true; int f = shape == null ? -1 : shape.index(surface);
        if (f < 0) return;
        int[] r = dirty.get(f);
        if (r == null) dirty.put(f, new int[]{x, y, x + w, y + h}); else { r[0] = Math.min(r[0], x); r[1] = Math.min(r[1], y); r[2] = Math.max(r[2], x + w); r[3] = Math.max(r[3], y + h); }
    }

    /** Brings the texture up to date with the painting. Render thread, before drawing. */
    void prepare(Shape s, Painting p, long now) { prepare(s, p, null, now); }
    /** sides: for a body in a picture, else null. */
    void prepare(Shape s, Painting p, Hem sides, long now) {
        lastUse = now; s.settle();
        boolean other = hem != sides; hem = sides;
        if (other || shape != s || version != s.version || painting != p || p != null && !live && revision != p.revision) { rebuild(s, p); return; }
        if (p != null) revision = p.revision;
        if (dirty.isEmpty()) return;
        if (hem != null) {
            BitSet along = new BitSet(); for (var e : dirty.int2ObjectEntrySet()) hem.follow(e.getIntKey(), e.getValue(), along);
            for (int f = along.nextSetBit(0); f >= 0; f = along.nextSetBit(f + 1)) dirty.put(f, new int[]{0, 0, s.faces.get(f).w, s.faces.get(f).h});
        }
        for (var e : dirty.int2ObjectEntrySet()) {
            Shape.Face f = s.faces.get(e.getIntKey()); int[] r = e.getValue();
            int x0 = Math.max(0, r[0]), y0 = Math.max(0, r[1]), x1 = Math.min(f.w, r[2]), y1 = Math.min(f.h, r[3]);
            if (x0 >= x1 || y0 >= y1) continue;
            int pad = s.mips ? 8 : 1;
            x0 = x0 == 0 ? -pad : x0; y0 = y0 == 0 ? -pad : y0; x1 = x1 == f.w ? f.w + end(f.w, pad) : x1; y1 = y1 == f.h ? f.h + end(f.h, pad) : y1;
            fill(f, p.get(f.id), x0, y0, x1, y1);
            upload(f.x + x0, f.y + y0, f.x + x1, f.y + y1);
        }
        dirty.clear();
    }
    /** Border on the far side, up to the end of the face's cell. */
    private static int end(int side, int pad) { return Shape.cell(side, pad, pad) - pad - side; }

    private void rebuild(Shape s, Painting p) {
        boolean size = shape == null || w != s.atlasW || h != s.atlasH || px.length == 0;
        shape = s; version = s.version; painting = p; revision = p == null ? 0 : p.revision; live = false; dirty.clear();
        if (size) {
            w = s.atlasW; h = s.atlasH;
            int levels = s.mips ? Math.min(Minecraft.getInstance().options.mipmapLevels().get() + 2, Integer.numberOfTrailingZeros(Integer.highestOneBit(Math.min(w, h)))) : 0;
            px = new int[levels + 1][]; for (int l = 0; l <= levels; l++) px[l] = new int[(w >> l) * (h >> l)];
            TextureUtil.prepareImage(getId(), levels, w, h);
        }
        java.util.Arrays.fill(px[0], s.used[Shape.CUTOUT] || s.used[Shape.MIPPED] || s.used[Shape.TRANSLUCENT] || !s.mips ? 0 : -1);
        int pad = s.mips ? 8 : 1;
        for (Shape.Face f : s.faces) fill(f, p == null ? null : p.get(f.id), -pad, -pad, f.w + end(f.w, pad), f.h + end(f.h, pad));
        upload(0, 0, w, h);
    }

    /** Colour of one paint pixel of a face, 0xAARRGGBB. */
    static int colour(Shape.Face f, Canvas c, int x, int y) {
        int i = y * f.w + x;
        if (f.mask != null && !f.mask.get(i)) return 0;
        int v = c == null || c.w != f.w || c.h != f.h ? 0 : c.px[i];
        if (v == 0) v = f.base != null ? f.base[i] : -1;
        return v & 0xFFFFFF | (f.alpha != null ? f.alpha[i] & 255 : 255) << 24;
    }
    private int shown(Shape.Face f, Canvas c, int x, int y) {
        int v = colour(f, c, x, y);
        if (hem == null || v >>> 24 == 0 || c != null && c.w == f.w && c.h == f.h && c.px[y * f.w + x] != 0) return v;
        int o = hem.colour(shape, painting, shape.index(f.id), y * f.w + x);
        return o < 0 ? v : v & 0xFF000000 | o;
    }
    private void fill(Shape.Face f, Canvas c, int x0, int y0, int x1, int y1) {
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++)
            px[0][(f.y + y) * w + f.x + x] = shown(f, c, Math.max(0, Math.min(f.w - 1, x)), Math.max(0, Math.min(f.h - 1, y)));
    }

    private void upload(int x0, int y0, int x1, int y1) {
        bind();
        for (int l = 0; l < px.length; l++) {
            int lw = w >> l;
            if (l > 0) {
                x0 >>= 1; y0 >>= 1; x1 = Math.min(lw, x1 + 1 >> 1); y1 = Math.min(h >> l, y1 + 1 >> 1);
                int[] from = px[l - 1], to = px[l]; int fw = w >> l - 1;
                for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) { int i = y * 2 * fw + x * 2; to[y * lw + x] = mix(from[i], from[i + 1], from[i + fw], from[i + fw + 1]); }
            }
            int uw = x1 - x0, uh = y1 - y0;
            if (uw < 1 || uh < 1) return;
            try (NativeImage img = new NativeImage(uw, uh, false)) {
                for (int y = 0; y < uh; y++) for (int x = 0; x < uw; x++) img.setPixelRGBA(x, y, Pix.swap(px[l][(y0 + y) * lw + x0 + x]));
                img.upload(l, x0, y0, 0, 0, uw, uh, px.length > 1, false);
            }
        }
    }
    /** Vanilla's gamma-aware mix, transparent pixels left out. */
    static int mix(int a, int b, int c, int d) {
        if (a == b && a == c && a == d) return a;
        float al = 0, r = 0, g = 0, bl = 0;
        for (int i = 0; i < 4; i++) {
            int p = i == 0 ? a : i == 1 ? b : i == 2 ? c : d;
            if (p >>> 24 != 0) { al += TO_LINEAR[p >>> 24]; r += TO_LINEAR[p >> 16 & 255]; g += TO_LINEAR[p >> 8 & 255]; bl += TO_LINEAR[p & 255]; }
        }
        int out = out(al);
        return (out < 96 ? 0 : out) << 24 | out(r) << 16 | out(g) << 8 | out(bl);
    }
    private static int out(float sum) { return FROM_LINEAR[Math.min(4096, (int) (sum * 1024 + .5f))] & 255; }
}
