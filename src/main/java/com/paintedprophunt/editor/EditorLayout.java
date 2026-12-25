package com.paintedprophunt.editor;

import com.paintedprophunt.client.UiBox;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Places of everything in the editor, in GUI pixels. The top middle (clock), the strip above the bottom 24 pixels in the middle (taunt
 * warning) and the middle of the screen (model) stay free. Works from 280 x 160 on. Names of controls are listed in docs/TESTING.md.
 */
public final class EditorLayout {
    public static final int M = 4, MATE_ROW = 20, HINT_LINE = 12, PAD = 7, HEAD = 25;
    public final int w, h;
    /** Everything that can be clicked, by name, only what is visible. */
    public final Map<String, UiBox> controls = new LinkedHashMap<>();
    /** Sheets of paper below the controls; NONE when absent. */
    public final UiBox tools, extra, palette, turn, recents, mates, hints, painting;
    /** Inside the palette: the active colour, its name, and one cell's size. */
    public final UiBox active, label, sizeValue;
    public final int cell, slot, mateRows;

    public EditorLayout(int w, int h, EditorState s) {
        this.w = w; this.h = h;
        put("undo", M, M, 20, 20); put("redo", M + 21, M, 20, 20); put("help", M + 42, M, 15, 20);
        if (s.mates) put("partners", M + 58, M, 22, 20);

        // left: tools, below them the size of the brush
        int t = Math.clamp((h - 28 - 50 - 8) / 4, 18, 24), y = M + 24;
        String[] four = {"pencil", "eraser", "eyedropper", "fill"};
        for (int i = 0; i < 4; i++) put(four[i], M + 2, y + 2 + i * t, 22, t - 1);
        int sy = y + 4 * t + 4;
        put("larger", M + 2, sy, 22, 14); sizeValue = put("size", M + 2, sy + 15, 22, 17); put("smaller", M + 2, sy + 33, 22, 14);
        tools = new UiBox(M, y, 26, sy + 49 - y);
        int left = M + 26;
        if (s.pasteTools) {
            String[] six = {"select", "copy", "paste", "flip_h", "flip_v", "rotate"}; int e = Math.clamp((h - y - 26) / 6, 17, 22);
            for (int i = 0; i < 6; i++) put(six[i], left + 4, y + 2 + i * e, 20, e - 1);
            extra = new UiBox(left + 2, y, 24, 6 * e + 3); left += 26;
        } else extra = UiBox.NONE;

        // right: palette, below it the turntable
        int pad = PAD, head = HEAD, turnH = 26;
        cell = Math.clamp(Math.min((int) (w * .28) - 2 * pad - 3, h - 2 * M - head - 2 * pad - turnH - 26) / 16, 4, 12);
        int pw = 16 * cell + 3 + 2 * pad, px = w - M - pw;
        if (s.folded) {
            int fx = w - M - 26;
            palette = new UiBox(fx, M, 26, 46); active = new UiBox(fx + 4, M + 4, 18, 18); label = UiBox.NONE; put("fold", fx + 5, M + 25, 16, 16);
        } else {
            palette = new UiBox(px, M, pw, head + 16 * cell + pad); active = new UiBox(px + pad, M + 7, 26, 14); label = new UiBox(px + pad + 31, M + 7, pw - 2 * pad - 50, 14);
            put("fold", px + pw - pad - 15, M + 6, 16, 16);
            for (int i = 0; i < 256; i++) { int ramp = i / 8, col = ramp / 16; put(SWATCHES[i], px + pad + col * (8 * cell + 3) + i % 8 * cell, M + head + ramp % 16 * cell, cell, cell); }
        }
        int tw = Math.max(106, Math.min(pw, 130)), tx = w - M - tw, ty = h - M - turnH;
        turn = new UiBox(tx, ty, tw, turnH);
        put("turn_left", tx + 3, ty + 4, 16, 18); put("turn_right", tx + 20, ty + 4, 16, 18);
        put("turn", tx + 38, ty + 3, tw - 76, 20);
        put("turn_up", tx + tw - 36, ty + 4, 16, 18); put("turn_down", tx + tw - 19, ty + 4, 16, 18);
        if (s.turned) put("reset", tx, ty - 23, tw, 19);

        // bottom: recent colours, as many as fit between the sheets
        slot = w >= 420 ? 12 : 10;
        int lo = left + 6, hi = tx - 6, n = Math.min(s.recent.size(), Math.max(0, (hi - lo - 8) / slot));
        if (n > 0) {
            int rw = n * slot + 7, rx = Math.clamp((w - rw) / 2, lo, Math.max(lo, hi - rw));
            recents = new UiBox(rx, h - M - slot - 6, rw, slot + 6);
            for (int i = 0; i < n; i++) put("recent " + (i + 1), rx + 4 + i * slot, recents.y() + 3, slot - 1, slot);
        } else recents = UiBox.NONE;

        // over the world at the upper left: at most one of partner list, "painting ..." and hints
        int nx = left + 5, ny = y, room = Math.min(150, (s.folded ? w - 34 : px) - nx - 6);
        UiBox list = UiBox.NONE, note = UiBox.NONE, help = UiBox.NONE; int rows = 0;
        if (s.mates && s.matesOpen) {
            rows = Math.min(Math.max(1, s.partners.size()), Math.max(2, (h - ny - 60) / MATE_ROW)); list = new UiBox(nx, ny, room, rows * MATE_ROW + 24);
            for (int i = 0; i < rows && i + s.matesScroll < s.partners.size(); i++) {
                EditorState.Partner p = s.partners.get(i + s.matesScroll); int by = ny + 21 + i * MATE_ROW, r = nx + room - 4;
                switch (p.state()) {
                    case ASK -> put("ask " + p.name(), r - 18, by, 18, 18);
                    case WAITING -> put("stop " + p.name(), r - 18, by, 18, 18);
                    case ASKS_ME -> { put("accept " + p.name(), r - 37, by, 18, 18); put("decline " + p.name(), r - 18, by, 18, 18); }
                    case MAY_PAINT -> { if (!p.painting()) put("paint " + p.name(), r - 37, by, 18, 18); put("stop " + p.name(), r - 18, by, 18, 18); }
                    case GUEST -> put("stop " + p.name(), r - 18, by, 18, 18);
                }
            }
        } else if (!s.painting.isEmpty()) { note = new UiBox(nx, ny, room, 40); put("own", nx + 5, ny + 18, room - 10, 17); }
        else if (!s.hints.isEmpty()) {
            int k = Math.min(s.hints.size(), Math.max(1, (h / 2 - ny) / HINT_LINE));
            int hw = Math.min(s.hintWidth + 14, (s.folded ? w - 34 : px) - nx - 6);
            if (nx + hw > w / 2 - 42) ny = Math.max(ny, 44); // never over the clock
            help = new UiBox(nx, ny, hw, k * HINT_LINE + 9);
        }
        mates = list; painting = note; hints = help; mateRows = rows;
    }

    private UiBox put(String name, int x, int y, int w, int h) { UiBox b = new UiBox(x, y, w, h); controls.put(name, b); return b; }
    private static final String[] SWATCHES = new String[256];
    static { for (int i = 0; i < 256; i++) SWATCHES[i] = String.format("#%06x", Swatches.RGB[i]); }

    /** Name of the control at a point, or null. */
    public String at(double x, double y) {
        // swatches are found by calculation: 256 of them would be searched for every mouse movement
        if (palette.has(x, y) && cell > 0 && label != UiBox.NONE && y >= palette.y() + HEAD) { int i = swatch(x, y); return i < 0 ? null : SWATCHES[i]; }
        for (Map.Entry<String, UiBox> e : controls.entrySet()) if (e.getKey().charAt(0) != '#' && e.getValue().has(x, y)) return e.getKey();
        return null;
    }
    private int swatch(double x, double y) {
        int dx = (int) x - palette.x() - PAD, r = ((int) y - palette.y() - HEAD) / cell, c = dx < 8 * cell ? dx / cell : (dx - 3) / cell;
        if (dx < 0 || r > 15 || c > 15 || dx >= 8 * cell && dx < 8 * cell + 3) return -1;
        return (c / 8 * 16 + r) * 8 + c % 8;
    }
    /** On paper, so a click must not reach the world. */
    public boolean covers(double x, double y) {
        return tools.has(x, y) || extra.has(x, y) || palette.has(x, y) || turn.has(x, y) || recents.has(x, y) || mates.has(x, y) || painting.has(x, y) || at(x, y) != null;
    }
    public Map<String, int[]> boxes() { Map<String, int[]> m = new LinkedHashMap<>(); controls.forEach((k, b) -> m.put(k, new int[]{b.x(), b.y(), b.w(), b.h()})); return m; }
}
