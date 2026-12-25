package com.paintedprophunt.ui;

import com.paintedprophunt.client.UiBox;

import java.util.ArrayList;
import java.util.List;

/** The match panel: map on the left, settings in one or two columns beside it, message and start below. */
public final class PanelLayout {
    /** Rows of the settings list. Choices take two lines. */
    public enum Row { H_ROUND, SEEKERS, PREPARE, HUNT, AMMO, H_TAUNT, TAUNTS, INTERVAL, RADIUS, H_RULES, ELIMINATION, IDENT, COPY, TOGETHER;
        public boolean heading() { return name().startsWith("H_"); }
        public boolean choice() { return this == ELIMINATION || this == IDENT; }
        public int height() { return heading() ? 17 : choice() ? 35 : 20; }
    }
    public record Placed(Row row, UiBox box) {}

    public final UiBox panel, title, close, picture, mapName, mapSize, mapText, mapButton, players, practice, settings, back, message, side, start;
    /** Settings rows relative to the top left of settings, and the height of all. */
    public final List<Placed> rows = new ArrayList<>();
    public final int content;

    /** sideW: width of the secondary footer button, 0 for none. */
    public PanelLayout(int w, int h, int startW, int sideW, boolean withBack) {
        int pw = Math.min(w - 10, 590), ph = Math.min(h - 10, pw >= 560 ? 296 : 330), px = (w - pw) / 2, py = (h - ph) / 2, in = pw < 380 ? 9 : 12;
        panel = new UiBox(px, py, pw, ph);
        int x = px + in, iw = pw - 2 * in, top = py + in - 1;
        close = new UiBox(px + pw - in - 18, top, 18, 18);
        title = new UiBox(x, top + 2, iw - 24, 14);
        int foot = py + ph - in - 20;
        int backW = pw < 380 ? 44 : 58;
        // The cross at the top does the same, so the message may have the place when it is tight.
        if (sideW > 0 && pw < 380) withBack = false;
        back = withBack ? new UiBox(x, foot, backW, 20) : UiBox.NONE;
        start = new UiBox(x + iw - startW, foot, startW, 20);
        side = sideW == 0 ? UiBox.NONE : new UiBox(start.x() - 5 - sideW, foot, sideW, 20);
        int mr = (sideW == 0 ? start.x() : side.x()) - 6;
        int ml = withBack ? back.right() + 6 : x;
        message = new UiBox(ml, foot - 1, mr - ml, 22);
        int cy = top + 24, ch = foot - 6 - cy, lw = pw < 380 ? 108 : pw < 560 ? 138 : 160;
        UiBox left = new UiBox(x, cy, lw, ch);
        // From the bottom up: practice, players, map button; the picture takes what the texts leave.
        practice = new UiBox(x, left.bottom() - 16, lw, 16);
        players = new UiBox(x, practice.y() - 21, lw, 18);
        mapButton = new UiBox(x, players.y() - 21, lw, 18);
        int free = mapButton.y() - 4 - cy, img = Math.min(lw * 9 / 16, free - 24 - (free > 110 ? 24 : 0));
        picture = new UiBox(x, cy, lw, Math.max(20, img));
        mapName = new UiBox(x, picture.bottom() + 5, lw, 9);
        mapSize = new UiBox(x, mapName.bottom() + 2, lw, 9);
        int ty = mapSize.bottom() + 4;
        mapText = new UiBox(x, ty, lw, Math.max(0, (mapButton.y() - 3 - ty) / 11 * 11));
        int sx = x + lw + (pw < 380 ? 8 : 14), sw = x + iw - sx;
        boolean two = sw >= 370;
        int colW = two ? (sw - 18) / 2 : sw - 10, yy = 0, cx = 0, max = 0;
        for (Row r : Row.values()) {
            if (two && r == Row.H_RULES) { cx = colW + 18; yy = 0; }
            rows.add(new Placed(r, new UiBox(cx, yy, colW, r.height())));
            yy += r.height(); max = Math.max(max, yy);
        }
        content = max;
        settings = new UiBox(sx, cy, two ? sw : sw - 10, ch);
    }

    // ---- inside a row ----
    public static UiBox stepper(UiBox r) { int w = Math.min(84, Math.max(72, r.w() * 45 / 100)); return new UiBox(r.right() - w, r.y() + 2, w, 16); }
    public static UiBox toggle(UiBox r) { return new UiBox(r.right() - 28, r.y() + 3, 28, 14); }
    public static UiBox choice(UiBox r) { return new UiBox(r.x(), r.y() + 14, r.w(), 17); }
    public static int labelWidth(Row row, UiBox r) { return row.choice() || row.heading() ? r.w() : (row == Row.TAUNTS || row == Row.COPY || row == Row.TOGETHER ? toggle(r) : stepper(r)).x() - r.x() - 5; }
}
