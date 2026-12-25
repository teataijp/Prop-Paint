package com.paintedprophunt.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import com.paintedprophunt.PaintedPropHunt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * The mod's drawing kit: paper, pencil, tape and paint. One idea runs through it, the mod's own joke: a thing that is active is painted, a
 * thing that is not is only pencilled, and a button's paint stops short of its right edge until the mouse is on it.
 * Positions are GUI pixels in the current pose. Text y is the top of a capital letter. Colours are 0xAARRGGBB. Client render thread only.
 */
public final class Ui {
    private Ui() {}

    // ---- colours ----
    public static final int INK = 0xFF35293F, INK_SOFT = 0xFF75677B, WHITE = 0xFFFFFFFF, SHEET = 0xFFFFFBF1, CREAM = 0xFFFBEBC8, KRAFT = 0xFFE4C08C, NOTE = 0xFFFFE27D;
    /** Paints. Ink lettering is readable on all of them. */
    public static final int SUN = 0xFFFFC52E, LEAF = 0xFF6CCB74, SKY = 0xFF62B9F5, RED = 0xFFFF7A63, VIOLET = 0xFFB493F0, PINK = 0xFFFFA3B8, MINT = 0xFF86DCC8;
    /** Strong versions for lines and small marks on paper. */
    public static final int LEAF_INK = 0xFF1F7F3C, RED_INK = 0xFFC22F1B, SKY_INK = 0xFF0F6DB4;

    /** Widget state bits. */
    public static final int HOVER = 1, DOWN = 2, OFF = 4, ON = 8, FOCUS = 16;

    /** HAND is running text, BOLD labels and values, MARKER headings and big numbers. cap is the height of a capital, line the distance between lines. */
    public enum Type {
        HAND("hand", 7, 11), BOLD("hand_bold", 7, 11), MARKER("marker", 14, 19);
        public final String file; public final int cap, line;
        private final ResourceLocation[] fonts = new ResourceLocation[11];
        Type(String file, int cap, int line) { this.file = file; this.cap = cap; this.line = line; for (int i = 1; i <= 10; i++) fonts[i] = PaintedPropHunt.id(file + "_" + i); }
    }

    // ---- where drawing goes; the offline previews install their own ----
    public interface Backend {
        /** Real pixels per GUI pixel. */
        int scale();
        /** count quads of the sheet: x, y, u, v per corner (top left, bottom left, bottom right, top right), u and v in sheet pixels, one colour per quad. */
        void quads(GuiGraphics g, float[] xyuv, int[] colours, int count);
        void picture(GuiGraphics g, ResourceLocation texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int colour);
        float width(String s, Type t);
        /** baseline is y + 7, as in vanilla. */
        void text(GuiGraphics g, String s, float x, float y, Type t, int colour);
        void clip(GuiGraphics g, int x, int y, int w, int h);
        void unclip(GuiGraphics g);
    }
    public static Backend backend = new Gl();
    public static LongSupplier millis = net.minecraft.Util::getMillis;
    /** Seconds for animations. Wraps every hour or so, long before floats get coarse. */
    public static float time() { return (millis.getAsLong() % 4_000_000L) / 1000f; }

    // ---- quads ----
    private static float[] xyuv = new float[16 * 256];
    private static int[] colours = new int[256];
    private static int count;

    private static void quad(float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, int c) { corners(x0, y0, u0, v0, x0, y1, u0, v1, x1, y1, u1, v1, x1, y0, u1, v0, c); }
    private static void corners(float ax, float ay, float au, float av, float bx, float by, float bu, float bv, float cx, float cy, float cu, float cv, float dx, float dy, float du, float dv, int c) {
        if (count == colours.length) { xyuv = java.util.Arrays.copyOf(xyuv, xyuv.length * 2); colours = java.util.Arrays.copyOf(colours, count * 2); }
        float[] q = xyuv; int i = count * 16;
        q[i] = ax; q[i + 1] = ay; q[i + 2] = au; q[i + 3] = av; q[i + 4] = bx; q[i + 5] = by; q[i + 6] = bu; q[i + 7] = bv;
        q[i + 8] = cx; q[i + 9] = cy; q[i + 10] = cu; q[i + 11] = cv; q[i + 12] = dx; q[i + 13] = dy; q[i + 14] = du; q[i + 15] = dv;
        colours[count++] = c;
    }
    private static void draw(GuiGraphics g) { if (count > 0) backend.quads(g, xyuv, colours, count); count = 0; }

    /** Stretchable sprite: corners keep their size, edges and middle repeat. Too small a target cuts the borders. */
    private static void slice(UiArt a, float x, float y, float w, float h, int c) {
        if (w <= 0 || h <= 0 || c >>> 24 == 0) return;
        float l = a.left, r = a.right, t = a.top, b = a.bottom;
        if (l + r > w) { float k = w / (l + r); l *= k; r *= k; }
        if (t + b > h) { float k = h / (t + b); t *= k; b *= k; }
        band(a, x, y, w, l, r, t, a.y, t, c);
        float mid = a.h - a.top - a.bottom;
        for (float yy = y + t, end = y + h - b; yy < end - .001f; yy += mid) band(a, x, yy, w, l, r, Math.min(mid, end - yy), a.y + a.top, Math.min(mid, end - yy), c);
        band(a, x, y + h - b, w, l, r, b, a.y + a.h - b, b, c);
    }
    private static void band(UiArt a, float x, float y, float w, float l, float r, float h, float v, float vh, int c) {
        if (h <= 0) return;
        if (l > 0) quad(x, y, x + l, y + h, a.x, v, a.x + l, v + vh, c);
        float mid = a.w - a.left - a.right;
        for (float xx = x + l, end = x + w - r; xx < end - .001f; xx += mid) { float n = Math.min(mid, end - xx); quad(xx, y, xx + n, y + h, a.x + a.left, v, a.x + a.left + n, v + vh, c); }
        if (r > 0) quad(x + w - r, y, x + w, y + h, a.x + a.w - r, v, a.x + a.w, v + vh, c);
    }

    // ---- plain drawing ----
    public static void art(GuiGraphics g, UiArt a, float x, float y) { art(g, a, x, y, a.w, a.h, WHITE); }
    public static void art(GuiGraphics g, UiArt a, float x, float y, int colour) { art(g, a, x, y, a.w, a.h, colour); }
    /** Scaled to w x h. */
    public static void art(GuiGraphics g, UiArt a, float x, float y, float w, float h, int colour) { if (colour >>> 24 != 0) { quad(x, y, x + w, y + h, a.x, a.y, a.x + a.w, a.y + a.h, colour); draw(g); } }
    /** Stretchable sprite with borders. */
    public static void slice(GuiGraphics g, UiArt a, float x, float y, float w, float h, int colour) { slice(a, x, y, w, h, colour); draw(g); }
    /** Flat colour. */
    public static void fill(GuiGraphics g, float x, float y, float w, float h, int colour) { if (w > 0 && h > 0 && colour >>> 24 != 0) { float u = UiArt.SWATCH.x + 6, v = UiArt.SWATCH.y + 6; quad(x, y, x + w, y + h, u, v, u, v, colour); draw(g); } }
    /** Whole texture into a box, cropped to the box's shape. tw, th: size of the texture. */
    public static void picture(GuiGraphics g, ResourceLocation texture, int tw, int th, UiBox b, int colour) {
        float k = Math.max((float) b.w() / tw, (float) b.h() / th), u = b.w() / k / tw / 2, v = b.h() / k / th / 2;
        backend.picture(g, texture, b.x(), b.y(), b.w(), b.h(), .5f - u, .5f - v, .5f + u, .5f + v, colour);
    }
    /** Clipping in screen pixels of the GUI, the pose is ignored. Nests. Always pair with unclip. */
    public static void clip(GuiGraphics g, UiBox b) { backend.clip(g, b.x(), b.y(), Math.max(0, b.w()), Math.max(0, b.h())); }
    public static void unclip(GuiGraphics g) { backend.unclip(g); }
    /** Turns and scales everything until pop about a point. */
    public static void push(GuiGraphics g, float cx, float cy, float degrees, float scale) { PoseStack p = g.pose(); p.pushPose(); p.translate(cx, cy, 0); if (degrees != 0) p.mulPose(Axis.ZP.rotationDegrees(degrees)); p.scale(scale, scale, 1); p.translate(-cx, -cy, 0); }
    public static void pop(GuiGraphics g) { g.pose().popPose(); }

    // ---- text ----
    public static String tr(String key, Object... args) { return Component.translatable(key, args).getString(); }
    public static float width(String s, Type t) { return s.isEmpty() ? 0 : backend.width(s, t); }
    public static void text(GuiGraphics g, String s, float x, float y, Type t, int colour) { if (!s.isEmpty() && colour >>> 24 > 8) backend.text(g, s, x, y + t.cap - 7, t, colour); }
    public static void centred(GuiGraphics g, String s, float cx, float y, Type t, int colour) { text(g, s, Math.round(cx - (width(s, t) - 1) / 2), y, t, colour); }
    public static void right(GuiGraphics g, String s, float rx, float y, Type t, int colour) { text(g, s, rx - width(s, t) + 1, y, t, colour); }
    /** The text, or as much as fits followed by an ellipsis. */
    public static String fit(String s, Type t, float max) {
        if (width(s, t) <= max + 1) return s;
        int n = s.length();
        while (n > 0 && width(s.substring(0, n).stripTrailing() + "…", t) > max + 1) n--;
        return n == 0 ? "" : s.substring(0, n).stripTrailing() + "…";
    }
    private record Wrap(String s, Type t, int w, int lines, int scale) {}
    private static final Map<Wrap, List<String>> WRAPS = new HashMap<>();
    /** Lines no wider than w, at most lines of them; the last one ends in an ellipsis when something is missing. Cached. */
    public static List<String> wrap(String s, Type t, int w, int lines) {
        Wrap key = new Wrap(s, t, w, lines, backend.scale());
        List<String> r = WRAPS.get(key);
        if (r != null) return r;
        if (WRAPS.size() > 400) WRAPS.clear();
        List<String> out = new ArrayList<>();
        for (String para : s.split("\n")) {
            String rest = para.strip();
            while (!rest.isEmpty()) {
                int end = rest.length();
                if (width(rest, t) > w + 1) {
                    end = 1;
                    while (end < rest.length() && width(rest.substring(0, end + 1), t) <= w + 1) end++;
                    int space = rest.lastIndexOf(' ', end);
                    if (space > 0) end = space;
                }
                if (out.size() == lines - 1 && end < rest.length()) { out.add(fit(rest, t, w)); rest = ""; }
                else { out.add(rest.substring(0, end).stripTrailing()); rest = rest.substring(end).stripLeading(); }
                if (out.size() >= lines) break;
            }
            if (out.size() >= lines) break;
        }
        r = List.copyOf(out);
        WRAPS.put(key, r);
        return r;
    }
    /** Draws wrapped text and returns the y below it. */
    public static int paragraph(GuiGraphics g, String s, int x, int y, int w, int lines, Type t, int colour) { for (String l : wrap(s, t, w, lines)) { text(g, l, x, y, t, colour); y += t.line; } return y; }
    public static String clock(int ticks) { int s = Math.max(0, (ticks + 19) / 20); return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60; }

    // ---- paper ----
    /** Large sheet with shadow and pencil frame. Keep content 8 px inside. */
    public static void panel(GuiGraphics g, UiBox b) { panel(g, b, CREAM); }
    public static void panel(GuiGraphics g, UiBox b, int tint) {
        slice(UiArt.SHADOW, b.x() - 6, b.y() - 4, b.w() + 12, b.h() + 13, tint & 0xFF000000 | 0xFFFFFF);
        slice(UiArt.PAPER, b.x(), b.y(), b.w(), b.h(), tint); slice(UiArt.LINE, b.x(), b.y(), b.w(), b.h(), tint & 0xFF000000 | 0xFFFFFF); draw(g);
    }
    /** Piece of paper lying on a sheet, thin pencil frame. */
    public static void card(GuiGraphics g, UiBox b, int tint) { slice(UiArt.PAPER, b.x(), b.y(), b.w(), b.h(), tint); slice(UiArt.BOX, b.x(), b.y(), b.w(), b.h(), tint & 0xFF000000 | 0xFFFFFF); draw(g); }
    /** Small loose piece of paper over the world, soft shadow, no frame. */
    public static void tag(GuiGraphics g, UiBox b, int tint) { slice(UiArt.SHADOW, b.x() - 5, b.y() - 4, b.w() + 10, b.h() + 11, tint & 0xFF000000 | 0xFFFFFF); slice(UiArt.PAPER, b.x(), b.y(), b.w(), b.h(), tint); draw(g); }
    /** Strip of tape, its middle at cx, cy. */
    public static void tape(GuiGraphics g, float cx, float cy, float w, float degrees, int tint) { push(g, cx, cy, degrees, 1); slice(UiArt.TAPE, cx - w / 2, cy - 6, w, 12, tint); draw(g); pop(g); }
    /** Wide tape for an announcement, height 26. */
    public static void banner(GuiGraphics g, float x, float y, float w, int tint) { slice(UiArt.SHADOW, x - 5, y - 3, w + 10, 37, tint & 0xFF000000 | 0xFFFFFF); slice(UiArt.BANNER, x, y, w, 26, tint); draw(g); }
    /** Pencil rule. */
    public static void rule(GuiGraphics g, float x, float y, float w) { slice(UiArt.RULE, x, y, w, 4, WHITE); draw(g); }

    // ---- controls: state is a sum of HOVER, DOWN, OFF, ON, FOCUS ----
    /** Button. paint is its colour when it can be pressed, or 0 for a quiet pencilled one. icon may be null. Height 16 to 24. */
    public static void button(GuiGraphics g, UiBox b, String label, UiArt icon, int paint, int state) { button(g, b, label, icon, paint, state, (state & (HOVER | FOCUS)) != 0 ? 1 : 0); }
    /** cover: 0 paint stops short, 1 painted to the edge; animate it with approach(). */
    public static void button(GuiGraphics g, UiBox b, String label, UiArt icon, int paint, int state, float cover) {
        boolean off = (state & OFF) != 0, down = (state & DOWN) != 0 && !off;
        int x = b.x(), y = b.y() + (down ? 1 : 0), w = b.w(), h = b.h();
        if (!off && !down) slice(UiArt.PAPER, x + 1, y + 2, w, h, 0x40241A30);
        slice(UiArt.PAPER, x, y, w, h, off ? 0xFFEFE2CB : SHEET);
        if (!off) {
            if ((state & ON) != 0 && paint == 0) paint = SUN;
            if (paint != 0) paint(x + 1, y + 1, w - 2, h - 2, down ? shade(paint, .9f) : paint, (state & ON) != 0 ? 1 : cover);
            else if (cover > 0) paint(x + 1, y + 1, w - 2, h - 2, alpha(NOTE, cover), 1);
        }
        slice(off ? UiArt.DASH : UiArt.BOX, x, y, w, h, WHITE);
        if ((state & FOCUS) != 0) slice(UiArt.FOCUS, x - 2, y - 2, w + 4, h + 4, WHITE);
        draw(g);
        int col = off ? INK_SOFT : INK, in = icon == null ? 0 : icon.w;
        if (label.isEmpty()) { if (icon != null) art(g, icon, x + (w - in) / 2, y + (h - icon.h) / 2, off ? 0x70FFFFFF : WHITE); return; }
        int gap = in == 0 ? 0 : 3;
        String s = fit(label, Type.BOLD, w - 8 - in - gap);
        int tw = (int) width(s, Type.BOLD) - 1, tx = x + (w - tw - in - gap) / 2;
        if (icon != null) art(g, icon, tx, y + (h - icon.h) / 2, off ? 0x70FFFFFF : WHITE);
        text(g, s, tx + in + gap, y + (h - 7) / 2, Type.BOLD, col);
    }
    private static void paint(float x, float y, float w, float h, int colour, float cover) {
        // The run-dry end slides out to the right edge, then the full stroke replaces it.
        if (cover >= .999f) slice(UiArt.PAINT_FULL, x, y, w, h, colour);
        else slice(UiArt.PAINT, x, y, w * (.80f + .2f * cover) + 5 * cover, h, colour);
    }
    /** Square button with an icon only. */
    public static void tool(GuiGraphics g, UiBox b, UiArt icon, int state) { button(g, b, "", icon, (state & ON) != 0 ? SUN : 0, state); }

    /** Switch, 28 x 14. t: 0 off, 1 on; animate it. */
    public static void toggle(GuiGraphics g, int x, int y, float t, int state) {
        slice(UiArt.PAPER, x, y, 28, 14, (state & OFF) != 0 ? 0xFFEFE2CB : SHEET);
        if (t > .02f) slice(UiArt.PAINT_FULL, x + 1, y + 1, 26 * t, 12, (state & OFF) != 0 ? alpha(LEAF, .5f) : LEAF);
        slice((state & OFF) != 0 ? UiArt.DASH : UiArt.BOX, x, y, 28, 14, WHITE);
        if ((state & FOCUS) != 0) slice(UiArt.FOCUS, x - 2, y - 2, 32, 18, WHITE);
        float k = x + 1 + 13 * t; quad(k, y + .5f, k + 13, y + 13.5f, UiArt.KNOB.x, UiArt.KNOB.y, UiArt.KNOB.x + 13, UiArt.KNOB.y + 13, (state & HOVER) != 0 ? NOTE : WHITE);
        draw(g);
    }
    /** Minus, value, plus. part: 0 none, 1 minus, 2 plus is hovered. Ask stepperPart for clicks. */
    public static void stepper(GuiGraphics g, UiBox b, String value, boolean less, boolean more, int part, int state) {
        UiBox m = new UiBox(b.x(), b.y(), b.h(), b.h()), p = new UiBox(b.right() - b.h(), b.y(), b.h(), b.h());
        int s = state & (OFF | DOWN);
        button(g, m, "", UiArt.I_MINUS, 0, (less ? 0 : OFF) | (part == 1 ? HOVER | s : s & OFF)); button(g, p, "", UiArt.I_PLUS, 0, (more ? 0 : OFF) | (part == 2 ? HOVER | s : s & OFF));
        if ((state & FOCUS) != 0) { slice(UiArt.FOCUS, b.x() - 2, b.y() - 2, b.w() + 4, b.h() + 4, WHITE); draw(g); }
        centred(g, value, b.x() + b.w() / 2f, b.y() + (b.h() - 7) / 2, Type.BOLD, (state & OFF) != 0 ? INK_SOFT : INK);
    }
    public static int stepperPart(UiBox b, double mx, double my) { return !b.has(mx, my) ? 0 : mx < b.x() + b.h() ? 1 : mx >= b.right() - b.h() ? 2 : 0; }
    /** Painted line with a knob; t from 0 to 1. The knob's middle runs from x + 6 to right - 6. */
    public static void slider(GuiGraphics g, UiBox b, float t, int paint, int state) {
        int y = b.y() + b.h() / 2; float x0 = b.x() + 6, len = b.w() - 12;
        slice(UiArt.PAPER, b.x() + 2, y - 3, b.w() - 4, 6, SHEET); slice(UiArt.PAINT_FULL, b.x() + 3, y - 2.5f, Math.max(4, len * t + 3), 5, (state & OFF) != 0 ? alpha(paint, .5f) : paint);
        slice(UiArt.BOX, b.x() + 1, y - 4, b.w() - 2, 8, WHITE);
        if ((state & FOCUS) != 0) slice(UiArt.FOCUS, b.x() - 2, b.y() - 1, b.w() + 4, b.h() + 2, WHITE);
        float k = x0 + len * t - 6.5f; quad(k, y - 6.5f, k + 13, y + 6.5f, UiArt.KNOB.x, UiArt.KNOB.y, UiArt.KNOB.x + 13, UiArt.KNOB.y + 13, (state & (HOVER | DOWN)) != 0 ? NOTE : WHITE);
        draw(g);
    }
    public static float sliderValue(UiBox b, double mx) { return Mth.clamp((float) (mx - b.x() - 6) / (b.w() - 12), 0, 1); }
    /** Choice between labels side by side; the chosen one is painted. hovered -1 for none. */
    public static void choice(GuiGraphics g, UiBox b, String[] labels, int chosen, int hovered, int paint, int state) {
        boolean off = (state & OFF) != 0;
        slice(UiArt.PAPER, b.x(), b.y(), b.w(), b.h(), off ? 0xFFEFE2CB : SHEET);
        for (int i = 0; i < labels.length; i++) {
            UiBox c = b.col(i, labels.length, 0);
            if (i == chosen) slice(UiArt.PAINT_FULL, c.x() + 1, c.y() + 1, c.w() - 2, c.h() - 2, off ? alpha(paint, .5f) : paint);
            else if (i == hovered && !off) slice(UiArt.PAINT, c.x() + 2, c.y() + 1, c.w() - 4, c.h() - 2, alpha(NOTE, .8f));
        }
        slice(off ? UiArt.DASH : UiArt.BOX, b.x(), b.y(), b.w(), b.h(), WHITE);
        if ((state & FOCUS) != 0) slice(UiArt.FOCUS, b.x() - 2, b.y() - 2, b.w() + 4, b.h() + 4, WHITE);
        draw(g);
        for (int i = 0; i < labels.length; i++) { UiBox c = b.col(i, labels.length, 0); if (i > 0) fill(g, c.x(), c.y() + 4, 1, c.h() - 8, 0x5035293F); Type t = i == chosen ? Type.BOLD : Type.HAND; centred(g, fit(labels[i], t, c.w() - 4), c.x() + c.w() / 2f, c.y() + (c.h() - 7) / 2, t, off && i != chosen ? INK_SOFT : INK); }
    }
    public static int choiceAt(UiBox b, int n, double mx, double my) { if (!b.has(mx, my)) return -1; for (int i = 0; i < n; i++) if (mx < b.col(i, n, 0).right()) return i; return n - 1; }
    /** Colour field, 6 px and larger. colour 0xRRGGBB. */
    public static void swatch(GuiGraphics g, UiBox b, int colour, int state) {
        slice(UiArt.SWATCH, b.x(), b.y(), b.w(), b.h(), 0xFF000000 | colour);
        if ((state & ON) != 0) slice(UiArt.FOCUS, b.x() - 2, b.y() - 2, b.w() + 4, b.h() + 4, 0xFFFFC52E); else if ((state & HOVER) != 0) slice(UiArt.FOCUS, b.x() - 2, b.y() - 2, b.w() + 4, b.h() + 4, 0xB0FFFFFF);
        draw(g);
    }
    /** Key cap 14 high, returns its width. */
    public static int key(GuiGraphics g, String name, int x, int y) { int w = keyWidth(name); slice(UiArt.KEY, x, y, w, 14, SHEET); draw(g); centred(g, name, x + w / 2f, y + 3, Type.BOLD, INK); return w; }
    public static int keyWidth(String name) { return Math.max(14, (int) width(name, Type.BOLD) + 7); }
    /** Rolling painted bar for a share of 0 to 1. */
    public static void bar(GuiGraphics g, UiBox b, float t, int paint) { slice(UiArt.PAPER, b.x(), b.y(), b.w(), b.h(), SHEET); if (t > .01f) slice(UiArt.PAINT_FULL, b.x() + 1, b.y() + 1, (b.w() - 2) * Math.min(1, t), b.h() - 2, paint); slice(UiArt.BOX, b.x(), b.y(), b.w(), b.h(), WHITE); draw(g); }
    /** Ring around a point, filled clockwise from the top. Radius of the line is 12 at scale 1. */
    public static void ring(GuiGraphics g, float cx, float cy, float scale, float t, int paint) {
        float r = 16 * scale; quad(cx - r, cy - r, cx + r, cy + r, UiArt.RING_BACK.x, UiArt.RING_BACK.y, UiArt.RING_BACK.x + 32, UiArt.RING_BACK.y + 32, alpha(WHITE, (paint >>> 24) / 255f));
        t = Mth.clamp(t, 0, 1);
        for (int i = 0; i < 32 && i < t * 32; i++) {
            float a = Mth.TWO_PI * i / 32, b = Mth.TWO_PI * Math.min(t, (i + 1) / 32f), m = (a + b) / 2;
            wedge(cx, cy, scale, a, m, b, paint);
        }
        draw(g);
    }
    private static void wedge(float cx, float cy, float s, float a, float m, float b, int c) {
        float u = UiArt.RING.x + 16, v = UiArt.RING.y + 16, k = 15.5f, ax = Mth.sin(a) * k, ay = -Mth.cos(a) * k, mx = Mth.sin(m) * k, my = -Mth.cos(m) * k, bx = Mth.sin(b) * k, by = -Mth.cos(b) * k;
        corners(cx, cy, u, v, cx + bx * s, cy + by * s, u + bx, v + by, cx + mx * s, cy + my * s, u + mx, v + my, cx + ax * s, cy + ay * s, u + ax, v + ay, c);
    }
    /** Note beside the mouse, kept on the screen. Draw it last. */
    public static void tooltip(GuiGraphics g, String s, int mx, int my, int sw, int sh) {
        List<String> l = wrap(s, Type.HAND, Math.min(170, sw - 24), 8);
        int w = 0; for (String x : l) w = Math.max(w, (int) width(x, Type.HAND));
        UiBox b = tooltipBox(w + 13, l.size() * 11 + 9, mx, my, sw, sh);
        g.pose().pushPose(); g.pose().translate(0, 0, 300);
        tag(g, b, NOTE);
        for (int i = 0; i < l.size(); i++) text(g, l.get(i), b.x() + 7, b.y() + 6 + i * 11, Type.HAND, INK);
        g.pose().popPose();
    }
    static UiBox tooltipBox(int w, int h, int mx, int my, int sw, int sh) {
        int x = mx + 10, y = my + 12;
        if (x + w > sw - 2) x = Math.max(2, mx - w - 6);
        if (y + h > sh - 2) y = Math.max(2, my - h - 6);
        return new UiBox(Math.min(x, Math.max(2, sw - w - 2)), y, w, h);
    }

    /** Vertical scrolling of a clipped area. Wheel and drag on the thumb; the picture follows smoothly. */
    public static final class Scroll {
        private float shown, target, grab = Float.NaN; private long last;
        public int content; public UiBox view = UiBox.NONE;
        public void set(UiBox view, int content) { this.view = view; this.content = content; target = Mth.clamp(target, 0, max()); shown = Mth.clamp(shown, 0, max()); }
        public int max() { return Math.max(0, content - view.h()); }
        public int offset() { return Math.round(shown); }
        public boolean needed() { return max() > 0; }
        public boolean wheel(double notches) { if (!needed()) return false; target = Mth.clamp(target - (float) notches * 26, 0, max()); return true; }
        public void jump(int offset) { shown = target = Mth.clamp(offset, 0, max()); }
        /** Brings a row of the content into view. */
        public void reveal(int top, int bottom) { if (top < target) target = Math.max(0, top); else if (bottom > target + view.h()) target = Math.min(max(), bottom - view.h()); }
        /** Call once per frame before drawing. */
        public void step() { long n = millis.getAsLong(); shown = approach(shown, target, 18, Math.min(100, n - last) / 1000f); if (Math.abs(shown - target) < .4f) shown = target; last = n; }
        public UiBox track() { return new UiBox(view.right() + 2, view.y(), 6, view.h()); }
        private UiBox thumb() { UiBox t = track(); int h = Math.max(16, t.h() * view.h() / Math.max(1, content)); return new UiBox(t.x(), t.y() + Math.round((t.h() - h) * (max() == 0 ? 0 : shown / max())), 6, h); }
        public boolean press(double mx, double my) { if (!needed() || !track().inset(-2, 0).has(mx, my)) return false; UiBox t = thumb(); grab = t.has(t.x(), my) ? (float) my - t.y() : t.h() / 2f; drag(my); return true; }
        public boolean drag(double my) { if (Float.isNaN(grab)) return false; UiBox t = thumb(); target = shown = Mth.clamp(((float) my - grab - view.y()) / Math.max(1, view.h() - t.h()), 0, 1) * max(); return true; }
        public void release() { grab = Float.NaN; }
        public void bar(GuiGraphics g) { if (!needed()) return; UiBox t = track(), k = thumb(); fill(g, t.x() + 2.5f, t.y(), 1, t.h(), 0x5035293F); Ui.slice(g, UiArt.THUMB, k.x(), k.y(), k.w(), k.h(), WHITE); }
    }

    // ---- toasts ----
    private record Toast(String text, UiArt icon, long born) {}
    private static final List<Toast> TOASTS = new ArrayList<>();
    private static final int TOAST_MS = 4200;
    /** Short note at the upper right for a few seconds. icon may be null. The HUD draws it, also over screens of the mod. */
    public static void toast(UiArt icon, String text) { TOASTS.removeIf(t -> t.text.equals(text)); TOASTS.add(new Toast(text, icon, millis.getAsLong())); if (TOASTS.size() > 4) TOASTS.removeFirst(); }
    public static void clearToasts() { TOASTS.clear(); }
    /** Draws and ages the notes, newest at the bottom. */
    public static void toasts(GuiGraphics g, int right, int y, int maxWidth) {
        if (TOASTS.isEmpty()) return;
        long now = millis.getAsLong();
        TOASTS.removeIf(t -> now - t.born > TOAST_MS);
        for (int i = 0; i < TOASTS.size(); i++) {
            Toast t = TOASTS.get(i); int in = t.icon == null ? 0 : t.icon.w + 3;
            List<String> l = wrap(t.text, Type.HAND, maxWidth - 16 - in, 3);
            int w = 0; for (String s : l) w = Math.max(w, (int) width(s, Type.HAND));
            int h = Math.max(t.icon == null ? 0 : 20, l.size() * 11 + 9); w += 15 + in;
            float age = (now - t.born) / 1000f, x = right - w * Math.min(easeOut(age / .25f), 1 - easeIn((age - TOAST_MS / 1000f + .25f) / .25f));
            tag(g, new UiBox(Math.round(x), y, w, h), NOTE);
            if (t.icon != null) art(g, t.icon, Math.round(x) + 5, y + (h - t.icon.h) / 2);
            for (int k = 0; k < l.size(); k++) text(g, l.get(k), Math.round(x) + 7 + in, y + (h - l.size() * 11) / 2 + 2 + k * 11, Type.HAND, INK);
            y += h + 4;
        }
    }

    // ---- motion and colour ----
    /** Exponential approach, independent of the frame rate. */
    public static float approach(float from, float to, float speed, float seconds) { return to + (from - to) * (float) Math.exp(-speed * seconds); }
    public static float easeOut(float t) { t = 1 - Mth.clamp(t, 0, 1); return 1 - t * t * t; }
    public static float easeIn(float t) { t = Mth.clamp(t, 0, 1); return t * t * t; }
    /** Overshoots a little and settles. */
    public static float bounce(float t) { t = Mth.clamp(t, 0, 1) - 1; return 1 + 2.7f * t * t * t + 1.7f * t * t; }
    public static int alpha(int colour, float a) { return colour & 0xFFFFFF | Math.round((colour >>> 24) * Mth.clamp(a, 0, 1)) << 24; }
    public static int shade(int c, float k) { return c & 0xFF000000 | (int) ((c >> 16 & 255) * k) << 16 | (int) ((c >> 8 & 255) * k) << 8 | (int) ((c & 255) * k); }

    // ---- in the world ----
    /** Runs drawing code on a flat board in the world. pose: x to the right, y DOWN, one unit = one GUI pixel (scale it yourself), at the board's top left, z towards the viewer. Works inside block entity and entity renderers. */
    public static void inWorld(PoseStack pose, int light, Consumer<GuiGraphics> drawing) {
        Minecraft mc = Minecraft.getInstance();
        var buffers = mc.renderBuffers().bufferSource();
        buffers.endLastBatch();
        GuiGraphics g = new GuiGraphics(mc, buffers);
        g.pose().last().pose().set(pose.last().pose()); g.pose().last().normal().set(pose.last().normal());
        Gl.world = true; Gl.light = light; Gl.first = true;
        RenderSystem.disableCull(); RenderSystem.enableDepthTest(); RenderSystem.enablePolygonOffset(); RenderSystem.polygonOffset(-1, -10);
        try { drawing.accept(g); }
        finally {
            Gl.world = false; count = 0;
            RenderSystem.polygonOffset(0, 0); RenderSystem.disablePolygonOffset(); RenderSystem.depthMask(true); RenderSystem.enableCull(); RenderSystem.disableBlend();
        }
    }

    /** The real thing. */
    private static final class Gl implements Backend {
        static boolean world, first; static int light;
        private record Line(FormattedCharSequence text, float width) {}
        @SuppressWarnings("unchecked") private final Map<String, Line>[] lines = new Map[]{new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashMap<>()};
        private final ResourceLocation[] sheets = new ResourceLocation[UiArt.SCALES.length];
        private int guiScale; private Object cachedLanguage;
        Gl() { for (int i = 0; i < sheets.length; i++) sheets[i] = PaintedPropHunt.id("textures/gui/ui_" + UiArt.SCALES[i] + ".png"); }

        // A board in the world is seen from any distance: medium detail.
        @Override public int scale() { return world ? 4 : Math.max(1, (int) Math.round(Minecraft.getInstance().getWindow().getGuiScale())); }
        private ResourceLocation sheet() { int s = scale(); for (int i = 0; i < sheets.length; i++) if (UiArt.SCALES[i] >= s) return sheets[i]; return sheets[sheets.length - 1]; }
        private static float bright() { return world ? .35f + .65f * Math.max(LightTexture.block(light), LightTexture.sky(light)) / 15f : 1; }

        @Override public void quads(GuiGraphics g, float[] q, int[] colours, int count) {
            RenderSystem.setShaderTexture(0, sheet());
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
            Matrix4f m = g.pose().last().pose();
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            float l = bright(), w = 1f / UiArt.SHEET_W, h = 1f / UiArt.SHEET_H;
            for (int i = 0, p = 0; i < count; i++) {
                int c = l == 1 ? colours[i] : shade(colours[i], l);
                for (int k = 0; k < 4; k++, p += 4) b.addVertex(m, q[p], q[p + 1], 0).setUv(q[p + 2] * w, q[p + 3] * h).setColor(c);
            }
            show(b);
        }
        @Override public void picture(GuiGraphics g, ResourceLocation t, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int colour) {
            RenderSystem.setShaderTexture(0, t);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
            Matrix4f m = g.pose().last().pose(); int c = shade(colour, bright());
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            b.addVertex(m, x, y, 0).setUv(u0, v0).setColor(c); b.addVertex(m, x, y + h, 0).setUv(u0, v1).setColor(c); b.addVertex(m, x + w, y + h, 0).setUv(u1, v1).setColor(c); b.addVertex(m, x + w, y, 0).setUv(u1, v0).setColor(c);
            show(b);
        }
        private static void show(BufferBuilder b) {
            BufferUploader.drawWithShader(b.buildOrThrow());
            // The first sheet of a board fills the depth buffer, the rest is painted on top of it in order.
            if (world && first) { first = false; RenderSystem.depthMask(false); }
            if (!world) RenderSystem.disableBlend();
        }

        private Line line(String s, Type t) {
            int scale = Math.min(10, scale()); Object lang = net.minecraft.locale.Language.getInstance();
            if (!world && scale != guiScale || lang != cachedLanguage) { for (var m : lines) m.clear(); if (!world) guiScale = scale; cachedLanguage = lang; }
            // Boards in the world have their own scale, and both are drawn in every frame.
            Map<String, Line> m = lines[t.ordinal() + (world ? 3 : 0)];
            Line l = m.get(s);
            if (l == null) {
                if (m.size() > 500) m.clear();
                Component c = Component.literal(s).withStyle(Style.EMPTY.withFont(t.fonts[scale]));
                l = new Line(c.getVisualOrderText(), Minecraft.getInstance().font.getSplitter().stringWidth(c));
                m.put(s, l);
            }
            return l;
        }
        @Override public float width(String s, Type t) { return line(s, t).width; }
        @Override public void text(GuiGraphics g, String s, float x, float y, Type t, int colour) {
            Line l = line(s, t); Font font = Minecraft.getInstance().font;
            if (!world) { g.drawString(font, l.text, x, y, colour, false); return; }
            font.drawInBatch(l.text, x, y, colour, false, g.pose().last().pose(), g.bufferSource(), Font.DisplayMode.POLYGON_OFFSET, 0, light);
            g.bufferSource().endBatch();
            // The text's render type has put its own depth and offset state back to vanilla's.
            RenderSystem.enablePolygonOffset(); RenderSystem.polygonOffset(-1, -10); RenderSystem.depthMask(false); RenderSystem.disableCull(); RenderSystem.enableDepthTest();
        }
        @Override public void clip(GuiGraphics g, int x, int y, int w, int h) { if (!world) g.enableScissor(x, y, x + w, y + h); }
        @Override public void unclip(GuiGraphics g) { if (!world) g.disableScissor(); }
    }
}
