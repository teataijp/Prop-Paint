package com.paintedprophunt.ui.client;

import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.ClientState.MapCard;
import com.paintedprophunt.client.Ui;
import com.paintedprophunt.client.Ui.Type;
import com.paintedprophunt.client.UiArt;
import com.paintedprophunt.client.UiBox;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.ui.BrowserLayout;
import com.paintedprophunt.ui.SettingsEdit;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pop-up map browser. A click on a card chooses the map and goes back to the panel. */
final class MapScreen extends PaperScreen {
    private BrowserLayout at; private String query = ""; private final List<MapCard> shown = new ArrayList<>(); private EditBox box;
    MapScreen() { super("paintedprophunt.ui.map.title"); }

    @Override Object signature() { return List.of(ClientState.maps, query); }
    @Override boolean outdated() { return ClientState.phase != Phase.LOBBY || !manager(); }
    @Override public void onClose() { minecraft.setScreen(new HostScreen()); }

    @Override void build() {
        shown.clear();
        String q = query.toLowerCase(Locale.ROOT).strip();
        for (MapCard m : ClientState.maps) if (q.isEmpty() || (m.name() + " " + m.description()).toLowerCase(Locale.ROOT).contains(q)) shown.add(m);
        boolean search = ClientState.maps.size() > 6;
        at = new BrowserLayout(width, height, search ? ClientState.maps.size() : shown.size(), search, false);
        scroll.set(at.view, at.content(shown.size()));
        add(new Controls.Tool(at.close, Ui.tr("paintedprophunt.ui.back"), UiArt.I_CLOSE, this::onClose));
        if (search && minecraft != null) {
            boolean typing = box != null && box.isFocused(); int cursor = box == null ? 0 : box.getCursorPosition();
            box = new EditBox(minecraft.font, at.search.x() + 20, at.search.y() + 5, at.search.w() - 24, 10, Component.translatable("paintedprophunt.ui.map.search"));
            box.setBordered(false); box.setMaxLength(40); box.setTextColor(0x35293F); box.setTextShadow(false); box.setValue(query);
            box.setFormatter((s, i) -> Component.literal(s).withStyle(st -> st.withFont(com.paintedprophunt.PaintedPropHunt.id("hand_" + Math.clamp(Ui.backend.scale(), 1, 10)))).getVisualOrderText());
            box.setResponder(s -> query = s); addWidget(box);
            if (typing) { setFocused(box); box.setCursorPosition(cursor); box.setHighlightPos(cursor); }
        }
        for (int i = 0; i < shown.size(); i++) addScrolled(new Card(at.card(i), shown.get(i)));
    }
    @Override void paper(GuiGraphics g, int mx, int my) {
        Ui.panel(g, at.panel);
        Ui.tape(g, at.panel.midX(), at.panel.y() + 1, 60, -2, Ui.alpha(Ui.SUN, .92f));
        Ui.text(g, Ui.fit(Ui.tr("paintedprophunt.ui.map.title"), Type.MARKER, at.title.w()), at.title.x(), at.title.y(), Type.MARKER, Ui.INK);
        if (!at.search.empty()) { Ui.card(g, at.search, Ui.SHEET); Ui.art(g, UiArt.I_SEARCH, at.search.x() + 2, at.search.y() + 1); if (box == null || query.isEmpty() && !box.isFocused()) Ui.text(g, Ui.tr("paintedprophunt.ui.map.search"), at.search.x() + 20, at.search.y() + 6, Type.HAND, Ui.INK_SOFT); }
        if (shown.isEmpty()) Ui.paragraph(g, Ui.tr(ClientState.maps.isEmpty() ? "paintedprophunt.ui.map.none" : "paintedprophunt.ui.map.nomatch"), at.view.x(), at.view.y() + 6, at.view.w(), 4, Type.HAND, Ui.INK);
    }
    @Override void over(GuiGraphics g, int mx, int my) { if (box != null) box.render(g, mx, my, 0); }

    private final class Card extends Controls.Base {
        final MapCard map;
        Card(UiBox b, MapCard m) { super(b, m.name()); map = m; active = m.problem() == null; hint = () -> map.problem() != null ? map.problem() : Ui.wrap(map.description(), Type.HAND, getWidth() - 14, 9).size() > 2 ? map.description() : null; }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
            UiBox b = box(); boolean bad = map.problem() != null, chosen = map.id().equals(HostScreen.settings().map()); int s = state(mx, my);
            float up = glow((s & (Ui.HOVER | Ui.FOCUS)) != 0 && !bad);
            b = b.move(0, -Math.round(up));
            Ui.fill(g, b.x() + 2, b.y() + 3, b.w() - 1, b.h() - 1, 0x30241A30);
            Ui.card(g, b, bad ? 0xFFEADCC2 : chosen ? Ui.NOTE : up > 0 ? 0xFFFFF3C4 : Ui.SHEET);
            if ((s & Ui.FOCUS) != 0) Ui.slice(g, UiArt.FOCUS, b.x() - 2, b.y() - 2, b.w() + 4, b.h() + 4, Ui.WHITE);
            UiBox p = new UiBox(b.x() + 4, b.y() + 4, b.w() - 8, (b.w() - 8) * 9 / 16);
            MapPictures.draw(g, map, p, bad ? .35f : 1);
            int x = b.x() + 7, y = p.bottom() + 5, w = b.w() - 14;
            Ui.text(g, Ui.fit(map.name(), Type.BOLD, w), x, y, Type.BOLD, bad ? Ui.INK_SOFT : Ui.INK);
            if (bad) { banner(g, Ui.tr("paintedprophunt.ui.map.broken"), p, Ui.RED); Ui.paragraph(g, map.problem(), x, y + 12, w, 3, Type.HAND, Ui.RED_INK); }
            else {
                Ui.text(g, Ui.fit(Ui.tr("paintedprophunt.ui.map.players", map.minPlayers(), map.maxPlayers()), Type.HAND, w), x, y + 11, Type.HAND, Ui.INK_SOFT);
                Ui.paragraph(g, map.description(), x, y + 23, w, 2, Type.HAND, Ui.INK);
                if (chosen) banner(g, Ui.tr("paintedprophunt.ui.map.chosen"), p, Ui.LEAF);
            }
        }
        private void banner(GuiGraphics g, String s, UiBox p, int tint) { float w = Math.min(p.w() - 6, Ui.width(s, Type.BOLD) + 18); Ui.push(g, p.midX(), p.y() + 8, -3, 1); Ui.slice(g, UiArt.TAPE, p.midX() - w / 2, p.y() + 2, w, 13, tint); Ui.centred(g, Ui.fit(s, Type.BOLD, w - 10), p.midX(), p.y() + 5, Type.BOLD, Ui.INK); Ui.pop(g); }
        @Override public void onClick(double mx, double my) { HostScreen.edit(SettingsEdit.withMap(HostScreen.settings(), map.id())); HostScreen.sync(true); onClose(); }
        @Override public boolean keyPressed(int key, int scan, int mods) { if (!active || !net.minecraft.client.gui.navigation.CommonInputs.selected(key)) return false; onClick(0, 0); return true; }
    }
    @Override UiBox sheet() { return at.panel; }
}
