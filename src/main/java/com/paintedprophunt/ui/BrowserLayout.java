package com.paintedprophunt.ui;

import com.paintedprophunt.client.UiBox;

/** Centred pop-up with a scrolling grid; also used for the list of players with one wide column. */
public final class BrowserLayout {
    public final UiBox panel, title, close, search, view;
    public final int columns, cardW, cardH, gap;

    /** count cards; list = rows of 22 px instead of picture cards. */
    public BrowserLayout(int w, int h, int count, boolean withSearch, boolean list) {
        int pw = Math.min(w - 16, list ? 280 : 510), in = pw < 380 ? 9 : 12, iw = pw - 2 * in - 9;
        gap = list ? 3 : 7;
        columns = list ? 1 : Math.max(1, Math.min(3, (iw + gap) / (128 + gap)));
        cardW = (iw - gap * (columns - 1)) / columns;
        cardH = list ? 22 : cardW * 9 / 16 + 56;
        int need = 26 + 2 * in + rows(count) * (cardH + gap) - gap;
        int ph = Math.max(Math.min(110, h - 12), Math.min(h - 12, Math.min(need, 345)));
        panel = new UiBox((w - pw) / 2, (h - ph) / 2, pw, ph);
        int x = panel.x() + in, y = panel.y() + in - 1;
        close = new UiBox(panel.right() - in - 18, y, 18, 18);
        int sw = withSearch ? Math.min(150, iw * 2 / 5) : 0;
        search = withSearch ? new UiBox(close.x() - 6 - sw, y, sw, 18) : UiBox.NONE;
        title = new UiBox(x, y + 2, (withSearch ? search.x() : close.x()) - 6 - x, 14);
        view = new UiBox(x, y + 25, iw, panel.bottom() - in - y - 25);
    }
    public int rows(int count) { return Math.max(1, (count + columns - 1) / columns); }
    public int content(int count) { return rows(count) * (cardH + gap) - gap; }
    /** Card i at scroll offset 0. */
    public UiBox card(int i) { return new UiBox(view.x() + i % columns * (cardW + gap), view.y() + i / columns * (cardH + gap), cardW, cardH); }
}
