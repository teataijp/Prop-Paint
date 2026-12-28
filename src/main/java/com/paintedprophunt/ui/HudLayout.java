package com.paintedprophunt.ui;

import com.paintedprophunt.client.UiBox;

/**
 * Places of everything on the HUD. Input are the screen and the natural widths of the texts; output never overlaps and never leaves the
 * screen from 320 x 240 on. The bottom 24 px in the middle belong to the hotbar and stay free.
 */
public final class HudLayout {
    public static final int M = 5, ROW = 16;
    public final int w, h;
    public final UiBox clock, count, role, name, keys, taunt, ammo, spectate, pause, reason, lock, test;
    /** Upper end of the notes at the right, and their greatest width. */
    public final int toastY, toastW;
    /** Lower end of the elimination notes in the middle. */
    public final int noticeBottom, noticeW;
    /** Middle of the crosshair and of the large announcements. */
    public final int cx, cy, announceY;

    /** Text widths include the element's own icons and padding. A width of 0 leaves the element out. keyRows rows of keys. */
    public record In(int w, int h, int clockW, boolean tall, int countW, int roleW, int nameW, int keysW, int keyRows, int tauntW, int ammoW, int spectateW, int pauseW, int reasonW, int reasonLines, int testW) {}

    public HudLayout(In i) {
        w = i.w; h = i.h; cx = w / 2; cy = h / 2;
        int ch = i.tall ? 36 : 24;
        clock = box(cx - i.clockW / 2, 3, i.clockW, ch);
        int side = Math.max(40, (w - Math.max(i.clockW, 60)) / 2 - 2 * M);
        count = box(M, M, Math.min(i.countW, side), 24);
        role = right(M + 1, Math.min(i.roleW, side), 24, w);
        test = box(M, M + 28, Math.min(i.testW, side), 17);
        toastY = M + 34; toastW = Math.min(210, w / 2 - 20);
        pause = box(cx - Math.min(i.pauseW, w - 2 * M) / 2, 44, Math.min(i.pauseW, w - 2 * M), 26);
        taunt = box(cx - i.tauntW / 2, taunt(i, h), i.tauntW, 24);
        // The middle column is as wide as its widest member; the corners take what is left.
        int mid = Math.max(Math.max(i.tauntW, 124), i.spectateW), corner = (w - mid) / 2 - M - 2;
        name = box(M, h - M - 24, Math.min(i.nameW, corner), 24);
        ammo = right(h - M - 26, Math.min(i.ammoW, corner), 26, w);
        int kh = i.keyRows * ROW + 7, bottom = i.ammoW > 0 ? ammo.y() - 5 : h - M;
        // Beside the crosshair there must be room, whatever the scale.
        int kw = Math.min(i.keysW, corner);
        // Too narrow for whole words beside the taunt warning: then above it, for good, so nothing jumps when it comes.
        if (i.keysW > corner) { bottom = Math.min(bottom, taunt(i, h) - 3); kw = Math.min(i.keysW, w / 2 - 22 - M); }
        keys = i.keysW == 0 || i.keyRows == 0 ? UiBox.NONE : right(bottom - kh, kw, kh, w);
        spectate = box(cx - Math.min(i.spectateW, w - 2 * M) / 2, h - M - 42, Math.min(i.spectateW, w - 2 * M), 42);
        noticeBottom = h - 26; noticeW = Math.min(230, w - 2 * Math.max(corner(i), keys.empty() ? 0 : kw + M) - 2 * M);
        lock = box(cx - 8, cy + 15, 16, 16);
        int rh = i.reasonLines * 11 + 7, rw = Math.min(i.reasonW, w - 2 * M);
        UiBox below = box(cx - rw / 2, Math.min(cy + 34, taunt(i, h) - rh - 3), rw, rh);
        // On small windows the hints reach in from the side; the note makes room.
        reason = below.overlaps(keys) ? box(Math.max(M, keys.x() - 4 - rw), below.y(), Math.min(rw, keys.x() - 4 - M), rh) : below;
        announceY = Math.max(74, h / 4 + 14);
    }
    /** Taunt warning while a sheet is open: below it if there is room, else on its upper edge between title and cross. */
    public static UiBox warning(int w, int h, int tauntW, UiBox sheet) {
        int below = h - sheet.bottom();
        // A narrow sheet's title reaches the middle, so there the note moves towards the cross.
        int x = below < 28 && sheet.w() < 380 ? sheet.right() - 36 - tauntW : w / 2 - tauntW / 2;
        return new UiBox(x, below >= 28 ? sheet.bottom() + (below - 24) / 2 : 1, tauntW, 24);
    }
    /** Greatest text width of a refusal. */
    public static int reasonText(int w) { return Math.min(220, w * 44 / 100); }
    /** A hider who watches others has both: the warning stands on the note. */
    private static int taunt(In i, int h) { return i.spectateW > 0 ? h - M - 42 - 27 : h - 48; }
    private static int corner(In i) { return i.ammoW > 0 ? Math.min(i.ammoW, i.w / 3) + M : 0; }
    private static UiBox box(int x, int y, int w, int h) { return w <= 0 || h <= 0 ? UiBox.NONE : new UiBox(x, y, w, h); }
    private static UiBox right(int y, int w, int h, int sw) { return box(sw - M - w, y, w, h); }
}
