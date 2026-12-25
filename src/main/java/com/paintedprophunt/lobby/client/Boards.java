package com.paintedprophunt.lobby.client;

import com.paintedprophunt.core.MatchSettings;
import com.paintedprophunt.lobby.client.Pen.Art;

import java.util.Locale;

/** Layout of everything lettered on the desk. Origin of each board is its middle. Pure drawing calls, so the offline preview shows exactly this. */
final class Boards {
    private Boards() {}
    /** Faint pencil. Opaque on purpose: Iris may draw letters before the paper under them, and glassy ones would show the room behind. */
    private static final int FAINT = 0xFFBAB1B6;
    /** Points per block: pages, place cards, name plates. */
    static final float PAGE = 21, CARD = 16, PLATE = 40;
    static final float PICTURE_W = 264, PICTURE_H = 148.5f, PICTURE_X = -PICTURE_W / 2, PICTURE_Y = -132;
    /** Names and values of settings are the panel's own, so both always read the same. */
    private static final String K = "paintedprophunt.lobby.", U = "paintedprophunt.ui.";

    /** Left page: the chosen map. The picture itself is drawn by the caller at PICTURE_*, on layer 3. */
    static void map(Pen p, String name, String description, int min, int max, String problem, boolean picture) {
        p.fill(PICTURE_X - 6, PICTURE_Y - 4, PICTURE_W + 16, PICTURE_H + 16, 0x30241A30, 0);
        p.sheet(PICTURE_X - 8, PICTURE_Y - 8, PICTURE_W + 16, PICTURE_H + 16, Pen.SHEET, 3, 1);
        if (!picture) { p.fill(PICTURE_X, PICTURE_Y, PICTURE_W, PICTURE_H, 0xFFEBDDC2, 2); p.centred("?", 0, -86, 60, 100, true, FAINT, 3); }
        p.art(Art.TAPE, PICTURE_X - 18, PICTURE_Y - 17, 62, 17, 0xE0FFC52E, 4); p.art(Art.TAPE, PICTURE_X + PICTURE_W - 44, PICTURE_Y - 17, 62, 17, 0xE086DCC8, 4);
        // The lowest fifth of both pages stays free: START floats in front of it.
        String[] title = p.width(name, 15, true) > 250 ? halves(name) : new String[]{name}; boolean two = title.length > 1; float cap = two ? 15 : 22, w = 0;
        for (String t : title) w = Math.max(w, Math.min(280, p.width(t, cap, true) + 40));
        p.art(Art.BRUSH, -w / 2, 25, w, two ? 39 : 31, Pen.SUN, 1);
        for (int i = 0; i < title.length; i++) p.centred(title[i], 0, 29 + i * 17, cap, 250, true, Pen.INK, 2);
        float y = two ? 69 : 61;
        if (problem != null) p.paragraph(problem, 0, y, 10, 14, 280, two ? 2 : 3, Pen.RED_INK, 1);
        else {
            p.paragraph(description, 0, y, 9.5f, 13.5f, 284, two ? 1 : 2, Pen.INK, 1);
            // a note stuck on the corner of the picture
            String n = min == max ? p.tr(K + "players_exact", min) : p.tr(K + "players", min, max); float nw = p.width(n, 9, false) + 34, x = PICTURE_X - 4;
            p.sheet(x, -8, nw, 24, Pen.NOTE, 1.5f, 5); p.art(Art.PEOPLE, x + 6, -5, 17, 17, Pen.INK, 7); p.text(n, x + 26, -1, 9, false, Pen.INK, 7);
        }
    }
    /** A long name in two lines, broken at the space nearest to its middle. */
    private static String[] halves(String s) {
        int best = -1;
        for (int i = s.indexOf(' '); i >= 0; i = s.indexOf(' ', i + 1)) if (best < 0 || Math.abs(i - s.length() / 2) < Math.abs(best - s.length() / 2)) best = i;
        return best < 0 ? new String[]{s} : new String[]{s.substring(0, best), s.substring(best + 1)};
    }

    private static final String[] ROWS = {"seekers", "prepare", "hunt", "ammo", "interval", "elimination"};
    /** Right page: the six settings everybody asks about, large enough for a half size player at the spawn. The panel shows the others. */
    static void settings(Pen p, MatchSettings s, String key) {
        p.art(Art.BRUSH, -112, -143, 224, 34, Pen.MINT, 0);
        p.centred(p.tr(K + "settings"), 0, -138, 22, 240, true, Pen.INK, 1);
        float y = -96;
        for (int i = 0; i < ROWS.length; i++, y += 26) {
            String v = value(p, s, i), l = p.tr(U + "set." + ROWS[i]);
            float vc = p.shrink(v, 14, 140, false); v = p.cut(v, vc, 140, false); float vw = p.width(v, vc, false);
            float lc = p.shrink(l, 14, 268 - vw, false); l = p.cut(l, lc, 268 - vw, false);
            p.text(l, -140, y, lc, false, Pen.INK, 1); p.text(v, 142 - vw, y, vc, false, Pen.INK, 1);
            for (float x = -134 + p.width(l, lc, false), end = 136 - vw; x < end; x += 7) p.fill(x, y + 11.5f, 2, 2, 0xFFB1A9AE, 0);
        }
        p.art(Art.LINE_H, -140, 62, 280, 3, Pen.INK, 0);
        p.paragraph(p.tr(K + "panel_hint", key), 0, 71, 10, 15, 280, 2, Pen.INK, 1);
    }
    private static String value(Pen p, MatchSettings s, int row) {
        return switch (row) {
            case 0 -> "" + s.seekers(); case 1 -> time(s.prepareSeconds()); case 2 -> time(s.huntSeconds());
            case 3 -> s.infiniteAmmo() ? p.tr(U + "ammo.infinite") : p.tr(U + (s.ammo() == 1 ? "ammo.one" : "ammo.each"), s.ammo());
            case 4 -> s.forcedTaunts() ? time(s.tauntInterval()) : p.tr(U + "off");
            default -> p.tr(U + "elim." + s.elimination().name().toLowerCase(Locale.ROOT));
        };
    }
    static String time(long seconds) { return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60; }

    /** What to do at a place, on its card. The name floats above in large letters. */
    static void card(Pen p, String text, float blocks) { p.paragraph(text, 0, -7, 5.6f, 8.6f, blocks * CARD - 7, 2, Pen.INK, 0); }

    /** Name plate on a pot: 116 x 74 points. */
    static void plate(Pen p, String name, long survived, double view, boolean survivor, int tape) {
        p.fill(-56, -34, 116, 74, 0x40241A30, 0); p.sheet(-58, -37, 116, 74, Pen.SHEET, 2, 1);
        p.art(Art.TAPE, -20, -43, 40, 12, tape, 3);
        p.centred(name, 0, -26, 15, 106, true, Pen.INK, 3);
        line(p, survivor ? Art.STAR : Art.CLOCK, survivor ? 0xFFE09A00 : Pen.INK, p.tr(K + (survivor ? "survived_all" : "survived"), time(survived / 20)), -3);
        line(p, Art.EYE, Pen.INK, p.tr(K + "in_view", time((long) (view / 20))), 15);
    }
    private static void line(Pen p, Art icon, int tint, String s, float y) {
        float c = p.shrink(s, 9, 88, false); s = p.cut(s, c, 88, false); float w = p.width(s, c, false) + 17;
        p.art(icon, -w / 2, y - 2, 13, 13, tint, 3); p.text(s, -w / 2 + 17, y + (9 - c) / 2, c, false, Pen.INK, 3);
    }
    /** Stands without a work: a blank sheet waits on them, 100 x 100 points, and the plate says for whom. */
    static void waiting(Pen p, int tape) {
        p.fill(-46, -44, 96, 96, 0x40241A30, 0); p.sheet(-48, -48, 96, 96, Pen.SHEET, 2.5f, 1); p.art(Art.TAPE, -22, -50, 44, 13, tape, 3);
        p.centred("?", 0, -24, 50, 80, true, FAINT, 3);
    }
    static void reserved(Pen p) { p.sheet(-56, -26, 112, 52, Pen.SHEET, 2, 1); p.centred(p.tr(K + "reserved"), 0, -16, 13, 98, true, Pen.INK, 3); p.centred(p.tr(K + "reserved_for"), 0, 6, 7.5f, 100, false, Pen.INK, 3); }
    /** Name alone, for the back of a pot. */
    static void back(Pen p, String name) { p.sheet(-50, -16, 100, 32, Pen.SHEET, 2, 1); p.centred(name, 0, -8, 15, 90, true, Pen.INK, 3); }
    /** Arrow on a page button, 40 points wide. */
    static void turner(Pen p, boolean forward) { p.art(Art.ARROW, forward ? -15 : 15, -15, forward ? 30 : -30, 30, Pen.INK, 0); }
    static void pageNumber(Pen p, int page, int pages) { p.sheet(-28, -14, 56, 28, Pen.NOTE, 2, 0); p.centred(page + " / " + pages, 0, -7, 14, 48, true, Pen.INK, 2); }
}
