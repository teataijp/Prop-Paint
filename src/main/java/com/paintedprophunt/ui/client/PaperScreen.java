package com.paintedprophunt.ui.client;

import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.Ui;
import com.paintedprophunt.client.UiBox;
import com.paintedprophunt.client.UiScreens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Base of the mod's screens: the game goes on, the world stays visible, one scrolled area at most. */
abstract class PaperScreen extends Screen {
    final Ui.Scroll scroll = new Ui.Scroll();
    /** Widgets inside the scrolled area with their place at offset 0. */
    private final List<Controls.Base> scrolled = new ArrayList<>(); private final List<UiBox> places = new ArrayList<>();
    final List<Controls.Base> controls = new ArrayList<>();
    private Object signature; private float opened = -1;
    PaperScreen(String titleKey) { super(Component.translatable(titleKey)); }

    /** Creates the layout and the widgets for the present size and state. */
    abstract void build();
    /** Everything that is not a widget. */
    abstract void paper(GuiGraphics g, int mx, int my);
    /** Texts inside the scrolled area, dy is added to their place. */
    void inside(GuiGraphics g, int dy, int mx, int my) {}
    /** Drawn last. */
    void over(GuiGraphics g, int mx, int my) {}
    /** A change of this value builds the widgets anew. */
    abstract Object signature();

    @Override protected void init() { scrolled.clear(); places.clear(); controls.clear(); signature = signature(); build(); }
    <T extends Controls.Base> T add(T w) { controls.add(w); return addWidget(w); }
    <T extends Controls.Base> T addScrolled(T w) { scrolled.add(w); places.add(w.box()); w.clip = scroll.view; return add(w); }

    @Override public void tick() {
        if (!UiScreens.inGame() || outdated()) { minecraft.setScreen(null); return; }
        if (!signature().equals(signature)) rebuildWidgets();
    }
    boolean outdated() { return false; }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        if (opened < 0) opened = Ui.time();
        float t = Ui.easeOut((Ui.time() - opened) / .16f);
        g.pose().pushPose();
        // In front of the HUD. A new sheet slides up a little, whole pixels only, so letters stay sharp.
        g.pose().translate(0, Math.round((1 - t) * 14), 50);
        scroll.step();
        int dy = -scroll.offset();
        for (int i = 0; i < scrolled.size(); i++) { Controls.Base w = scrolled.get(i); w.place(places.get(i).move(0, dy)); w.visible = w.box().overlaps(scroll.view) || Controls.Base.keyboard(); }
        paper(g, mx, my);
        Ui.clip(g, scroll.view.inset(-3, 0));
        inside(g, dy, mx, my);
        for (Controls.Base w : scrolled) w.render(g, mx, my, partial);
        Ui.unclip(g);
        scroll.bar(g);
        for (Controls.Base w : controls) if (w.clip == null) w.render(g, mx, my, partial);
        over(g, mx, my);
        for (Controls.Base w : controls) if (w.over(mx, my)) { String s = w.hint.get(); if (s != null) Ui.tooltip(g, s, mx, my, width, height); }
        Hud.warning(g, width, height, partial, sheet());
        g.pose().popPose();
    }
    /** The paper itself, so that a warning finds a place beside it. */
    UiBox sheet() { return UiBox.NONE; }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && scroll.press(mx, my)) return true;
        if (super.mouseClicked(mx, my, button)) return true;
        setFocused(null);
        return false;
    }
    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) { return scroll.drag(my) || super.mouseDragged(mx, my, button, dx, dy); }
    @Override public boolean mouseReleased(double mx, double my, int button) { scroll.release(); for (Controls.Base w : controls) w.onRelease(mx, my); return super.mouseReleased(mx, my, button); }
    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) { return scroll.wheel(sy) || super.mouseScrolled(mx, my, sx, sy); }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        // Escape gives up a number being typed before it closes the sheet.
        if (getFocused() instanceof Controls.Number n && n.typing() && n.keyPressed(key, scan, mods)) return true;
        if (super.keyPressed(key, scan, mods)) { reveal(); return true; }
        if (UiClient.isPanelKey(key, scan) && !(getFocused() instanceof net.minecraft.client.gui.components.EditBox)) { onClose(); return true; }
        return false;
    }
    /** Tab may have moved to a control below the visible part. */
    private void reveal() { GuiEventListener f = getFocused(); if (Controls.Base.keyboard()) for (int i = 0; i < scrolled.size(); i++) if (scrolled.get(i) == f) { UiBox b = places.get(i); scroll.reveal(b.y() - scroll.view.y() - 16, b.bottom() - scroll.view.y() + 4); } }
    static boolean manager() { return ClientState.host || ClientState.operator; }
    static Minecraft mc() { return Minecraft.getInstance(); }
}
