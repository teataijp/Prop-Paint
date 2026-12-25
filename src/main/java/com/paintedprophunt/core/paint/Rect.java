package com.paintedprophunt.core.paint;

/** Pixel rectangle. */
public record Rect(int x, int y, int w, int h) {
    public Rect union(Rect o) {
        if (o == null) return this;
        int x0 = Math.min(x, o.x), y0 = Math.min(y, o.y);
        return new Rect(x0, y0, Math.max(x + w, o.x + o.w) - x0, Math.max(y + h, o.y + o.h) - y0);
    }

    /** Grows while pixels are visited. */
    static final class Builder {
        private int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = -1, y1 = -1;
        void add(int x, int y) { if (x < x0) x0 = x; if (y < y0) y0 = y; if (x > x1) x1 = x; if (y > y1) y1 = y; }
        /** Null when nothing was added. */
        Rect build() { return x1 < 0 ? null : new Rect(x0, y0, x1 - x0 + 1, y1 - y0 + 1); }
    }
}
