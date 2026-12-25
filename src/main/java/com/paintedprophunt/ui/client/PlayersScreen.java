package com.paintedprophunt.ui.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.Ui;
import com.paintedprophunt.client.Ui.Type;
import com.paintedprophunt.client.UiArt;
import com.paintedprophunt.client.UiBox;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.ui.BrowserLayout;
import com.paintedprophunt.ui.UiActions;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/** Who is here. Host and operators can hand the host role to someone else. */
final class PlayersScreen extends PaperScreen {
    private BrowserLayout at; private List<BodyView> people = List.of();
    PlayersScreen() { super("paintedprophunt.ui.players.title"); }

    private static List<BodyView> now() { return ClientState.bodies.values().stream().sorted(java.util.Comparator.comparing(v -> v.name().toLowerCase(java.util.Locale.ROOT))).toList(); }
    // Only names and presence: roles and forms are nobody's business here.
    @Override Object signature() { return List.of(manager(), ClientState.host, now().stream().map(v -> v.name() + v.connected()).toList()); }
    @Override boolean outdated() { return ClientState.phase == Phase.RESULTS; }
    @Override public void onClose() { minecraft.setScreen(new HostScreen()); }

    @Override void build() {
        people = now();
        at = new BrowserLayout(width, height, people.size(), false, true);
        scroll.set(at.view, at.content(people.size()));
        add(new Controls.Tool(at.close, Ui.tr("paintedprophunt.ui.back"), UiArt.I_CLOSE, this::onClose));
        if (!manager()) return;
        String label = Ui.tr("paintedprophunt.ui.players.host"); int bw = (int) Ui.width(label, Type.BOLD) + 14;
        for (int i = 0; i < people.size(); i++) {
            BodyView v = people.get(i); UiBox r = at.card(i);
            if (!v.connected() || isHost(v)) continue;
            addScrolled(new Controls.Button(new UiBox(r.right() - bw - 3, r.y() + 3, bw, 16), label, null, 0, () -> UiActions.Link.actions.transferHost(v.id())) {
                @Override protected net.minecraft.network.chat.MutableComponent createNarrationMessage() { return wrapDefaultNarrationMessage(net.minecraft.network.chat.Component.literal(label + ", " + v.name())); }
            });
        }
    }
    private static boolean me(BodyView v) { BodyView m = Hud.self.get(); return m != null && m.id().equals(v.id()); }
    /** A client only knows whether it is the host itself. */
    private static boolean isHost(BodyView v) { return ClientState.host && me(v); }

    @Override void paper(GuiGraphics g, int mx, int my) {
        Ui.panel(g, at.panel); Ui.tape(g, at.panel.midX(), at.panel.y() + 1, 56, 2, Ui.alpha(Ui.SKY, .92f));
        Ui.text(g, Ui.fit(Ui.tr("paintedprophunt.ui.players.title"), Type.MARKER, at.title.w()), at.title.x(), at.title.y(), Type.MARKER, Ui.INK);
    }
    @Override void inside(GuiGraphics g, int dy, int mx, int my) {
        for (int i = 0; i < people.size(); i++) {
            BodyView v = people.get(i); UiBox r = at.card(i).move(0, dy);
            if (!r.overlaps(at.view)) continue;
            Ui.card(g, r, Ui.SHEET);
            boolean host = isHost(v);
            Ui.art(g, host ? UiArt.I_CROWN : UiArt.I_PLAYERS, r.x() + 5, r.y() + 3, v.connected() ? Ui.WHITE : 0x60FFFFFF);
            String note = !v.connected() ? Ui.tr("paintedprophunt.ui.players.away") : host ? Ui.tr("paintedprophunt.ui.players.you_host") : me(v) ? Ui.tr("paintedprophunt.ui.players.you") : "";
            boolean button = manager() && v.connected() && !host;
            float nw = Ui.width(note, Type.HAND), max = r.w() - 36 - nw - (button ? Ui.width(Ui.tr("paintedprophunt.ui.players.host"), Type.BOLD) + 20 : 0);
            String n = Ui.fit(v.name(), Type.BOLD, max);
            Ui.text(g, n, r.x() + 25, r.y() + 8, Type.BOLD, v.connected() ? Ui.INK : Ui.INK_SOFT);
            Ui.text(g, note, r.x() + 25 + Ui.width(n, Type.BOLD) + 5, r.y() + 8, Type.HAND, Ui.INK_SOFT);
        }
    }
    @Override UiBox sheet() { return at.panel; }
}
