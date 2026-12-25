package com.paintedprophunt.scenery.client;

/** Boxes in a binary tree, for lines. Built once, read only. */
final class Bvh {
    /** Tests one thing against the line and answers the distance it leaves to search: smaller after a hit, negative to stop. */
    interface Leaf { double test(int index, double max); }
    private static final int LEAF = 4;
    private final float[] lim; private final int[] first, count, right, order; private int nodes;

    /** boxes: six numbers each, low then high corner. */
    Bvh(float[] boxes) {
        int n = boxes.length / 6; order = new int[n]; for (int i = 0; i < n; i++) order[i] = i;
        int max = Math.max(1, n * 2); lim = new float[max * 6]; first = new int[max]; count = new int[max]; right = new int[max];
        if (n > 0) build(boxes, 0, n);
    }

    private int build(float[] b, int from, int to) {
        int me = nodes++; float[] l = {9e9f, 9e9f, 9e9f, -9e9f, -9e9f, -9e9f}, m = {9e9f, 9e9f, 9e9f, -9e9f, -9e9f, -9e9f};
        for (int i = from; i < to; i++) for (int a = 0, k = order[i] * 6; a < 3; a++) { l[a] = Math.min(l[a], b[k + a]); l[a + 3] = Math.max(l[a + 3], b[k + a + 3]); float c = b[k + a] + b[k + a + 3]; m[a] = Math.min(m[a], c); m[a + 3] = Math.max(m[a + 3], c); }
        System.arraycopy(l, 0, lim, me * 6, 6);
        int axis = m[3] - m[0] > m[4] - m[1] ? m[3] - m[0] > m[5] - m[2] ? 0 : 2 : m[4] - m[1] > m[5] - m[2] ? 1 : 2;
        if (to - from <= LEAF) { first[me] = from; count[me] = to - from; return me; }
        // in the middle of the space the centres take up; by number when they all lie together
        float cut = (m[axis] + m[axis + 3]) / 2; int i = from, j = to - 1;
        while (i <= j) { int k = order[i] * 6; if (b[k + axis] + b[k + axis + 3] < cut) i++; else { int t = order[i]; order[i] = order[j]; order[j--] = t; } }
        int mid = i == from || i == to ? (from + to) / 2 : i;
        build(b, from, mid); right[me] = build(b, mid, to); return me;
    }

    double trace(double ox, double oy, double oz, double dx, double dy, double dz, double max, Leaf leaf) { return nodes == 0 ? max : walk(0, ox, oy, oz, 1 / nz(dx), 1 / nz(dy), 1 / nz(dz), max, leaf); }
    private static double nz(double d) { return Math.abs(d) < 1e-12 ? d < 0 ? -1e-12 : 1e-12 : d; }

    private double walk(int n, double ox, double oy, double oz, double ix, double iy, double iz, double max, Leaf leaf) {
        for (;;) {
            int k = n * 6;
            double a = (lim[k] - 1e-5 - ox) * ix, b = (lim[k + 3] + 1e-5 - ox) * ix, lo = Math.min(a, b), hi = Math.max(a, b);
            a = (lim[k + 1] - 1e-5 - oy) * iy; b = (lim[k + 4] + 1e-5 - oy) * iy; lo = Math.max(lo, Math.min(a, b)); hi = Math.min(hi, Math.max(a, b));
            a = (lim[k + 2] - 1e-5 - oz) * iz; b = (lim[k + 5] + 1e-5 - oz) * iz; lo = Math.max(lo, Math.min(a, b)); hi = Math.min(hi, Math.max(a, b));
            if (hi < 0 || lo > hi || lo > max) return max;
            if (count[n] > 0) { for (int i = first[n], e = i + count[n]; i < e && max >= 0; i++) max = leaf.test(order[i], max); return max; }
            max = walk(n + 1, ox, oy, oz, ix, iy, iz, max, leaf);
            if (max < 0) return max;
            n = right[n];
        }
    }
}
