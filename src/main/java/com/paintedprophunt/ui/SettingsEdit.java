package com.paintedprophunt.ui;

import com.paintedprophunt.core.ElimMode;
import com.paintedprophunt.core.IdentMode;
import com.paintedprophunt.core.MatchSettings;
import com.paintedprophunt.ui.PanelLayout.Row;

/** Reads and changes single settings by their row. Limits are those of MatchSettings itself. */
public final class SettingsEdit {
    private SettingsEdit() {}

    public static int get(MatchSettings s, Row r) {
        return switch (r) {
            case SEEKERS -> s.seekers(); case PREPARE -> s.prepareSeconds(); case HUNT -> s.huntSeconds(); case AMMO -> s.ammo();
            case TAUNTS -> s.forcedTaunts() ? 1 : 0; case INTERVAL -> s.tauntInterval(); case RADIUS -> s.tauntRadius();
            case ELIMINATION -> s.elimination().ordinal(); case IDENT -> s.ident().ordinal(); case COPY -> s.copyPaste() ? 1 : 0; case TOGETHER -> s.collaboration() ? 1 : 0;
            default -> 0;
        };
    }
    public static MatchSettings with(MatchSettings s, Row r, int v) {
        boolean on = v != 0;
        return new MatchSettings(s.map(), r == Row.SEEKERS ? v : s.seekers(), r == Row.PREPARE ? v : s.prepareSeconds(), r == Row.HUNT ? v : s.huntSeconds(), r == Row.AMMO ? v : s.ammo(),
                r == Row.TAUNTS ? on : s.forcedTaunts(), r == Row.INTERVAL ? v : s.tauntInterval(), r == Row.RADIUS ? v : s.tauntRadius(),
                r == Row.ELIMINATION ? ElimMode.values()[Math.floorMod(v, ElimMode.values().length)] : s.elimination(), r == Row.IDENT ? IdentMode.values()[Math.floorMod(v, IdentMode.values().length)] : s.ident(),
                r == Row.COPY ? on : s.copyPaste(), r == Row.TOGETHER ? on : s.collaboration());
    }
    public static MatchSettings withMap(MatchSettings s, String map) {
        return new MatchSettings(map, s.seekers(), s.prepareSeconds(), s.huntSeconds(), s.ammo(), s.forcedTaunts(), s.tauntInterval(), s.tauntRadius(), s.elimination(), s.ident(), s.copyPaste(), s.collaboration());
    }
    public static boolean seconds(Row r) { return r == Row.PREPARE || r == Row.HUNT || r == Row.INTERVAL; }
    /** Whether the row's control does anything with these settings. */
    public static boolean enabled(MatchSettings s, Row r) { return r != Row.INTERVAL || s.forcedTaunts(); }

    /** One press of plus (dir 1) or minus (dir -1): goes to the next round number. */
    public static int step(Row r, int v, int dir, boolean big) {
        int at = dir > 0 ? v : v - 1;
        int k = switch (r) {
            case PREPARE, HUNT, INTERVAL -> big ? 60 : at < 60 ? 5 : at < 300 ? 15 : 60;
            case RADIUS -> big ? 16 : 4;
            case AMMO -> big ? 10 : 1;
            default -> 1;
        };
        return dir > 0 ? Math.floorDiv(v, k) * k + k : Math.ceilDiv(v, k) * k - k;
    }
    /** "90", "1:30" or -1 when it is no number. */
    public static int parse(String s) {
        try {
            int c = s.indexOf(':');
            if (c < 0) return Math.min(9999, Integer.parseInt(s));
            return Math.min(9999, (c == 0 ? 0 : Integer.parseInt(s.substring(0, c))) * 60 + (c == s.length() - 1 ? 0 : Integer.parseInt(s.substring(c + 1))));
        } catch (NumberFormatException e) { return -1; }
    }
    public static String time(int s) { return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60; }
    /** Active ticks for display: "5.3 s", from a minute on "1:07". Rounded down, so nothing looks longer than it was. */
    public static String span(double ticks) {
        double s = Math.max(0, ticks) / 20;
        if (s >= 60) return time((int) s);
        int tenths = (int) Math.floor(s * 10 + 1e-6);
        return tenths / 10 + "." + tenths % 10 + " s";
    }
}
