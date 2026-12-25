package com.paintedprophunt.scenery;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The outlines of the mod's own letters (tools/assets/ui_font.py): simple glyphs made of straight lines. Curves of other fonts are read as their control polygon. Units: font units, y up. */
public final class TrueType {
    /** contours: x y x y ..., closed. */
    public record Glyph(List<float[]> contours, int width) {}
    private final ByteBuffer b;
    private final Map<String, Integer> tables = new HashMap<>();
    private final Map<Integer, Integer> chars = new HashMap<>();
    private final boolean longs;
    private final int metrics;
    /** Height of a capital H. */
    public final float cap;

    public TrueType(byte[] file) {
        b = ByteBuffer.wrap(file); int n = b.getShort(4);
        for (int i = 0; i < n; i++) { byte[] t = new byte[4]; b.get(12 + i * 16, t); tables.put(new String(t, java.nio.charset.StandardCharsets.US_ASCII), b.getInt(12 + i * 16 + 8)); }
        longs = b.getShort(tables.get("head") + 50) != 0; metrics = u16(tables.get("hhea") + 34);
        int c = tables.get("cmap"), subs = u16(c + 2);
        for (int i = 0; i < subs; i++) { int s = c + b.getInt(c + 8 + i * 8); if (u16(s) == 4) map(s); }
        float top = 0; for (float[] k : glyph('H').contours) for (int i = 1; i < k.length; i += 2) top = Math.max(top, k[i]);
        cap = top;
    }
    private int u16(int at) { return b.getShort(at) & 0xFFFF; }

    private void map(int s) {
        int n = u16(s + 6) / 2, end = s + 14, start = end + n * 2 + 2, delta = start + n * 2, range = delta + n * 2;
        for (int i = 0; i < n; i++) for (int c = u16(start + i * 2); c <= u16(end + i * 2) && c != 0xFFFF; c++) {
            int r = u16(range + i * 2), g = r == 0 ? c + u16(delta + i * 2) & 0xFFFF : u16(range + i * 2 + r + (c - u16(start + i * 2)) * 2);
            if (r != 0 && g != 0) g = g + u16(delta + i * 2) & 0xFFFF;
            if (g != 0) chars.putIfAbsent(c, g);
        }
    }

    public boolean has(int c) { return chars.containsKey(c); }

    public Glyph glyph(int c) {
        int g = chars.getOrDefault(c, chars.getOrDefault((int) '?', 0)), loca = tables.get("loca"), width = u16(tables.get("hmtx") + Math.min(g, metrics - 1) * 4);
        int from = longs ? b.getInt(loca + g * 4) : u16(loca + g * 2) * 2, to = longs ? b.getInt(loca + g * 4 + 4) : u16(loca + g * 2 + 2) * 2, p = tables.get("glyf") + from; List<float[]> out = new ArrayList<>();
        int count = to > from ? b.getShort(p) : 0;
        if (count <= 0) return new Glyph(out, width);
        int[] ends = new int[count]; p += 10; for (int i = 0; i < count; i++, p += 2) ends[i] = u16(p);
        p += 2 + u16(p); int points = ends[count - 1] + 1; int[] flags = new int[points], x = new int[points], y = new int[points];
        for (int i = 0; i < points; ) { int f = b.get(p++) & 255, times = (f & 8) != 0 ? b.get(p++) & 255 : 0; for (; times >= 0 && i < points; times--) flags[i++] = f; }
        p = axis(p, flags, x, 2, 16); axis(p, flags, y, 4, 32);
        for (int i = 0, k = 0; i < count; k = ends[i++] + 1) { float[] v = new float[(ends[i] - k + 1) * 2]; for (int j = k; j <= ends[i]; j++) { v[(j - k) * 2] = x[j]; v[(j - k) * 2 + 1] = y[j]; } if (v.length >= 6) out.add(v); }
        return new Glyph(out, width);
    }

    private int axis(int p, int[] flags, int[] out, int small, int same) {
        for (int i = 0, v = 0; i < out.length; i++) { int f = flags[i]; if ((f & small) != 0) { int d = b.get(p++) & 255; v += (f & same) != 0 ? d : -d; } else if ((f & same) == 0) { v += b.getShort(p); p += 2; } out[i] = v; }
        return p;
    }
}
