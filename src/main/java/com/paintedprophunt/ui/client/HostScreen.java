package com.paintedprophunt.ui.client;

import com.paintedprophunt.client.*;
import com.paintedprophunt.client.Ui.Type;
import com.paintedprophunt.core.MatchSettings;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.ui.PanelLayout;
import com.paintedprophunt.ui.PanelLayout.Placed;
import com.paintedprophunt.ui.PanelLayout.Row;
import com.paintedprophunt.ui.SettingsEdit;
import com.paintedprophunt.ui.UiActions;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;
import java.util.Locale;

/** Map, settings, start. Everybody may open it; only host and operators can change something, and only in the lobby. */
public final class HostScreen extends PaperScreen {
    /** Own edits, shown until the server has answered; sent at most every 150 ms. */
    private static MatchSettings draft; private static boolean unsent; private static long edited, sent;
    private PanelLayout at; private boolean edit; private long stopArmed; private int savedScroll;

    public HostScreen() { super("paintedprophunt.ui.panel.title"); }

    static MatchSettings settings() { return draft != null ? draft : ClientState.settings; }
    static void edit(MatchSettings s) { if (s.equals(settings())) return; draft = s; edited = Ui.millis.getAsLong(); unsent = true; }
    static void sync(boolean force) {
        if (draft == null) return;
        long now = Ui.millis.getAsLong();
        if (unsent && (force || now - sent >= 150)) { UiActions.Link.actions.change(draft); sent = now; unsent = false; }
        if (!unsent && (draft.equals(ClientState.settings) || now - Math.max(sent, edited) > 1500)) draft = null;
    }

    private static boolean lobby() { return ClientState.phase == Phase.LOBBY; }
    private static boolean loading() { return UiActions.Link.actions.loading(); }
    @Override Object signature() { return List.of(manager(), ClientState.phase, loading(), ClientState.paused, ClientState.testing, ClientState.bodies.size() == 1, ClientState.maps.size()); }
    @Override boolean outdated() { return ClientState.phase == Phase.RESULTS; }

    @Override void build() {
        edit = manager() && lobby() && !loading();
        boolean solo = edit && ClientState.bodies.size() <= 1;
        String start = Ui.tr(!manager() ? "paintedprophunt.ui.close" : loading() ? "paintedprophunt.ui.cancel" : lobby() ? "paintedprophunt.ui.start" : "paintedprophunt.ui.stop");
        String side = !manager() ? "" : solo ? Ui.tr("paintedprophunt.ui.solo") : lobby() ? "" : Ui.tr(ClientState.paused ? "paintedprophunt.ui.resume" : "paintedprophunt.ui.pause");
        at = new PanelLayout(width, height, width(start, true) + 8, side.isEmpty() ? 0 : width(side, true), manager());
        UiActions act = UiActions.Link.actions;
        add(new Controls.Tool(at.close, Ui.tr("paintedprophunt.ui.close"), UiArt.I_CLOSE, this::onClose));
        if (edit) { var b = add(new Controls.Button(at.mapButton, Ui.tr("paintedprophunt.ui.map.change"), UiArt.I_MAP, 0, () -> minecraft.setScreen(new MapScreen()))); b.hint = () -> null; }
        add(new Controls.Button(at.players, Ui.tr("paintedprophunt.ui.players", ClientState.bodies.size()), UiArt.I_PLAYERS, 0, () -> minecraft.setScreen(new PlayersScreen())) {
            @Override String text() { return Ui.tr("paintedprophunt.ui.players", ClientState.bodies.size()); }
        });
        if (lobby()) { var t = add(new Controls.Toggle(at.practice, Ui.tr("paintedprophunt.ui.practice"), true, () -> ClientState.practice ? 1 : 0, v -> act.practice(v != 0))); t.hint = () -> t.over(lastX, lastY) ? Ui.tr("paintedprophunt.ui.practice.hint") : null; }
        if (!at.back.empty()) add(new Controls.Button(at.back, Ui.tr("paintedprophunt.ui.back"), null, 0, this::onClose));
        if (!manager()) add(new Controls.Button(at.start, start, null, 0, this::onClose));
        else if (loading()) add(new Controls.Button(at.start, start, UiArt.I_CLOSE, 0, act::stop));
        else if (lobby()) {
            var b = add(new Controls.Button(at.start, start, UiArt.I_PLAY, Ui.LEAF, () -> { sync(true); act.start(); }) {
                @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) { active = ClientState.startProblems.isEmpty(); super.renderWidget(g, mx, my, partial); }
            });
            b.active = ClientState.startProblems.isEmpty();
            b.hint = () -> ClientState.startProblems.isEmpty() ? null : String.join("\n", ClientState.startProblems);
            if (solo) add(new Controls.Button(at.side, side, null, Ui.SUN, () -> { sync(true); act.test(); })).hint = () -> Ui.tr("paintedprophunt.ui.solo.hint");
        } else {
            // Two clicks, so a match full of people does not end by a slip.
            add(new Controls.Button(at.start, start, UiArt.I_STOP, Ui.RED, () -> { long n = Ui.millis.getAsLong(); if (n - stopArmed < 3000) { act.stop(); onClose(); } else stopArmed = n; }) {
                @Override String text() { return Ui.millis.getAsLong() - stopArmed < 3000 && stopArmed != 0 ? Ui.tr("paintedprophunt.ui.stop.sure") : super.text(); }
            });
            add(new Controls.Button(at.side, side, null, 0, () -> act.pause(!ClientState.paused)));
        }
        if (edit) { scroll.set(at.settings, at.content); scroll.jump(savedScroll); for (Placed p : at.rows) if (!p.row().heading()) row(p.row(), p.box().move(at.settings.x(), at.settings.y())); }
        else scroll.set(at.settings, 0);
    }
    private static int width(String s, boolean icon) { return (int) Ui.width(s, Type.BOLD) + (icon ? 32 : 14); }

    private void row(Row r, UiBox b) {
        String name = SettingsSheet.label(r), key = "paintedprophunt.ui.set." + r.name().toLowerCase(Locale.ROOT) + ".hint";
        Controls.Base w = switch (r) {
            case TAUNTS, COPY, TOGETHER -> new Controls.Toggle(b, name, true, () -> SettingsEdit.get(settings(), r), v -> edit(SettingsEdit.with(settings(), r, v)));
            case ELIMINATION -> new Controls.Choice(PanelLayout.choice(b), name, labels("elim.follow", "elim.free", "elim.infection"), Ui.VIOLET, () -> SettingsEdit.get(settings(), r), v -> edit(SettingsEdit.with(settings(), r, v)));
            case IDENT -> new Controls.Choice(PanelLayout.choice(b), name, labels("ident.off", "ident.look", "ident.names", "ident.outline"), Ui.SKY, () -> SettingsEdit.get(settings(), r), v -> edit(SettingsEdit.with(settings(), r, v)));
            default -> new Controls.Number(PanelLayout.stepper(b), name, r, () -> SettingsEdit.get(settings(), r), v -> edit(SettingsEdit.with(settings(), r, v)), () -> SettingsSheet.value(settings(), r, true)) {
                @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) { active = SettingsEdit.enabled(settings(), r); super.renderWidget(g, mx, my, partial); }
            };
        };
        if (w instanceof Controls.Choice c) { String[] keys = r == Row.ELIMINATION ? new String[]{"elim.follow", "elim.free", "elim.infection"} : new String[]{"ident.off", "ident.look", "ident.names", "ident.outline"};
            c.hint = () -> { int i = c.at(lastX, lastY); return i < 0 ? null : Ui.tr("paintedprophunt.ui." + keys[i] + ".hint"); }; }
        else if (w instanceof Controls.Number) w.hint = () -> Ui.tr("paintedprophunt.ui.typing");
        else w.hint = () -> Ui.tr(key);
        addScrolled(w);
    }
    private static String[] labels(String... k) { String[] r = new String[k.length]; for (int i = 0; i < k.length; i++) r[i] = Ui.tr("paintedprophunt.ui." + k[i]); return r; }
    private int lastX, lastY;

    @Override public void tick() { sync(false); super.tick(); }
    @Override public void removed() { savedScroll = scroll.offset(); sync(true); }

    @Override void paper(GuiGraphics g, int mx, int my) {
        lastX = mx; lastY = my;
        Ui.panel(g, at.panel);
        Ui.tape(g, at.panel.x() + 26, at.panel.y() + 1, 46, -7, Ui.alpha(Ui.MINT, .92f)); Ui.tape(g, at.panel.right() - 30, at.panel.y() + 1, 46, 5, Ui.alpha(Ui.PINK, .92f));
        Ui.text(g, Ui.fit(Ui.tr(lobby() ? "paintedprophunt.ui.panel.title" : "paintedprophunt.ui.panel.running"), Type.MARKER, at.title.w()), at.title.x(), at.title.y(), Type.MARKER, Ui.INK);
        MatchSettings s = settings();
        ClientState.MapCard m = SettingsSheet.map(s.map());
        MapPictures.draw(g, m, at.picture, 1);
        Ui.text(g, Ui.fit(SettingsSheet.mapName(s.map()), Type.BOLD, at.mapName.w()), at.mapName.x(), at.mapName.y(), Type.BOLD, Ui.INK);
        if (m != null) {
            Ui.text(g, Ui.fit(Ui.tr("paintedprophunt.ui.map.players", m.minPlayers(), m.maxPlayers()), Type.HAND, at.mapSize.w()), at.mapSize.x(), at.mapSize.y(), Type.HAND, Ui.INK_SOFT);
            if (at.mapText.h() >= 11) Ui.paragraph(g, m.problem() != null ? m.problem() : m.description(), at.mapText.x(), at.mapText.y(), at.mapText.w(), at.mapText.h() / 11, Type.HAND, m.problem() != null ? Ui.RED_INK : Ui.INK);
        }
        if (!edit) {
            String note = Ui.tr(lobby() ? loading() ? "paintedprophunt.ui.loading" : "paintedprophunt.ui.guest" : "paintedprophunt.ui.locked");
            int y = Ui.paragraph(g, note, at.settings.x(), at.settings.y() + 2, at.settings.w(), 2, Type.HAND, Ui.INK_SOFT) + 3;
            SettingsSheet.draw(g, new UiBox(at.settings.x(), y, at.settings.w(), at.settings.bottom() - y), s);
        }
        message(g);
    }
    private void message(GuiGraphics g) {
        UiBox b = at.message;
        if (b.w() < 30) return;
        String text; UiArt icon; int colour = Ui.INK;
        if (loading()) { text = Ui.tr("paintedprophunt.ui.loading"); icon = UiArt.I_HOURGLASS; }
        else if (!lobby()) { if (!manager()) return; text = ClientState.paused ? ClientState.pauseReason : Ui.tr("paintedprophunt.ui.running"); icon = ClientState.paused ? UiArt.I_PAUSE : UiArt.I_CLOCK; }
        else if (!ClientState.startProblems.isEmpty()) { text = String.join(" ", ClientState.startProblems); icon = UiArt.I_WARN; colour = Ui.RED_INK; }
        else { text = Ui.tr(manager() ? "paintedprophunt.ui.ready" : "paintedprophunt.ui.waiting"); icon = manager() ? UiArt.I_CHECK : UiArt.I_HOURGLASS; }
        Ui.art(g, icon, b.x(), b.y() + 3);
        List<String> l = Ui.wrap(text, Type.HAND, b.w() - 20, 2);
        for (int i = 0; i < l.size(); i++) Ui.text(g, l.get(i), b.x() + 20, b.y() + (b.h() - l.size() * 11) / 2 + 2 + i * 11, Type.HAND, colour);
    }
    @Override void inside(GuiGraphics g, int dy, int mx, int my) {
        if (!edit) return;
        for (Placed p : at.rows) {
            UiBox b = p.box().move(at.settings.x(), at.settings.y() + dy); Row r = p.row();
            if (!b.overlaps(scroll.view)) continue;
            if (r.heading()) { Ui.slice(g, UiArt.STROKE, b.x() - 2, b.y() + 5, Ui.width(SettingsSheet.label(r), Type.BOLD) + 26, 9, r == Row.H_ROUND ? Ui.SUN : r == Row.H_TAUNT ? Ui.PINK : Ui.MINT); Ui.text(g, SettingsSheet.label(r), b.x() + 1, b.y() + 5, Type.BOLD, Ui.INK); }
            else if (r.choice()) Ui.text(g, SettingsSheet.label(r), b.x(), b.y() + 4, Type.HAND, Ui.INK);
            else if (r != Row.TAUNTS && r != Row.COPY && r != Row.TOGETHER) Ui.text(g, Ui.fit(SettingsSheet.label(r), Type.HAND, PanelLayout.labelWidth(r, b)), b.x(), b.y() + 6, Type.HAND, SettingsEdit.enabled(settings(), r) ? Ui.INK : Ui.INK_SOFT);
        }
    }
    @Override void over(GuiGraphics g, int mx, int my) {
        // The whole message when the footer only had room for its beginning.
        if (lobby() && !ClientState.startProblems.isEmpty() && at.message.has(mx, my)) Ui.tooltip(g, String.join("\n", ClientState.startProblems), mx, my, width, height);
    }
    /** For the headless check. */
    PanelLayout layout() { return at; }
    @Override UiBox sheet() { return at.panel; }
}
