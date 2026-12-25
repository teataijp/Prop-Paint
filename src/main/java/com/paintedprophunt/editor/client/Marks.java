package com.paintedprophunt.editor.client;

import com.paintedprophunt.client.Ui;
import com.paintedprophunt.client.UiArt;
import net.minecraft.client.gui.GuiGraphics;

/** Lines and filled quads at any angle over the world, collected and drawn in one go. Positions are GUI pixels. */
final class Marks {
    private float[] q = new float[16 * 64]; private int[] c = new int[64]; private int n;

    void quad(float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy, int colour) {
        if (n == c.length) { q = java.util.Arrays.copyOf(q, q.length * 2); c = java.util.Arrays.copyOf(c, n * 2); }
        int i = n * 16; float u = UiArt.SWATCH.x + 6, v = UiArt.SWATCH.y + 6;
        // both windings are possible after projection, and the sheet is drawn with back faces culled
        boolean flip = (bx - ax) * (dy - ay) - (by - ay) * (dx - ax) > 0;
        put(i, ax, ay, u, v); put(i + 4, flip ? dx : bx, flip ? dy : by, u, v); put(i + 8, cx, cy, u, v); put(i + 12, flip ? bx : dx, flip ? by : dy, u, v);
        c[n++] = colour;
    }
    private void put(int i, float x, float y, float u, float v) { q[i] = x; q[i + 1] = y; q[i + 2] = u; q[i + 3] = v; }

    /** Line of a width in GUI pixels with square ends. */
    void line(float ax, float ay, float bx, float by, float width, int colour) {
        float dx = bx - ax, dy = by - ay, l = (float) Math.sqrt(dx * dx + dy * dy);
        if (l < 1e-3f) { dx = 1; dy = 0; } else { dx /= l; dy /= l; }
        float k = width / 2, ex = dx * k, ey = dy * k;
        ax -= ex; ay -= ey; bx += ex; by += ey;
        quad(ax + ey, ay - ex, ax - ey, ay + ex, bx - ey, by + ex, bx + ey, by - ex, colour);
    }
    /** Closed outline through four points (x, y, x, y, ...): dark below, light on top, so it shows on every colour. */
    void outline(float[] p, float unit, int light) {
        for (int pass = 0; pass < 2; pass++) for (int i = 0; i < 4; i++) { int a = i * 2, b = (i + 1) % 4 * 2; line(p[a], p[a + 1], p[b], p[b + 1], pass == 0 ? 4.4f * unit : 2f * unit, pass == 0 ? 0xC035293F : light); }
    }
    void dashes(float[] p, float unit, int light, float phase) {
        for (int i = 0; i < 4; i++) {
            int a = i * 2, b = (i + 1) % 4 * 2; float dx = p[b] - p[a], dy = p[b + 1] - p[a + 1], l = (float) Math.sqrt(dx * dx + dy * dy), s = 8 * unit;
            line(p[a], p[a + 1], p[b], p[b + 1], 2.4f * unit, 0xD035293F);
            int count = 0;
            for (float t = -phase * s * 2; t < l && count++ < 400; t += s * 2) { float t0 = Math.max(0, t), t1 = Math.min(l, t + s); if (t1 > t0) line(p[a] + dx * t0 / l, p[a + 1] + dy * t0 / l, p[a] + dx * t1 / l, p[a + 1] + dy * t1 / l, 1.4f * unit, light); }
        }
    }
    void draw(GuiGraphics g) { if (n > 0) Ui.backend.quads(g, q, c, n); n = 0; }
}
