package com.paintedprophunt.lobby.client;

/** What the boards of the desk are drawn with. x runs right, y down, in points; layer 0 lies on the wall, higher ones in front of it. Colours are 0xAARRGGBB. */
interface Pen {
    int INK = 0xFF35293F, SOFT = 0xFF75677B, SHEET = 0xFFFFFBF1, CREAM = 0xFFFBEBC8, NOTE = 0xFFFFE27D, SUN = 0xFFFFC52E, LEAF = 0xFF6CCB74, SKY = 0xFF62B9F5, RED = 0xFFFF7A63, VIOLET = 0xFFB493F0, PINK = 0xFFFFA3B8, MINT = 0xFF86DCC8, RED_INK = 0xFFC22F1B;

    /** Places on textures/lobby/sheet.png, made by tools/assets/lobby.py: x, y, w, h of 512 x 512. */
    enum Art {
        SOLID(4, 4, 4, 4), LINE_H(0, 16, 500, 10), LINE_V(500, 32, 10, 470), TAPE(0, 32, 160, 44), BRUSH(0, 80, 320, 64), ARROW(0, 150, 96, 96), CLOCK(100, 150, 48, 48), EYE(150, 150, 48, 48), STAR(200, 150, 48, 48), PEOPLE(250, 150, 48, 48);
        final int x, y, w, h;
        Art(int x, int y, int w, int h) { this.x = x; this.y = y; this.w = w; this.h = h; }
    }

    /** mirrored left to right when w is negative; then x is the right edge. */
    void art(Art a, float x, float y, float w, float h, int colour, int layer);
    /** y is the top of a capital letter, cap its height. */
    void text(String s, float x, float y, float cap, boolean marker, int colour, int layer);
    float width(String s, float cap, boolean marker);
    String tr(String key, Object... args);

    // ---- composed ----
    default void fill(float x, float y, float w, float h, int c, int layer) { art(Art.SOLID, x, y, w, h, c, layer); }
    /** Sheet of paper with a pencil frame. */
    default void sheet(float x, float y, float w, float h, int paper, float line, int layer) {
        fill(x, y, w, h, paper, layer);
        if (line <= 0) return;
        art(Art.LINE_H, x, y, w, line, INK, layer + 1); art(Art.LINE_H, x, y + h - line, w, line, INK, layer + 1); art(Art.LINE_V, x, y, line, h, INK, layer + 1); art(Art.LINE_V, x + w - line, y, line, h, INK, layer + 1);
    }
    /** Centred, made smaller when it is too wide, cut with an ellipsis below six tenths. Returns the size used. */
    default float centred(String s, float cx, float y, float cap, float max, boolean marker, int c, int layer) {
        float k = shrink(s, cap, max, marker); s = cut(s, k, max, marker);
        text(s, cx - width(s, k, marker) / 2, y + (cap - k) / 2, k, marker, c, layer);
        return k;
    }
    default float shrink(String s, float cap, float max, boolean marker) { float w = width(s, cap, marker); return w <= max ? cap : Math.max(cap * .6f, cap * max / w); }
    default String cut(String s, float cap, float max, boolean marker) {
        if (width(s, cap, marker) <= max + 1.5f) return s; // widths do not shrink quite evenly with the size
        int n = s.length();
        while (n > 0 && width(s.substring(0, n).stripTrailing() + "…", cap, marker) > max) n--;
        return s.substring(0, n).stripTrailing() + "…";
    }
    /** Centred lines broken at spaces, at most lines of them. Returns the y below. */
    default float paragraph(String s, float cx, float y, float cap, float step, float max, int lines, int c, int layer) {
        String rest = s.strip();
        for (int i = 0; i < lines && !rest.isEmpty(); i++, y += step) {
            int end = rest.length();
            if (width(rest, cap, false) > max) {
                if (i == lines - 1) { centred(cut(rest, cap, max, false), cx, y, cap, max, false, c, layer); return y + step; }
                end = 1; while (end < rest.length() && width(rest.substring(0, end + 1), cap, false) <= max) end++;
                int sp = rest.lastIndexOf(' ', end); if (sp > 0) end = sp;
            }
            centred(rest.substring(0, end).stripTrailing(), cx, y, cap, max, false, c, layer);
            rest = rest.substring(end).stripLeading();
        }
        return y;
    }
}
