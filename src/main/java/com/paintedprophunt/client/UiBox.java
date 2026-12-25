package com.paintedprophunt.client;

/** A rectangle in GUI pixels. Free of Minecraft classes, so layouts can be tested without a client. */
public record UiBox(int x, int y, int w, int h) {
    public static final UiBox NONE = new UiBox(0, 0, 0, 0);
    public int right() { return x + w; }
    public int bottom() { return y + h; }
    public int midX() { return x + w / 2; }
    public int midY() { return y + h / 2; }
    public boolean empty() { return w <= 0 || h <= 0; }
    public boolean has(double px, double py) { return px >= x && py >= y && px < x + w && py < y + h; }
    public UiBox move(int dx, int dy) { return new UiBox(x + dx, y + dy, w, h); }
    public UiBox inset(int d) { return inset(d, d); }
    public UiBox inset(int dx, int dy) { return new UiBox(x + dx, y + dy, w - 2 * dx, h - 2 * dy); }
    public boolean overlaps(UiBox o) { return !empty() && !o.empty() && x < o.right() && o.x < right() && y < o.bottom() && o.y < bottom(); }
    public boolean contains(UiBox o) { return o.x >= x && o.y >= y && o.right() <= right() && o.bottom() <= bottom(); }
    /** Column i of n with a gap between them; widths differ by at most a pixel. */
    public UiBox col(int i, int n, int gap) { int t = w - gap * (n - 1), a = t * i / n, b = t * (i + 1) / n; return new UiBox(x + a + gap * i, y, b - a, h); }
    public UiBox row(int i, int n, int gap) { int t = h - gap * (n - 1), a = t * i / n, b = t * (i + 1) / n; return new UiBox(x, y + a + gap * i, w, b - a); }
    public static UiBox centred(int cx, int cy, int w, int h) { return new UiBox(cx - w / 2, cy - h / 2, w, h); }
}
