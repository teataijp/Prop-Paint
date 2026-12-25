package com.paintedprophunt.client;

import com.paintedprophunt.client.Ui.Type;
import com.paintedprophunt.core.MatchSettings;
import com.paintedprophunt.ui.PanelLayout.Row;
import com.paintedprophunt.ui.SettingsEdit;
import net.minecraft.client.gui.GuiGraphics;

/**
 * The live settings as a list to read. Used in the panel for guests and on the settings board in the lobby. For the board:
 * Ui.inWorld(pose, light, g -> SettingsSheet.board(g, new UiBox(0, 0, 240, 180))).
 */
public final class SettingsSheet {
    private static final Row[] ROWS = {Row.SEEKERS, Row.PREPARE, Row.HUNT, Row.AMMO, Row.TAUNTS, Row.INTERVAL, Row.RADIUS, Row.ELIMINATION, Row.IDENT, Row.COPY, Row.TOGETHER};
    private SettingsSheet() {}

    public static String label(Row r) { return Ui.tr("paintedprophunt.ui.set." + r.name().toLowerCase(java.util.Locale.ROOT)); }
    /** short: as it stands in a control. */
    public static String value(MatchSettings s, Row r, boolean brief) {
        int v = SettingsEdit.get(s, r);
        return switch (r) {
            case SEEKERS -> "" + v;
            case PREPARE, HUNT, INTERVAL -> SettingsEdit.time(v);
            case AMMO -> v == 0 ? brief ? "∞" : Ui.tr("paintedprophunt.ui.ammo.infinite") : brief ? "" + v : Ui.tr(v == 1 ? "paintedprophunt.ui.ammo.one" : "paintedprophunt.ui.ammo.each", v);
            case RADIUS -> brief ? "" + v : Ui.tr("paintedprophunt.ui.blocks", v);
            case ELIMINATION -> Ui.tr("paintedprophunt.ui.elim." + s.elimination().name().toLowerCase(java.util.Locale.ROOT));
            case IDENT -> Ui.tr("paintedprophunt.ui.ident." + s.ident().name().toLowerCase(java.util.Locale.ROOT));
            default -> Ui.tr(v == 0 ? "paintedprophunt.ui.off" : "paintedprophunt.ui.on");
        };
    }
    public static ClientState.MapCard map(String id) { for (var m : ClientState.maps) if (m.id().equals(id)) return m; return null; }
    public static String mapName(String id) { var m = map(id); return m == null ? id.substring(id.indexOf(':') + 1).replace('_', ' ') : m.name(); }

    /** Height draw() needs at full spacing. */
    public static int height(int w) { return (w >= 330 ? (ROWS.length + 1) / 2 : ROWS.length) * 15; }
    /** Label, dotted line and value per setting; closes up when the box is low, in two columns when it is wide. */
    public static void draw(GuiGraphics g, UiBox b, MatchSettings s) {
        int cols = b.w() >= 330 ? 2 : 1, per = (ROWS.length + cols - 1) / cols, step = Math.max(9, Math.min(15, b.h() / per));
        for (int i = 0; i < ROWS.length; i++) {
            UiBox c = b.col(i / per, cols, 18);
            int y = c.y() + i % per * step + (step - 7) / 2;
            Row r = ROWS[i];
            boolean on = SettingsEdit.enabled(s, r);
            String v = Ui.fit(on ? value(s, r, false) : "–", Type.BOLD, c.w() * .6f), l = Ui.fit(label(r), Type.HAND, c.w() - Ui.width(v, Type.BOLD) - 8);
            Ui.text(g, l, c.x(), y, Type.HAND, on ? Ui.INK : Ui.INK_SOFT);
            Ui.right(g, v, c.right(), y, Type.BOLD, on ? Ui.INK : Ui.INK_SOFT);
            for (float x = c.x() + Ui.width(l, Type.HAND) + 3, end = c.right() - Ui.width(v, Type.BOLD) - 3; x < end; x += 4) Ui.fill(g, x, y + 6, 1, 1, 0x7035293F);
        }
    }
    /** Complete board with heading and map name, for the world. */
    public static void board(GuiGraphics g, UiBox b) {
        Ui.panel(g, b);
        Ui.tape(g, b.midX(), b.y() + 1, 56, -2, Ui.alpha(Ui.MINT, .9f));
        Ui.centred(g, Ui.fit(mapName(ClientState.settings.map()), Type.MARKER, b.w() - 24), b.x() + b.w() / 2f, b.y() + 14, Type.MARKER, Ui.INK);
        Ui.rule(g, b.x() + 12, b.y() + 33, b.w() - 24);
        draw(g, new UiBox(b.x() + 14, b.y() + 41, b.w() - 28, b.h() - 52), ClientState.settings);
    }
}
