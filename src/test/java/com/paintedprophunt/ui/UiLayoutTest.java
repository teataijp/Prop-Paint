package com.paintedprophunt.ui;

import com.paintedprophunt.client.UiBox;
import com.paintedprophunt.core.MatchSettings;
import com.paintedprophunt.ui.PanelLayout.Row;

import java.util.LinkedHashMap;
import java.util.Map;

/** Rectangles of every screen at all window sizes and GUI scales: inside the window, apart from each other, large enough to use. */
public final class UiLayoutTest {
    static int cases;
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
    static void apart(String where, UiBox outer, Map<String, UiBox> b) {
        cases++;
        String[] n = b.keySet().toArray(String[]::new); UiBox[] r = b.values().toArray(UiBox[]::new);
        for (int i = 0; i < n.length; i++) {
            if (r[i].empty()) continue;
            if (!outer.contains(r[i])) check(false, where + ": " + n[i] + " " + r[i] + " leaves " + outer);
            for (int j = i + 1; j < n.length; j++) if (r[i].overlaps(r[j])) check(false, where + ": " + n[i] + " " + r[i] + " covers " + n[j] + " " + r[j]);
        }
    }
    static Map<String, UiBox> map(Object... kv) { Map<String, UiBox> m = new LinkedHashMap<>(); for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], (UiBox) kv[i + 1]); return m; }

    static void hud(int w, int h) {
        UiBox all = new UiBox(0, 0, w, h);
        for (boolean tall : new boolean[]{true, false}) for (int rows = 0; rows <= 6; rows++) for (int name : new int[]{0, 60, 260}) for (int keys : new int[]{90, 190}) for (int mode = 0; mode < 3; mode++) {
            boolean hider = mode == 0, seeker = mode == 1;
            HudLayout l = new HudLayout(new HudLayout.In(w, h, 78, tall, 100, 100, hider ? name : 0, mode == 2 ? 0 : keys, mode == 2 ? 0 : seeker ? Math.min(2, rows) : rows, hider ? 105 : 0, seeker ? 70 : 0, mode == 2 ? 230 : 0, 300, 200, 2, 80));
            UiBox cross = new UiBox(l.cx - 16, l.cy - 16, 32, 32), bar = new UiBox(l.cx - 60, h - 24, 120, 24);
            var m = map("clock", l.clock, "count", l.count, "role", l.role, "name", l.name, "keys", l.keys, "taunt", l.taunt, "ammo", l.ammo, "spectate", l.spectate, "pause", l.pause, "crosshair", cross, "reason", mode == 2 ? UiBox.NONE : l.reason);
            // The test label may share its line with the pause tape on very narrow windows only.
            if (w >= 480) m.put("test", l.test);
            if (mode != 2) m.put("hotbar", bar);
            if (seeker) m.put("notices", new UiBox(l.cx - l.noticeW / 2, l.noticeBottom - 60, l.noticeW, 40));
            if (seeker) m.remove("reason");
            // Six rows of hints on the smallest window reach the height of the crosshair, but stay beside it.
            apart("hud " + w + "x" + h + " mode " + mode + " rows " + rows, all, m);
            check(!l.lock.overlaps(l.reason) && l.lock.y() >= l.cy + 14, "lock icon is free");
            check(hider ? l.taunt.bottom() <= h - 24 && l.taunt.bottom() >= h - 30 : true, "taunt warning directly above the hotbar");
        }
    }
    static void panel(int w, int h) {
        for (int side : new int[]{0, 78}) for (int start : new int[]{96, 108}) for (boolean back : new boolean[]{true, false}) {
            PanelLayout p = new PanelLayout(w, h, start, side, back); String at = "panel " + w + "x" + h;
            check(new UiBox(0, 0, w, h).contains(p.panel), at + " fits");
            var m = map("title", p.title, "close", p.close, "picture", p.picture, "name", p.mapName, "size", p.mapSize, "text", p.mapText, "map button", p.mapButton, "players", p.players, "practice", p.practice, "settings", p.settings, "back", p.back, "side", p.side, "start", p.start);
            if (p.message.w() > 0) m.put("message", p.message);
            apart(at, p.panel, m);
            check(p.picture.h() >= 40 && p.settings.h() >= 100 && p.message.w() >= 50, at + ": enough room " + p.picture + p.settings + p.message);
            var r = new LinkedHashMap<String, UiBox>(); for (var x : p.rows) r.put(x.row().name(), x.box());
            apart(at + " rows", new UiBox(0, 0, p.settings.w(), p.content), r);
            for (var x : p.rows) if (!x.row().heading()) check(PanelLayout.labelWidth(x.row(), x.box()) >= 60, at + " label of " + x.row());
        }
    }
    static void browser(int w, int h) {
        for (int n : new int[]{0, 1, 2, 3, 6, 7, 40}) for (boolean list : new boolean[]{false, true}) {
            BrowserLayout b = new BrowserLayout(w, h, n, n > 6 && !list, list); String at = "browser " + w + "x" + h + " n " + n;
            check(new UiBox(0, 0, w, h).contains(b.panel), at);
            apart(at, b.panel, map("title", b.title, "close", b.close, "search", b.search, "view", b.view, "bar", new UiBox(b.view.right() + 2, b.view.y(), 6, b.view.h())));
            check(b.title.w() >= 80 && b.view.h() >= 60, at + " room");
            var m = new LinkedHashMap<String, UiBox>(); for (int i = 0; i < n; i++) m.put("card " + i, b.card(i));
            apart(at, new UiBox(b.view.x(), b.view.y(), b.view.w(), Math.max(b.content(n), 1)), m);
        }
    }
    static void results(int w, int h) {
        for (int n = 1; n <= 64; n++) {
            ResultsLayout r = new ResultsLayout(w, h, n, 200, 95); String at = "results " + w + "x" + h + " n " + n;
            apart(at, new UiBox(0, 0, w, h), map("banner", r.banner, "subtitle", r.subtitle, "grid", r.grid, "footer", r.footer));
            check(r.panel.contains(r.grid) && r.panel.contains(r.footer), at);
            apart(at, r.footer, map("action", r.action, "previous", r.previous, "text", r.pageText, "next", r.next, "wait", r.waiting()));
            check(r.waiting().w() >= 100, at + " countdown");
            check(r.pages * r.perPage >= n && (r.pages - 1) * r.perPage < n, at + " pages");
            for (int page = 0; page < r.pages; page++) { int k = Math.min(r.perPage, n - page * r.perPage); var m = new LinkedHashMap<String, UiBox>(); for (int i = 0; i < k; i++) m.put("cell " + i, r.cell(i, k)); apart(at, r.grid, m); }
            check(r.cellW >= ResultsLayout.MIN_W && r.cellH >= ResultsLayout.MIN_H, at + " cell size");
            if (n <= (w >= 480 && h >= 270 ? 16 : w >= 427 ? 12 : 8)) check(r.pages == 1, at + " everybody on one page");
        }
    }
    static void settings() {
        MatchSettings d = MatchSettings.DEFAULT;
        for (Row r : Row.values()) if (!r.heading()) for (int v : new int[]{0, 1, 2}) if (r != Row.PREPARE && r != Row.HUNT && r != Row.INTERVAL && r != Row.RADIUS && !(r == Row.SEEKERS && v == 0)) {
            MatchSettings s = SettingsEdit.with(d, r, v); int want = r == Row.TAUNTS || r == Row.COPY || r == Row.TOGETHER ? Math.min(1, v) : v;
            check(SettingsEdit.get(s, r) == want, r + " " + v);
            for (Row o : Row.values()) if (o != r) check(SettingsEdit.get(s, o) == SettingsEdit.get(d, o), r + " leaves " + o);
        }
        check(SettingsEdit.with(d, Row.PREPARE, 600).prepareSeconds() == 600 && SettingsEdit.with(d, Row.PREPARE, 601).prepareSeconds() == 600, "preparation ends at 600");
        check(SettingsEdit.withMap(d, "a:b").map().equals("a:b") && SettingsEdit.withMap(d, "a:b").huntSeconds() == 600, "map");
        for (Row r : new Row[]{Row.PREPARE, Row.HUNT, Row.INTERVAL, Row.RADIUS, Row.AMMO, Row.SEEKERS}) for (boolean big : new boolean[]{false, true}) for (int v = 1; v < 900; v++) check(SettingsEdit.step(r, v, 1, big) > v && SettingsEdit.step(r, v, -1, big) < v, r + " steps from " + v);
        check(SettingsEdit.step(Row.PREPARE, 180, 1, false) == 195 && SettingsEdit.step(Row.PREPARE, 185, -1, false) == 180 && SettingsEdit.step(Row.AMMO, 1, -1, false) == 0, "round numbers");
        check(SettingsEdit.parse("180") == 180 && SettingsEdit.parse("3:00") == 180 && SettingsEdit.parse(":30") == 30 && SettingsEdit.parse("2:") == 120 && SettingsEdit.parse("") == -1 && SettingsEdit.parse(":") == 0, "typing");
        check(SettingsEdit.span(100).equals("5.0 s") && SettingsEdit.span(1199).equals("59.9 s") && SettingsEdit.span(1200).equals("1:00") && SettingsEdit.span(12000).equals("10:00") && SettingsEdit.span(-1).equals("0.0 s"), "times");
    }
    public static void main(String[] a) {
        int[][] windows = {{320, 240}, {640, 480}, {854, 480}, {1024, 768}, {1280, 720}, {1280, 1024}, {1366, 768}, {1600, 900}, {1920, 1080}, {1080, 1920}, {2560, 1080}, {2560, 1440}, {3440, 1440}, {3840, 2160}};
        var seen = new java.util.HashSet<String>();
        for (int[] s : windows) for (int k = 1; k <= 9; k++) { int w = s[0] / k, h = s[1] / k; if (w < 320 || h < 240 || !seen.add(w + "x" + h)) continue; hud(w, h); panel(w, h); browser(w, h); results(w, h); }
        settings();
        System.out.println(cases + " layouts");
    }
}
