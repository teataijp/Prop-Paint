package com.paintedprophunt.core.paint;

/**
 * One deterministic change to exactly one face. Client prediction, server and observers run the same code, so equal ops on equal pixels give
 * equal pixels. w and h are the size of the face; everything outside it is clipped. Colours are 0xFFRRGGBB, or 0 for unpainted.
 */
public sealed interface PaintOp {
    int MAX_BRUSH = 32, MAX_POINTS = 256, MAX_STEPS = 4096, TILE = 64, MARGIN = 32;

    int surface();
    int w();
    int h();
    /** Reports every covered pixel, already clipped, possibly more than once. */
    void raster(Plot plot);
    /** Why this op is malformed, or null. Server side check before anything is allocated. */
    String problem();
    /** Work and bandwidth estimate in pixels. */
    int cost();

    /** Row y, columns x0 (inclusive) to x1 (exclusive). */
    interface Plot { void span(int y, int x0, int x1, int argb); }

    /** Applies to a canvas of matching size. Returns the rectangle of pixels that really changed, or null. */
    default Rect apply(Canvas c) {
        if (c.w != w() || c.h != h()) throw new IllegalArgumentException("face is " + c.w + "x" + c.h + ", op is " + w() + "x" + h());
        Rect.Builder r = new Rect.Builder();
        raster((y, x0, x1, argb) -> {
            for (int x = x0, i = y * c.w + x0; x < x1; x++, i++) if (c.px[i] != argb) { c.px[i] = argb; r.add(x, y); }
        });
        return r.build();
    }

    /** First pixel covered by a square brush centred on c. The brush covers size pixels from there; the editor's cursor uses the same rule. */
    static int brushMin(int c, int size) { return c - size / 2; }
    static boolean colour(int argb) { return argb == 0 || argb >>> 24 == 0xFF; }

    private static String face(int surface, int w, int h) {
        return surface == 0 ? "surface" : w < 1 || h < 1 || w > Canvas.MAX_SIDE || h > Canvas.MAX_SIDE ? "size" : null;
    }
    private static String block(int surface, int w, int h, int x, int y, int bw, int bh, int[] px) {
        String s = face(surface, w, h);
        if (s != null) return s;
        if (bw < 1 || bh < 1 || bw > TILE || bh > TILE || px.length != bw * bh) return "size";
        if (x <= -TILE || y <= -TILE || x >= w || y >= h) return "bounds";
        for (int p : px) if (!colour(p)) return "colour";
        return null;
    }

    /** Square brush dragged along points (x0, y0, x1, y1, ...). colour 0 erases. A continued drag repeats the last point of the previous op first. */
    record Stroke(int surface, int w, int h, int argb, int size, int[] points) implements PaintOp {
        @Override public String problem() {
            String s = face(surface, w, h);
            if (s != null) return s;
            if (!colour(argb)) return "colour";
            if (size < 1 || size > MAX_BRUSH) return "brush";
            if (points.length < 2 || (points.length & 1) != 0 || points.length > MAX_POINTS * 2) return "points";
            for (int i = 0; i < points.length; i++) if (points[i] < -MARGIN || points[i] >= ((i & 1) == 0 ? w : h) + MARGIN) return "bounds";
            return steps(points) > MAX_STEPS ? "length" : null;
        }
        static int steps(int[] p) {
            int n = 0;
            for (int i = 2; i < p.length; i += 2) n += Math.max(Math.abs(p[i] - p[i - 2]), Math.abs(p[i + 1] - p[i - 1]));
            return n;
        }
        @Override public int cost() { return size * size + steps(points) * size * 2 + points.length; }

        @Override public void raster(Plot plot) {
            int x = points[0], y = points[1];
            for (int i = 0, t = brushMin(y, size); i < size; i++) row(plot, t + i, brushMin(x, size));
            for (int i = 2; i < points.length; i += 2) {
                int tx = points[i], ty = points[i + 1], dx = Math.abs(tx - x), dy = -Math.abs(ty - y), sx = x < tx ? 1 : -1, sy = y < ty ? 1 : -1, err = dx + dy;
                // Bresenham; after the first full stamp every step only adds the leading column and row of the square
                while (x != tx || y != ty) {
                    int e2 = 2 * err;
                    boolean mx = e2 >= dy, my = e2 <= dx;
                    if (mx) { err += dy; x += sx; }
                    if (my) { err += dx; y += sy; }
                    int left = brushMin(x, size), top = brushMin(y, size);
                    if (my) row(plot, sy > 0 ? top + size - 1 : top, left);
                    if (mx) {
                        int cx = sx > 0 ? left + size - 1 : left;
                        if (cx >= 0 && cx < w) for (int r = Math.max(0, top), end = Math.min(h, top + size); r < end; r++) plot.span(r, cx, cx + 1, argb);
                    }
                }
            }
        }
        private void row(Plot plot, int y, int left) {
            int a = Math.max(0, left), b = Math.min(w, left + size);
            if (y >= 0 && y < h && a < b) plot.span(y, a, b, argb);
        }
    }

    /** One colour over the whole face. */
    record Fill(int surface, int w, int h, int argb) implements PaintOp {
        @Override public String problem() { String s = face(surface, w, h); return s != null ? s : colour(argb) ? null : "colour"; }
        @Override public int cost() { return w * h; }
        @Override public void raster(Plot plot) { for (int y = 0; y < h; y++) plot.span(y, 0, w, argb); }
    }

    /** Copied pixels put down with their top left corner at x, y. Unpainted source pixels leave the destination alone. At most TILE x TILE; larger pastes are several ops of one gesture. */
    record Paste(int surface, int w, int h, int x, int y, int bw, int bh, int[] px) implements PaintOp {
        @Override public String problem() { return block(surface, w, h, x, y, bw, bh, px); }
        @Override public int cost() { return bw * bh * 8; }
        @Override public void raster(Plot plot) { pixels(plot, w, h, x, y, bw, bh, px, true); }
    }

    /** Exact pixels of a rectangle, unpainted ones included. Only the server makes these (undo, redo). */
    record Region(int surface, int w, int h, int x, int y, int bw, int bh, int[] px) implements PaintOp {
        @Override public String problem() { return block(surface, w, h, x, y, bw, bh, px); }
        @Override public int cost() { return bw * bh * 8; }
        @Override public void raster(Plot plot) { pixels(plot, w, h, x, y, bw, bh, px, false); }
    }

    private static void pixels(Plot plot, int w, int h, int x, int y, int bw, int bh, int[] px, boolean skipBlank) {
        for (int r = Math.max(0, -y); r < bh && y + r < h; r++)
            for (int c = Math.max(0, -x), end = Math.min(bw, w - x); c < end; ) {
                int from = c, v = px[r * bw + c];
                while (++c < end && px[r * bw + c] == v) {}
                if (v != 0 || !skipBlank) plot.span(y + r, x + from, x + c, v);
            }
    }
}
