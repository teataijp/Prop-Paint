package com.paintedprophunt.ui.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.paintedprophunt.api.Snapshot;
import com.paintedprophunt.client.*;
import com.paintedprophunt.client.Ui.Type;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;
import com.paintedprophunt.ui.ResultsLayout;
import com.paintedprophunt.ui.SettingsEdit;
import com.paintedprophunt.ui.UiActions;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Every hider of the round with the final painted form, all the same size. */
public final class ResultsScreen extends PaperScreen {
    /** Key of the painting's texture and the extent of the form at rest. */
    private static final class Shown { float radius, low, high; int parts = -1; }
    private final Map<UUID, Shown> forms = new HashMap<>();
    private ResultsLayout at; private int page; private boolean worded;

    public ResultsScreen() { super("paintedprophunt.ui.results.title"); }

    private static String heading() { return Ui.tr(ClientState.testing ? "paintedprophunt.ui.results.test" : ClientState.winner == Role.HIDER ? "paintedprophunt.ui.results.hiders" : ClientState.winner == Role.SEEKER ? "paintedprophunt.ui.results.seekers" : "paintedprophunt.ui.results.none"); }
    @Override Object signature() { return List.of(ClientState.results.size(), manager(), page, String.valueOf(ClientState.winner)); }
    @Override boolean outdated() { return ClientState.phase != Phase.RESULTS; }
    @Override public void onClose() { UiClient.resultsPutAway = true; super.onClose(); }

    @Override void build() {
        String go = Ui.tr("paintedprophunt.ui.results.continue");
        at = new ResultsLayout(width, height, ClientState.results.size(), (int) Ui.width(heading(), Type.MARKER) + 74, manager() ? (int) Ui.width(go, Type.BOLD) + 40 : 0);
        page = Math.clamp(page, 0, at.pages - 1);
        if (manager()) add(new Controls.Button(at.action, go, UiArt.I_CHECK, Ui.LEAF, () -> UiActions.Link.actions.continueResults()));
        if (at.pages > 1) {
            add(new Controls.Tool(at.previous, Ui.tr("paintedprophunt.ui.results.previous"), UiArt.I_LEFT, () -> page--)).active = page > 0;
            add(new Controls.Tool(at.next, Ui.tr("paintedprophunt.ui.results.next"), UiArt.I_RIGHT, () -> page++)).active = page < at.pages - 1;
        }
    }
    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) { if (at.pages > 1) page = Math.clamp(page - (int) Math.signum(sy), 0, at.pages - 1); return true; }
    @Override public void removed() { forms.values().forEach(k -> ClientServices.forms.release(k)); forms.clear(); }

    @Override void paper(GuiGraphics g, int mx, int my) {
        Ui.panel(g, at.panel);
        int side = ClientState.winner == Role.HIDER ? Ui.SKY : ClientState.winner == Role.SEEKER ? Ui.RED : Ui.SUN;
        Ui.banner(g, at.banner.x(), at.banner.y(), at.banner.w(), side);
        UiArt badge = ClientState.winner == Role.HIDER ? UiArt.ROLE_HIDER : ClientState.winner == Role.SEEKER ? UiArt.ROLE_SEEKER : UiArt.ROLE_SPECTATOR;
        Ui.art(g, badge, at.banner.x() + 12, at.banner.y() - 3);
        Ui.centred(g, Ui.fit(heading(), Type.MARKER, at.banner.w() - 56), at.banner.x() + at.banner.w() / 2f + 16, at.banner.y() + 6, Type.MARKER, Ui.INK);
        if (!worded && !ClientState.results.isEmpty()) legend(g);
        else Ui.centred(g, Ui.fit(Ui.tr(ClientState.winner == Role.HIDER ? "paintedprophunt.ui.results.hiders.why" : ClientState.winner == Role.SEEKER ? "paintedprophunt.ui.results.seekers.why" : "paintedprophunt.ui.results.none.why"), Type.HAND, at.subtitle.w()), at.subtitle.x() + at.subtitle.w() / 2f, at.subtitle.y(), Type.HAND, Ui.INK_SOFT);
        List<Snapshot> all = ClientState.results;
        int from = page * at.perPage, n = Math.min(at.perPage, all.size() - from);
        for (int i = 0; i < n; i++) cell(g, all.get(from + i), at.cell(i, n), from + i, mx, my);
        if (all.isEmpty()) Ui.centred(g, Ui.tr("paintedprophunt.ui.results.empty"), at.grid.midX(), at.grid.midY(), Type.HAND, Ui.INK);
        if (at.pages > 1) Ui.centred(g, page + 1 + "/" + at.pages, at.pageText.midX(), at.pageText.y(), Type.BOLD, Ui.INK);
        // The way out, for everybody to see.
        UiBox w = at.waiting(); int left = Math.max(0, ClientState.remainingTicks);
        String time = SettingsEdit.time((left + 19) / 20);
        String text = Ui.tr(manager() ? "paintedprophunt.ui.results.auto" : "paintedprophunt.ui.results.waiting", time);
        if (Ui.width(text, Type.HAND) > w.w()) text = time;
        Ui.text(g, text, w.x(), w.y() + 2, Type.HAND, Ui.INK);
        Ui.bar(g, new UiBox(w.x(), w.y() + 13, Math.min(150, w.w()), 7), Math.min(1, left / 600f), Ui.SUN);
    }

    private void cell(GuiGraphics g, Snapshot s, UiBox b, int index, int mx, int my) {
        Ui.card(g, b, Ui.SHEET);
        if (b.h() < ResultsLayout.BESIDE) { small(g, s, b, index); return; }
        if (b.w() > 90) Ui.tape(g, b.midX(), b.y() + 1, 30, index % 2 == 0 ? -4 : 3, Ui.alpha(index % 3 == 0 ? Ui.PINK : index % 3 == 1 ? Ui.MINT : Ui.SUN, .92f));
        String life = SettingsEdit.span(s.survivedTicks()), view = SettingsEdit.span(Math.min(s.viewTicks(), s.survivedTicks()));
        // Labels in words when they fit, otherwise the icon alone and a note under the mouse.
        String l1 = Ui.tr("paintedprophunt.ui.results.survived"), l2 = Ui.tr("paintedprophunt.ui.results.seen");
        float number = Ui.width("59.9 s", Type.BOLD);
        boolean words = b.w() - 12 >= 17 + Math.max(Ui.width(l1, Type.HAND), Ui.width(l2, Type.HAND)) + number;
        worded = words;
        int lines = words || b.w() < 36 + 2 * number ? 2 : 1, y = b.bottom() - 4 - lines * 12;
        if (lines == 2) { stat(g, b, y, UiArt.S_CLOCK, words ? l1 : "", life); stat(g, b, y + 12, UiArt.S_EYE, words ? l2 : "", view); }
        else { Ui.art(g, UiArt.S_CLOCK, b.x() + 5, y); Ui.text(g, life, b.x() + 17, y + 2, Type.BOLD, Ui.INK); float w = Ui.width(view, Type.BOLD); Ui.right(g, view, b.right() - 5, y + 2, Type.BOLD, Ui.INK); Ui.art(g, UiArt.S_EYE, Math.round(b.right() - 5 - w - 11), y); }
        y -= 12;
        Ui.centred(g, Ui.fit(s.name(), Type.BOLD, b.w() - 10), b.x() + b.w() / 2f, y + 2, Type.BOLD, Ui.INK);
        model(g, s, new UiBox(b.x() + 5, b.y() + 6, b.w() - 10, y - b.y() - 7), index);
    }
    /** What the two little pictures in the cells mean. */
    private void legend(GuiGraphics g) {
        String a = Ui.tr("paintedprophunt.ui.results.survived"), b = Ui.tr("paintedprophunt.ui.results.seen.long"); float w = 13 + Ui.width(a, Type.HAND) + 12 + 13 + Ui.width(b, Type.HAND), x = Math.round(at.subtitle.x() + (at.subtitle.w() - w) / 2), y = at.subtitle.y();
        Ui.art(g, UiArt.S_CLOCK, x, y - 1); Ui.text(g, a, x + 13, y + 1, Type.HAND, Ui.INK); x += 25 + Ui.width(a, Type.HAND);
        Ui.art(g, UiArt.S_EYE, x, y - 1); Ui.text(g, b, x + 13, y + 1, Type.HAND, Ui.INK);
    }
    private void small(GuiGraphics g, Snapshot s, UiBox b, int index) {
        worded = false;
        String life = SettingsEdit.span(s.survivedTicks()), view = SettingsEdit.span(Math.min(s.viewTicks(), s.survivedTicks()));
        int tw = 13 + (int) Math.max(Ui.width(life, Type.BOLD), Ui.width(view, Type.BOLD)), x = b.right() - 4 - tw, y = b.y() + 14 + (b.h() - 14 - 24) / 2;
        Ui.centred(g, Ui.fit(s.name(), Type.BOLD, b.w() - 8), b.x() + b.w() / 2f, b.y() + 5, Type.BOLD, Ui.INK);
        Ui.art(g, UiArt.S_CLOCK, x, y); Ui.right(g, life, b.right() - 4, y + 2, Type.BOLD, Ui.INK); Ui.art(g, UiArt.S_EYE, x, y + 12); Ui.right(g, view, b.right() - 4, y + 14, Type.BOLD, Ui.INK);
        model(g, s, new UiBox(b.x() + 3, b.y() + 14, x - b.x() - 5, b.h() - 16), index);
    }
    private static void stat(GuiGraphics g, UiBox b, int y, UiArt icon, String label, String value) { Ui.art(g, icon, b.x() + 6, y); Ui.text(g, label, b.x() + 19, y + 2, Type.HAND, Ui.INK); Ui.right(g, value, b.right() - 6, y + 2, Type.BOLD, Ui.INK); }
    @Override void over(GuiGraphics g, int mx, int my) {
        if (worded) return;
        int from = page * at.perPage, n = Math.min(at.perPage, ClientState.results.size() - from);
        for (int i = 0; i < n; i++) if (at.cell(i, n).has(mx, my)) { Snapshot s = ClientState.results.get(from + i); Ui.tooltip(g, s.name() + "\n" + Ui.tr("paintedprophunt.ui.results.survived") + ": " + SettingsEdit.span(s.survivedTicks()) + "\n" + Ui.tr("paintedprophunt.ui.results.seen.long") + ": " + SettingsEdit.span(Math.min(s.viewTicks(), s.survivedTicks())), mx, my, width, height); }
    }

    /** A turntable seen slightly from above, the form fitted into the box whatever its turn. */
    private void model(GuiGraphics g, Snapshot s, UiBox b, int index) {
        Shown k = forms.computeIfAbsent(s.player(), u -> new Shown());
        FormMesh mesh = ClientServices.forms.mesh(s.appearance(), s.player());
        if (k.parts != mesh.surfaces.size()) measure(k, mesh);
        double tilt = Math.toRadians(20), sin = Math.sin(tilt), cos = Math.cos(tilt);
        float tall = (float) ((k.high - k.low) * cos + 2 * k.radius * sin), scale = Math.min(b.w() * .94f / (2 * k.radius), (b.h() - 4) / tall);
        float plate = Math.min(b.w(), k.radius * 2 * scale * 1.18f), ph = plate * UiArt.TURNTABLE.h / UiArt.TURNTABLE.w, floor = b.bottom() - 2 - Math.max(ph * .55f, (float) (k.radius * sin * scale));
        Ui.art(g, UiArt.TURNTABLE, b.midX() - plate / 2, floor - ph * .43f, plate, ph, Ui.WHITE);
        PoseStack p = g.pose(); p.pushPose();
        p.translate(b.x() + b.w() / 2f, floor, 150); p.scale(scale, -scale, scale); p.mulPose(Axis.XP.rotationDegrees(20)); p.translate(0, -k.low, 0);
        float t = Ui.time();
        float yaw = (t * 32 + index * 47) % 360;
        boolean real = mc() != null;
        if (real) { g.flush(); Lighting.setupForEntityInInventory(); }
        ClientServices.forms.draw(k, s.appearance(), s.player(), s.painting(), p, g.bufferSource(), LightTexture.FULL_BRIGHT, yaw, t * 20, s.pose());
        if (real) { g.flush(); Lighting.setupFor3DItems(); }
        p.popPose();
    }
    private static void measure(Shown k, FormMesh m) {
        float r = 0, lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
        for (FormMesh.Surface f : m.surfaces) for (var v : new org.joml.Vector3f[]{f.a(), f.b(), f.c(), f.d()}) { r = Math.max(r, v.x * v.x + v.z * v.z); lo = Math.min(lo, v.y); hi = Math.max(hi, v.y); }
        k.parts = m.surfaces.size();
        if (hi < lo) { k.radius = .5f; k.low = 0; k.high = 1; return; }
        k.radius = Math.max(.08f, (float) Math.sqrt(r)); k.low = lo; k.high = Math.max(hi, lo + .05f);
    }
    ResultsLayout layout() { return at; }
}
