package com.paintedprophunt.editor;

/** Copied pixels, row by row: 0xFFRRGGBB, or 0 where nothing was painted. A private copy, so source and destination stay independent. */
public record Clip(int w, int h, int[] px) {
    public Clip { if (px.length != w * h) throw new IllegalArgumentException("clip " + w + "x" + h); }
    public Clip flipH() { int[] o = new int[px.length]; for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) o[y * w + x] = px[y * w + w - 1 - x]; return new Clip(w, h, o); }
    public Clip flipV() { int[] o = new int[px.length]; for (int y = 0; y < h; y++) System.arraycopy(px, (h - 1 - y) * w, o, y * w, w); return new Clip(w, h, o); }
    /** Quarter turn clockwise. */
    public Clip rotate() { int[] o = new int[px.length]; for (int y = 0; y < w; y++) for (int x = 0; x < h; x++) o[y * h + x] = px[(h - 1 - x) * w + y]; return new Clip(h, w, o); }
    public boolean blank() { for (int p : px) if (p != 0) return false; return true; }
}
