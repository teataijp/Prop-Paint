package com.paintedprophunt.editor;

import java.util.Arrays;

/**
 * Turns the way of the mouse over the screen into lines on one face. The way is followed in small steps, whatever the time between two mouse
 * events. A straight way stays straight on a flat face, so only the ends of each visible run are sent and PaintOp fills in between. Where the
 * way crosses the face's edge the line ends exactly there; where something nearer covers the face, or beyond the edge, the brush is lifted.
 */
public final class StrokePath {
    public static final int ON = 0, COVERED = 1, NOWHERE = 2;
    /** Paint position under a screen point on the plane of the stroke's face, into out[0], out[1]. */
    public interface Probe { int at(double sx, double sy, double[] out); }
    public interface Brush { void line(int[] points); void lift(); }

    private final int w, h; private final double step; private final Probe probe; private final Brush brush;
    private double sx, sy, px, py;
    private boolean on, down;
    private int[] run = new int[16]; private int n;
    private final double[] q = new double[2], seg = new double[4];

    /** w, h: the face's canvas. step: distance between probes in screen units. */
    public StrokePath(int w, int h, double step, Probe probe, Brush brush) { this.w = w; this.h = h; this.step = step; this.probe = probe; this.brush = brush; }

    public void start(double x, double y) {
        sx = x; sy = y; on = probe.at(x, y, q) == ON; px = q[0]; py = q[1];
        if (on && px >= 0 && py >= 0 && px < w && py < h) { add(px, py); down = true; }
        flush();
    }

    public void to(double x, double y) {
        double dx = x - sx, dy = y - sy; int k = (int) Math.min(400, Math.ceil(Math.sqrt(dx * dx + dy * dy) / step));
        if (k == 0) return;
        double x0 = sx, y0 = sy;
        for (int i = 1; i <= k; i++) {
            boolean was = on; on = probe.at(x0 + dx * i / k, y0 + dy * i / k, q) == ON;
            if (was && on) segment(px, py, q[0], q[1]);
            else if (on) { up(); segment(q[0], q[1], q[0], q[1]); }
            else up();
            px = q[0]; py = q[1];
        }
        sx = x; sy = y;
        flush();
    }

    private void segment(double ax, double ay, double bx, double by) {
        if (!clip(ax, ay, bx, by)) { up(); return; }
        if (seg[0] != ax || seg[1] != ay) up();
        if (!down) add(seg[0], seg[1]);
        extend(seg[2], seg[3]); down = true;
        if (seg[2] != bx || seg[3] != by) up();
    }

    /** The last point of the run is a moving end. */
    private boolean straight;
    private void add(double x, double y) { put(cell(x, w), cell(y, h)); straight = false; }
    private void extend(double x, double y) {
        int cx = cell(x, w), cy = cell(y, h);
        if (straight) { run[n - 2] = cx; run[n - 1] = cy; return; }
        put(cx, cy); straight = true;
    }
    private void put(int x, int y) { if (n + 2 > run.length) run = Arrays.copyOf(run, n * 2); run[n++] = x; run[n++] = y; }
    private void flush() { if (n > 0) brush.line(Arrays.copyOf(run, n)); n = 0; straight = false; }
    private void up() { flush(); if (down) brush.lift(); down = false; }

    /** Paint pixel of a position; the far edge belongs to the last pixel. */
    static int cell(double v, int size) { return Math.max(0, Math.min(size - 1, (int) Math.floor(v))); }

    /** Part of a line inside the canvas, into seg. */
    private boolean clip(double ax, double ay, double bx, double by) {
        double t0 = 0, t1 = 1, dx = bx - ax, dy = by - ay;
        for (int e = 0; e < 4; e++) {
            double p = e == 0 ? -dx : e == 1 ? dx : e == 2 ? -dy : dy, r = e == 0 ? ax : e == 1 ? w - ax : e == 2 ? ay : h - ay;
            if (Math.abs(p) < 1e-12) { if (r < 0) return false; continue; }
            double t = r / p;
            if (p < 0) t0 = Math.max(t0, t); else t1 = Math.min(t1, t);
        }
        if (t0 > t1) return false;
        seg[0] = t0 == 0 ? ax : ax + dx * t0; seg[1] = t0 == 0 ? ay : ay + dy * t0; seg[2] = t1 == 1 ? bx : ax + dx * t1; seg[3] = t1 == 1 ? by : ay + dy * t1;
        return true;
    }
}
