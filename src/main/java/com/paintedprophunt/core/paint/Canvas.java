package com.paintedprophunt.core.paint;

import java.util.Arrays;

/** Pixels of one face. 0 means unpainted (white for hiders, own skin for seekers); painted pixels are 0xFFRRGGBB. Row 0 is the top edge. */
public final class Canvas {
    /** Hard limit per side: a face can be at most 8 blocks long. */
    public static final int MAX_SIDE = 512;
    public final int w, h;
    public final int[] px;

    public Canvas(int w, int h) { this(w, h, new int[w * h]); }
    public Canvas(int w, int h, int[] px) {
        if (w < 1 || h < 1 || w > MAX_SIDE || h > MAX_SIDE || px.length != w * h) throw new IllegalArgumentException("canvas " + w + "x" + h);
        this.w = w; this.h = h; this.px = px;
    }

    public int get(int x, int y) { return px[y * w + x]; }
    public void set(int x, int y, int argb) { px[y * w + x] = argb; }
    public Canvas copy() { return new Canvas(w, h, px.clone()); }
    public boolean blank() { for (int p : px) if (p != 0) return false; return true; }
    @Override public boolean equals(Object o) { return o instanceof Canvas c && c.w == w && c.h == h && Arrays.equals(px, c.px); }
    @Override public int hashCode() { return Arrays.hashCode(px) * 31 + w; }
}
