package com.paintedprophunt.editor.client;

import com.paintedprophunt.client.Ui;
import com.paintedprophunt.client.UiArt;
import com.paintedprophunt.client.UiBox;
import com.paintedprophunt.editor.EditorLayout;
import com.paintedprophunt.editor.EditorState;
import com.paintedprophunt.editor.EditorState.Tool;
import com.paintedprophunt.editor.Swatches;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Map;

/** Draws the desk around the model: tools, palette, recent colours, turntable, partner list. Knows only EditorState and EditorLayout. */
final class Chrome {
    private Chrome() {}
    private static final Map<String, UiArt> ICONS = Map.ofEntries(Map.entry("undo", UiArt.I_UNDO), Map.entry("redo", UiArt.I_REDO), Map.entry("partners", UiArt.I_PLAYERS),
            Map.entry("pencil", UiArt.I_PENCIL), Map.entry("eraser", UiArt.I_ERASER), Map.entry("eyedropper", UiArt.I_DROPPER), Map.entry("fill", UiArt.I_BUCKET), Map.entry("larger", UiArt.I_PLUS), Map.entry("smaller", UiArt.I_MINUS),
            Map.entry("select", UiArt.I_SELECT), Map.entry("copy", UiArt.I_COPY), Map.entry("paste", UiArt.I_PASTE), Map.entry("flip_h", UiArt.I_FLIP_H), Map.entry("flip_v", UiArt.I_FLIP_V), Map.entry("rotate", UiArt.I_TURN),
            Map.entry("turn_left", UiArt.I_LEFT), Map.entry("turn_right", UiArt.I_RIGHT), Map.entry("turn_up", UiArt.I_UP), Map.entry("turn_down", UiArt.I_DOWN));

    static String tr(String key, Object... args) { return Ui.tr("editor.paintedprophunt." + key, args); }

    static boolean enabled(EditorState s, String name) {
        return switch (name) {
            case "undo" -> s.undo && !s.paused; case "redo" -> s.redo && !s.paused;
            case "copy" -> s.selection; case "paste", "flip_h", "flip_v", "rotate" -> s.clip;
            case "smaller" -> s.size > 1; case "larger" -> s.size < EditorState.MAX_SIZE;
            default -> true;
        };
    }

    /** hover: control under the mouse, down: control being pressed; both may be null. */
    static void draw(GuiGraphics g, EditorLayout l, EditorState s, String hover, String down) {
        Ui.tag(g, l.tools, Ui.CREAM);
        if (!l.extra.empty()) Ui.tag(g, l.extra, Ui.CREAM);
        for (String n : new String[]{"undo", "redo"}) button(g, l, s, n, hover, down, Ui.SKY, false);
        Ui.button(g, l.controls.get("help"), "?", null, 0, state(s, "help", hover, down) | (l.hints.empty() ? 0 : Ui.ON));
        if (s.mates) { button(g, l, s, "partners", hover, down, 0, s.matesOpen); badge(g, l.controls.get("partners"), s.waiting()); }
        for (Tool t : Tool.values()) if (l.controls.containsKey(t.id)) tool(g, l, s, t, hover, down);
        for (String n : new String[]{"copy", "flip_h", "flip_v", "rotate"}) if (l.controls.containsKey(n)) button(g, l, s, n, hover, down, Ui.MINT, false);
        size(g, l, s, hover, down);
        palette(g, l, s, hover);
        turntable(g, l, s, hover, down);
        recents(g, l, s, hover);
        if (!l.mates.empty()) mates(g, l, s, hover, down);
        if (!l.painting.empty()) {
            Ui.tag(g, l.painting, Ui.NOTE); Ui.tape(g, l.painting.right() - 14, l.painting.y() + 1, 30, 8, 0xC0FFA3B8);
            Ui.text(g, Ui.fit(tr("painting", s.painting), Ui.Type.BOLD, l.painting.w() - 14), l.painting.x() + 7, l.painting.y() + 6, Ui.Type.BOLD, Ui.INK);
            UiBox b = l.controls.get("own"); Ui.button(g, b, Ui.fit(tr("own"), Ui.Type.BOLD, b.w() - 8), null, Ui.SUN, state(s, "own", hover, down));
        }
        if (!l.hints.empty()) {
            Ui.tag(g, l.hints, Ui.NOTE); int y = l.hints.y() + 6;
            for (int i = 0; i < (l.hints.h() - 9) / EditorLayout.HINT_LINE; i++, y += EditorLayout.HINT_LINE) Ui.text(g, Ui.fit(hint(s.hints.get(i)), Ui.Type.HAND, l.hints.w() - 12), l.hints.x() + 7, y, Ui.Type.HAND, Ui.INK);
        }
    }

    static String hint(EditorState.Hint h) { return tr("hint." + h.name().toLowerCase(java.util.Locale.ROOT)); }
    private static int state(EditorState s, String n, String hover, String down) { return (n.equals(hover) ? Ui.HOVER : 0) | (n.equals(down) ? Ui.DOWN : 0) | (enabled(s, n) ? 0 : Ui.OFF); }
    private static void button(GuiGraphics g, EditorLayout l, EditorState s, String n, String hover, String down, int paint, boolean on) { Ui.button(g, l.controls.get(n), "", ICONS.get(n), paint, state(s, n, hover, down) | (on ? Ui.ON : 0)); }
    private static void badge(GuiGraphics g, UiBox b, int n) {
        if (n == 0) return;
        UiBox r = new UiBox(b.right() - 6, b.y() - 2, 11, 11);
        Ui.slice(g, UiArt.PAINT_FULL, r.x(), r.y(), r.w(), r.h(), Ui.RED); Ui.centred(g, "" + Math.min(n, 9), r.midX() + .5f, r.y() + 2, Ui.Type.BOLD, Ui.INK);
    }

    /** The chosen tool is pulled out of its place, painted and framed; the others lie on the paper. */
    private static void tool(GuiGraphics g, EditorLayout l, EditorState s, Tool t, String hover, String down) {
        UiBox b = l.controls.get(t.id); boolean on = s.tool == t; UiArt i = ICONS.get(t.id); int st = state(s, t.id, hover, down);
        if (on) { b = new UiBox(b.x(), b.y() - 1, b.w() + 7, b.h() + 2); Ui.button(g, b, "", null, Ui.SUN, Ui.ON); }
        else if ((st & (Ui.HOVER | Ui.OFF)) == Ui.HOVER) Ui.slice(g, UiArt.PAINT_FULL, b.x() + 1, b.y() + 1, b.w() - 2, b.h() - 2, Ui.NOTE);
        Ui.art(g, i, on ? b.x() + 8 : b.x() + (b.w() - i.w) / 2, b.y() + (b.h() - i.h) / 2, (st & Ui.OFF) != 0 ? 0x60FFFFFF : Ui.WHITE);
        // what will come out of it
        if (on && (t == Tool.PENCIL || t == Tool.FILL)) Ui.swatch(g, new UiBox(b.right() - 6, b.bottom() - 8, 7, 7), s.colour, 0);
    }

    private static void size(GuiGraphics g, EditorLayout l, EditorState s, String hover, String down) {
        button(g, l, s, "larger", hover, down, 0, false); button(g, l, s, "smaller", hover, down, 0, false);
        UiBox b = l.sizeValue; boolean hot = "size".equals(hover) || "size".equals(down);
        if (hot) Ui.slice(g, UiArt.PAINT_FULL, b.x() + 1, b.y() + 1, b.w() - 2, b.h() - 2, Ui.NOTE);
        String n = "" + s.size; Ui.centred(g, n, b.midX() + .5f, b.y() + 3, Ui.Type.BOLD, Ui.INK);
        float t = (s.size - 1) / (EditorState.MAX_SIZE - 1f); Ui.fill(g, b.x() + 3, b.bottom() - 4, b.w() - 6, 2, 0x4035293F); Ui.fill(g, b.x() + 3, b.bottom() - 4, Math.max(1, (b.w() - 6) * t), 2, Ui.INK);
    }

    private static void palette(GuiGraphics g, EditorLayout l, EditorState s, String hover) {
        UiBox p = l.palette; Ui.panel(g, p);
        Ui.swatch(g, l.active, s.colour, 0);
        UiBox f = l.controls.get("fold"); Ui.button(g, f, "", s.folded ? UiArt.I_LEFT : UiArt.I_RIGHT, 0, "fold".equals(hover) ? Ui.HOVER : 0);
        if (s.folded) return;
        int at = hover != null && hover.charAt(0) == '#' ? Swatches.index(Integer.parseInt(hover.substring(1), 16)) : -1, show = at >= 0 ? at : Swatches.index(s.colour);
        String name = show < 0 ? tr("ramp.sampled") : tr("ramp." + Swatches.NAMES[show / 8]);
        for (int i = 1; i >= 0 && l.label.w() > 20; i--) if (i == 0 || Ui.width(name, Ui.Type.BOLD) <= l.label.w()) { Ui.text(g, i == 1 ? name : Ui.fit(name, Ui.Type.BOLD, l.label.w()), l.label.x(), l.label.y() + 4, Ui.Type.BOLD, Ui.INK); break; }
        int c = l.cell, x0 = p.x() + EditorLayout.PAD, y0 = p.y() + EditorLayout.HEAD;
        CELLS.fill(x0 - 1, y0 - 1, 8 * c + 2, 16 * c + 2, Ui.INK); CELLS.fill(x0 + 8 * c + 2, y0 - 1, 8 * c + 2, 16 * c + 2, Ui.INK);
        for (int i = 0; i < 256; i++) CELLS.fill(cx(l, i), cy(l, i), c, c, 0xFF000000 | Swatches.RGB[i]);
        CELLS.draw(g);
        int on = Swatches.index(s.colour);
        if (at >= 0 && at != on) frame(g, cx(l, at), cy(l, at), c, c, Ui.WHITE);
        if (on >= 0) frame(g, cx(l, on), cy(l, on), c, c, Ui.SUN);
    }
    private static int cx(EditorLayout l, int i) { int col = i / 8 / 16; return l.palette.x() + EditorLayout.PAD + col * (8 * l.cell + 3) + i % 8 * l.cell; }
    private static int cy(EditorLayout l, int i) { return l.palette.y() + EditorLayout.HEAD + i / 8 % 16 * l.cell; }
    private static void frame(GuiGraphics g, int x, int y, int w, int h, int colour) { edge(x - 2, y - 2, w + 4, h + 4, Ui.INK); edge(x - 1, y - 1, w + 2, h + 2, colour); CELLS.draw(g); }
    private static void edge(int x, int y, int w, int h, int c) { CELLS.fill(x, y, w, 1, c); CELLS.fill(x, y + h - 1, w, 1, c); CELLS.fill(x, y + 1, 1, h - 2, c); CELLS.fill(x + w - 1, y + 1, 1, h - 2, c); }
    private static final class Cells { final Marks m = new Marks(); void fill(float x, float y, float w, float h, int c) { m.quad(x, y, x, y + h, x + w, y + h, x + w, y, c); } void draw(GuiGraphics g) { m.draw(g); } }
    private static final Cells CELLS = new Cells();

    private static void turntable(GuiGraphics g, EditorLayout l, EditorState s, String hover, String down) {
        Ui.tag(g, l.turn, Ui.CREAM);
        for (String n : new String[]{"turn_left", "turn_right", "turn_up", "turn_down"}) button(g, l, s, n, hover, down, 0, false);
        UiBox p = l.controls.get("turn"); boolean hot = "turn".equals(hover) || "turn".equals(down); int w = Math.min(p.w(), 60), h = w * 20 / 72;
        if (hot) Ui.slice(g, UiArt.PAINT_FULL, p.x(), p.y(), p.w(), p.h(), Ui.NOTE);
        Ui.art(g, UiArt.TURNTABLE, p.midX() - w / 2f, p.bottom() - h - 1, w, h, Ui.WHITE); Ui.art(g, UiArt.I_ORBIT, p.midX() - 8, p.y() + 1, Ui.WHITE);
        UiBox r = l.controls.get("reset");
        if (r != null) Ui.button(g, r, Ui.fit(tr("reset"), Ui.Type.BOLD, r.w() - 28), UiArt.I_RESET, Ui.SUN, state(s, "reset", hover, down));
    }

    private static void recents(GuiGraphics g, EditorLayout l, EditorState s, String hover) {
        if (l.recents.empty()) return;
        Ui.tag(g, l.recents, Ui.CREAM);
        for (int i = 0; i < s.recent.size(); i++) { UiBox b = l.controls.get("recent " + (i + 1)); if (b == null) break; Ui.swatch(g, b, s.recent.get(i), ("recent " + (i + 1)).equals(hover) ? Ui.HOVER : 0); }
        int on = s.recent.indexOf(s.colour); UiBox b = on < 0 ? null : l.controls.get("recent " + (on + 1));
        if (b != null) frame(g, b.x(), b.y(), b.w(), b.h(), Ui.SUN);
    }

    private static void mates(GuiGraphics g, EditorLayout l, EditorState s, String hover, String down) {
        UiBox m = l.mates; Ui.panel(g, m);
        Ui.text(g, Ui.fit(tr("partners"), Ui.Type.BOLD, m.w() - 14), m.x() + 7, m.y() + 8, Ui.Type.BOLD, Ui.INK);
        if (s.partners.isEmpty()) { Ui.text(g, Ui.fit(tr("partners.none"), Ui.Type.HAND, m.w() - 14), m.x() + 7, m.y() + 27, Ui.Type.HAND, Ui.INK_SOFT); return; }
        for (int i = 0; i < l.mateRows && i + s.matesScroll < s.partners.size(); i++) {
            EditorState.Partner p = s.partners.get(i + s.matesScroll); int y = m.y() + 21 + i * EditorLayout.MATE_ROW, buttons = p.state() == EditorState.Mate.ASKS_ME || p.state() == EditorState.Mate.MAY_PAINT && !p.painting() ? 42 : 23, w = m.w() - buttons - 9;
            if (p.painting()) Ui.slice(g, UiArt.PAINT_FULL, m.x() + 3, y, m.w() - buttons - 5, 18, Ui.NOTE);
            Ui.text(g, Ui.fit(p.name(), Ui.Type.BOLD, w), m.x() + 7, y + 1, Ui.Type.BOLD, Ui.INK);
            Ui.text(g, Ui.fit(tr("mate." + p.state().name().toLowerCase(java.util.Locale.ROOT)), Ui.Type.HAND, w), m.x() + 7, y + 10, Ui.Type.HAND, Ui.INK_SOFT);
            icon(g, l, s, "ask " + p.name(), UiArt.I_PENCIL, Ui.SKY, hover, down); icon(g, l, s, "accept " + p.name(), UiArt.I_CHECK, Ui.LEAF, hover, down); icon(g, l, s, "decline " + p.name(), UiArt.I_CLOSE, 0, hover, down);
            icon(g, l, s, "paint " + p.name(), UiArt.I_BRUSHES, Ui.SUN, hover, down); icon(g, l, s, "stop " + p.name(), UiArt.I_CLOSE, 0, hover, down);
        }
        if (s.partners.size() > l.mateRows) Ui.right(g, (s.matesScroll + 1) + "-" + Math.min(s.partners.size(), s.matesScroll + l.mateRows) + " / " + s.partners.size(), m.right() - 7, m.y() + 8, Ui.Type.HAND, Ui.INK_SOFT);
    }
    private static void icon(GuiGraphics g, EditorLayout l, EditorState s, String n, UiArt i, int paint, String hover, String down) { UiBox b = l.controls.get(n); if (b != null) Ui.button(g, b, "", i, paint, state(s, n, hover, down)); }

    /** Explanation of a control, or null. */
    static String tip(EditorState s, String n) {
        if (n == null || n.equals("own") || n.equals("reset")) return n != null && n.equals("reset") ? tr("tip.reset") : null;
        if (n.charAt(0) == '#' || n.startsWith("recent ")) return null;
        int space = n.indexOf(' ');
        return space > 0 ? tr("tip.mate." + n.substring(0, space), n.substring(space + 1)) : tr("tip." + n);
    }

    /** Colour under the eyedropper beside the mouse; rgb -1 for nothing. */
    static void loupe(GuiGraphics g, float x, float y, int rgb, int w) {
        float bx = x + 9 + 18 > w ? x - 27 : x + 9, by = Math.max(2, y - 25);
        Ui.tag(g, new UiBox(Math.round(bx), Math.round(by), 18, 18), Ui.SHEET);
        if (rgb >= 0) Ui.swatch(g, new UiBox(Math.round(bx) + 2, Math.round(by) + 2, 14, 14), rgb, 0); else Ui.art(g, UiArt.I_CLOSE, Math.round(bx) + 1, Math.round(by) + 1, 0x80FFFFFF);
    }
    static void notice(GuiGraphics g, String text, int w, int h) {
        List<String> l = Ui.wrap(text, Ui.Type.BOLD, Math.min(210, w / 2), 3); int m = 0; for (String x : l) m = Math.max(m, (int) Ui.width(x, Ui.Type.BOLD));
        UiBox b = new UiBox((w - m - 18) / 2, h - 58 - l.size() * 11 - 9, m + 18, l.size() * 11 + 9);
        Ui.tag(g, b, Ui.NOTE); for (int i = 0; i < l.size(); i++) Ui.centred(g, l.get(i), b.midX(), b.y() + 6 + i * 11, Ui.Type.BOLD, Ui.INK);
    }
}
