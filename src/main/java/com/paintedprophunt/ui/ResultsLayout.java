package com.paintedprophunt.ui;

import com.paintedprophunt.client.UiBox;

/** One cell per hider, all alike, as large as the screen allows. Falls back to pages when cells would become unreadable. */
public final class ResultsLayout {
    public static final int MIN_W = 72, MIN_H = 45;
    /** Below this height the times stand beside the model instead of under it. */
    public static final int BESIDE = 92;
    public final UiBox panel, banner, subtitle, grid, footer, action, previous, next, pageText;
    public final int columns, rowsPerPage, perPage, pages, cellW, cellH;
    private final int gap;

    public ResultsLayout(int w, int h, int n, int bannerW, int actionW) {
        int pw = Math.min(w - 10, 780), top = 14;
        gap = w < 500 || n > 24 ? 4 : 7;
        int ph = Math.min(h - top - 5, 420), py = top + (h - top - 5 - ph) / 2;
        panel = new UiBox((w - pw) / 2, py, pw, ph);
        int bw = Math.min(bannerW, pw - 24);
        banner = new UiBox(w / 2 - bw / 2, py - 9, bw, 26);
        subtitle = new UiBox(panel.x() + 10, py + 20, pw - 20, 9);
        footer = new UiBox(panel.x() + 10, panel.bottom() - 29, pw - 20, 20);
        UiBox g = new UiBox(panel.x() + 8, py + 33, pw - 16, footer.y() - 5 - py - 33);
        int maxCols = Math.max(1, (g.w() + gap) / (MIN_W + gap)), maxRows = Math.max(1, (g.h() + gap) / (MIN_H + gap));
        n = Math.max(1, n); perPage = Math.min(n, maxCols * maxRows); pages = (n + perPage - 1) / perPage;
        int best = 1; double score = -1;
        for (int c = 1; c <= maxCols; c++) {
            int r = (perPage + c - 1) / c;
            if (r > maxRows) continue;
            double cw = Math.min(170, (g.w() - gap * (c - 1)) / (double) c), ch = Math.min(230, (g.h() - gap * (r - 1)) / (double) r), s = model(cw, ch) - .001 * (c * r - perPage);
            if (s > score) { score = s; best = c; }
        }
        columns = best; rowsPerPage = (perPage + best - 1) / best;
        cellW = Math.min(170, (g.w() - gap * (columns - 1)) / columns); cellH = Math.min(230, (g.h() - gap * (rowsPerPage - 1)) / rowsPerPage);
        int gh = rowsPerPage * (cellH + gap) - gap;
        grid = new UiBox(g.x(), g.y() + (g.h() - gh) / 2, g.w(), gh);
        action = new UiBox(footer.right() - actionW, footer.y(), actionW, 20);
        previous = pages > 1 ? new UiBox(footer.x(), footer.y() + 1, 18, 18) : UiBox.NONE;
        pageText = pages > 1 ? new UiBox(previous.right() + 2, footer.y() + 6, 34, 9) : UiBox.NONE;
        next = pages > 1 ? new UiBox(pageText.right() + 2, footer.y() + 1, 18, 18) : UiBox.NONE;
    }
    /** Room for the model in a cell. */
    private static double model(double w, double h) { return h < BESIDE ? Math.min(w - 47, h - 18) : Math.min(w - 10, (h - 48) * .85); }
    /** Cell i of the shown page, which holds count cells. The last row is centred. */
    public UiBox cell(int i, int count) {
        int row = i / columns, col = i % columns, inRow = Math.min(columns, count - row * columns), rw = inRow * (cellW + gap) - gap;
        return new UiBox(grid.x() + (grid.w() - rw) / 2 + col * (cellW + gap), grid.y() + row * (cellH + gap), cellW, cellH);
    }
    /** Place of the countdown text in the footer. */
    public UiBox waiting() { int x = pages > 1 ? next.right() + 6 : footer.x(); return new UiBox(x, footer.y(), action.x() - 8 - x, 20); }
}
