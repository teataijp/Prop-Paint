package com.paintedprophunt.ui.client;

import com.paintedprophunt.client.Ui;
import com.paintedprophunt.client.Ui.Type;
import com.paintedprophunt.client.UiArt;
import com.paintedprophunt.client.UiBox;
import com.paintedprophunt.ui.PanelLayout.Row;
import com.paintedprophunt.ui.SettingsEdit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.CommonInputs;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Real widgets, so keyboard, narrator and mouse all work, drawn with the kit. */
final class Controls {
    private Controls() {}

    abstract static class Base extends AbstractWidget {
        /** Visible part of a scrolled area; clicks outside do not count. */
        UiBox clip;
        /** Note shown under the mouse, also says why something is off. */
        Supplier<String> hint = () -> null;
        private float seen = -1; float glow;
        Base(UiBox b, String label) { super(b.x(), b.y(), b.w(), b.h(), Component.literal(label)); }
        UiBox box() { return new UiBox(getX(), getY(), getWidth(), getHeight()); }
        void place(UiBox b) { setX(b.x()); setY(b.y()); setSize(b.w(), b.h()); }
        boolean over(double mx, double my) { return visible && box().has(mx, my) && (clip == null || clip.has(mx, my)); }
        @Override protected boolean clicked(double mx, double my) { return active && over(mx, my); }
        @Override public boolean isMouseOver(double mx, double my) { return active && over(mx, my); }
        static boolean keyboard() { Minecraft mc = Minecraft.getInstance(); return mc != null && mc.getLastInputType().isKeyboard(); }
        int state(int mx, int my) { return (over(mx, my) ? Ui.HOVER : 0) | (active ? 0 : Ui.OFF) | (isFocused() && keyboard() ? Ui.FOCUS : 0); }
        /** Runs glow towards 1 while on is true. */
        float glow(boolean on) { float t = Ui.time(); glow = seen < 0 ? on ? 1 : 0 : Ui.approach(glow, on ? 1 : 0, 22, Math.clamp(t - seen, 0, .1f)); if (Math.abs(glow - (on ? 1 : 0)) < .01f) glow = on ? 1 : 0; seen = t; return glow; }
        @Override protected void updateWidgetNarration(NarrationElementOutput n) { defaultButtonNarrationText(n); }
    }

    static class Button extends Base {
        final UiArt icon; final int paint; final Runnable act; boolean on; private boolean held;
        Button(UiBox b, String label, UiArt icon, int paint, Runnable act) { super(b, label); this.icon = icon; this.paint = paint; this.act = act; }
        String text() { return getMessage().getString(); }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) { int s = state(mx, my); Ui.button(g, box(), text(), icon, paint, s | (held ? Ui.DOWN : 0) | (on ? Ui.ON : 0), glow(active && (s & (Ui.HOVER | Ui.FOCUS)) != 0)); }
        @Override public void onClick(double mx, double my) { held = true; act.run(); }
        @Override public void onRelease(double mx, double my) { held = false; }
        @Override public boolean keyPressed(int key, int scan, int mods) { if (!active || !visible || !CommonInputs.selected(key)) return false; playDownSound(Minecraft.getInstance().getSoundManager()); act.run(); return true; }
    }
    /** Icon only; the label is for the narrator and the tooltip. */
    static class Tool extends Button {
        Tool(UiBox b, String label, UiArt icon, Runnable act) { super(b, label, icon, 0, act); hint = () -> label; }
        @Override String text() { return ""; }
    }
    /** Whole row of an on/off setting; the switch sits at the right. */
    static class Toggle extends Base {
        final IntSupplier get; final IntConsumer set; final boolean label;
        Toggle(UiBox b, String name, boolean label, IntSupplier get, IntConsumer set) { super(b, name); this.get = get; this.set = set; this.label = label; }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
            boolean on = get.getAsInt() != 0; int x = getX() + getWidth() - 28, y = getY() + (getHeight() - 14) / 2;
            if (label) Ui.text(g, Ui.fit(getMessage().getString(), Type.HAND, getWidth() - 34), getX(), getY() + (getHeight() - 7) / 2, Type.HAND, active ? Ui.INK : Ui.INK_SOFT);
            Ui.toggle(g, x, y, glow(on), state(mx, my));
        }
        @Override public void onClick(double mx, double my) { set.accept(get.getAsInt() == 0 ? 1 : 0); }
        @Override public boolean keyPressed(int key, int scan, int mods) { if (!active || !visible || !CommonInputs.selected(key)) return false; playDownSound(Minecraft.getInstance().getSoundManager()); onClick(0, 0); return true; }
    }
    /** Minus, number, plus. Holding repeats, Shift goes faster, a click on the number lets one type it. */
    static class Number extends Base {
        final Row row; final IntSupplier get; final IntConsumer set; final Supplier<String> shown; private int part; private long next; private int repeats; private String typed;
        Number(UiBox b, String name, Row row, IntSupplier get, IntConsumer set, Supplier<String> shown) { super(b, name); this.row = row; this.get = get; this.set = set; this.shown = shown; }
        private void step(int dir) { set.accept(SettingsEdit.step(row, get.getAsInt(), dir, Screen.hasShiftDown() || repeats > 14)); }
        private int limit(int dir) { int v = get.getAsInt(); var s = SettingsEdit.with(com.paintedprophunt.core.MatchSettings.DEFAULT, row, SettingsEdit.step(row, v, dir, false)); return SettingsEdit.get(s, row) == v ? 0 : 1; }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
            if (part != 0 && active && Ui.millis.getAsLong() >= next) { next = Ui.millis.getAsLong() + 70; repeats++; step(part == 1 ? -1 : 1); }
            int s = state(mx, my), over = active && (s & Ui.HOVER) != 0 ? Ui.stepperPart(box(), mx, my) : 0;
            if (typed != null && !isFocused()) commit();
            if (typed != null) { UiBox b = box(); Ui.slice(g, UiArt.PAINT_FULL, b.x() + b.h() + 1, b.y() + 1, b.w() - 2 * b.h() - 2, b.h() - 2, Ui.NOTE); }
            Ui.stepper(g, box(), typed != null ? typed + (Ui.millis.getAsLong() / 400 % 2 == 0 ? "_" : " ") : shown.get(), limit(-1) != 0, limit(1) != 0, over, s | (part != 0 ? Ui.DOWN : 0));
        }
        @Override public void onClick(double mx, double my) {
            int p = Ui.stepperPart(box(), mx, my);
            if (p == 0) { if (typed == null) typed = ""; return; }
            commit(); part = p; repeats = 0; next = Ui.millis.getAsLong() + 380; step(p == 1 ? -1 : 1);
        }
        @Override public void onRelease(double mx, double my) { part = 0; }
        boolean typing() { return typed != null; }
        private void commit() { if (typed != null) { int v = SettingsEdit.parse(typed); typed = null; if (v >= 0) set.accept(v); } }
        @Override public boolean charTyped(char c, int mods) {
            if (!active || !(c >= '0' && c <= '9' || c == ':' && SettingsEdit.seconds(row))) return false;
            if (typed == null) typed = "";
            if (typed.length() < 5) typed += c;
            return true;
        }
        @Override public boolean keyPressed(int key, int scan, int mods) {
            if (!active) return false;
            if (typed != null) {
                if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_TAB) { commit(); return key != GLFW.GLFW_KEY_TAB; }
                if (key == GLFW.GLFW_KEY_ESCAPE) { typed = null; return true; }
                if (key == GLFW.GLFW_KEY_BACKSPACE) { if (!typed.isEmpty()) typed = typed.substring(0, typed.length() - 1); return true; }
                return false;
            }
            if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_MINUS || key == GLFW.GLFW_KEY_KP_SUBTRACT) { repeats = 0; step(-1); return true; }
            if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_EQUAL || key == GLFW.GLFW_KEY_KP_ADD) { repeats = 0; step(1); return true; }
            return false;
        }
    }
    static class Choice extends Base {
        final String[] labels; final IntSupplier get; final IntConsumer set; final int paint;
        Choice(UiBox b, String name, String[] labels, int paint, IntSupplier get, IntConsumer set) { super(b, name); this.labels = labels; this.paint = paint; this.get = get; this.set = set; }
        int at(double mx, double my) { return over(mx, my) ? Ui.choiceAt(box(), labels.length, mx, my) : -1; }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) { Ui.choice(g, box(), labels, get.getAsInt(), at(mx, my), paint, state(mx, my)); }
        @Override public void onClick(double mx, double my) { int i = at(mx, my); if (i >= 0) set.accept(i); }
        @Override public boolean keyPressed(int key, int scan, int mods) {
            int d = key == GLFW.GLFW_KEY_LEFT ? -1 : key == GLFW.GLFW_KEY_RIGHT || CommonInputs.selected(key) ? 1 : 0;
            if (!active || d == 0) return false;
            set.accept(Math.floorMod(get.getAsInt() + d, labels.length)); return true;
        }
    }
}
