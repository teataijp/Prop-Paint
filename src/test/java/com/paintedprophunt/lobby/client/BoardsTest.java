package com.paintedprophunt.lobby.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.paintedprophunt.core.ElimMode;
import com.paintedprophunt.core.IdentMode;
import com.paintedprophunt.core.MatchSettings;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/**
 * Every board stays inside its paper, every text has a translation. Runs from the project folder.
 * With -Dlobby.out=DIR it also writes the boards as pictures (-Dlobby.fonts=DIR: folder with marker.ttf and hand_bold.ttf), which lobby.py puts into its views.
 */
public final class BoardsTest {
    private static JsonObject lang;
    private static Font marker, hand;
    private static BufferedImage sheet;

    private static final class Paper implements Pen {
        final Graphics2D g; final float w, h; final String name; float reach;
        Paper(String name, Graphics2D g, float w, float h) { this.name = name; this.g = g; this.w = w; this.h = h; }
        private void inside(float x0, float y0, float x1, float y1, String what) { if (x0 < -w / 2 - .5f || x1 > w / 2 + .5f || y0 < -h / 2 - .5f || y1 > h / 2 + .5f) throw new AssertionError(name + ": \"" + what + "\" leaves the board: " + x0 + " " + y0 + " " + x1 + " " + y1); }
        @Override public void art(Art a, float x, float y, float w, float h, int c, int layer) {
            float l = Math.min(x, x + w), r = Math.max(x, x + w); inside(l, y, r, y + h, a.name());
            if (g == null) return;
            BufferedImage t = new BufferedImage(a.w, a.h, BufferedImage.TYPE_INT_ARGB);
            for (int j = 0; j < a.h; j++) for (int i = 0; i < a.w; i++) t.setRGB(i, j, (int) ((sheet.getRGB(a.x + i, a.y + j) >>> 24) * (c >>> 24) / 255f) << 24 | c & 0xFFFFFF);
            g.drawImage(t, new AffineTransform(w / a.w, 0, 0, h / a.h, x, y), null);
        }
        private Font at(float cap, boolean m) { Font f = m ? marker : hand; double unit = f.deriveFont(100f).createGlyphVector(new java.awt.font.FontRenderContext(null, true, true), "H").getVisualBounds().getHeight(); return f.deriveFont((float) (cap * 100 / unit)); }
        @Override public void text(String s, float x, float y, float cap, boolean m, int c, int layer) {
            inside(x, y - cap * .3f, x + width(s, cap, m), y + cap * 1.3f, s);
            if (cap < 4) throw new AssertionError(name + ": too small to read: " + s);
            if (g != null) { g.setFont(at(cap, m)); g.setColor(new Color(c, true)); g.drawString(s, x, y + cap); }
        }
        @Override public float width(String s, float cap, boolean m) { return (float) at(cap, m).getStringBounds(s, new java.awt.font.FontRenderContext(null, true, true)).getWidth(); }
        @Override public String tr(String key, Object... args) {
            if (!lang.has(key)) throw new AssertionError("no text for " + key);
            return String.format(lang.get(key).getAsString(), args);
        }
    }

    private static void board(String name, float w, float h, Consumer<Pen> how) throws Exception {
        String out = System.getProperty("lobby.out"); BufferedImage im = null; Graphics2D g = null;
        if (out != null) {
            float k = 4; im = new BufferedImage((int) (w * k), (int) (h * k), BufferedImage.TYPE_INT_ARGB); g = im.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g.scale(k, k); g.translate(w / 2, h / 2);
        }
        how.accept(new Paper(name, g, w, h));
        if (out != null) { new File(out).mkdirs(); ImageIO.write(im, "png", new File(out, name + ".png")); }
    }

    public static void main(String[] a) throws Exception {
        System.setProperty("java.awt.headless", "true");
        lang = JsonParser.parseString(Files.readString(Path.of("src/main/lang/lobby.json"))).getAsJsonObject(); JsonParser.parseString(Files.readString(Path.of("src/main/lang/ui.json"))).getAsJsonObject().entrySet().forEach(e -> lang.add(e.getKey(), e.getValue()));
        sheet = ImageIO.read(new File("src/main/resources/assets/paintedprophunt/textures/lobby/sheet.png"));
        String f = System.getProperty("lobby.fonts");
        marker = f == null ? new Font(Font.SANS_SERIF, Font.BOLD, 10) : Font.createFont(Font.TRUETYPE_FONT, new File(f, "marker.ttf")); hand = f == null ? marker : Font.createFont(Font.TRUETYPE_FONT, new File(f, "hand_bold.ttf"));
        String longText = "A garden behind the house with a greenhouse, a shed and far too many cubes for anybody to count before the hunt begins. ".repeat(4);
        board("map", 304, 304, p -> Boards.map(p, "Test Arena", "A walled yard with a house, a greenhouse, a garage and one lane.", 2, 12, null, true));
        board("map_long", 304, 304, p -> Boards.map(p, "The Extraordinarily Long Winded Name Of A Map By Somebody", longText, 2, 64, null, false));
        board("map_bad", 304, 304, p -> Boards.map(p, "Broken", "", 4, 4, longText, false));
        board("settings", 304, 304, p -> Boards.settings(p, MatchSettings.DEFAULT, "H"));
        board("settings_other", 304, 304, p -> Boards.settings(p, new MatchSettings("x", 3, 600, 3600, 999, false, 60, 128, ElimMode.INFECTION, IdentMode.OUTLINE, true, true), "Right Control"));
        for (String c : new String[]{"practice", "taunts", "gallery"}) {
            float n = c.equals("practice") ? 9 : 7; int paint = c.equals("practice") ? Pen.LEAF : c.equals("taunts") ? 0xFFFFA04A : Pen.SUN;
            for (String t : c.equals("gallery") ? new String[]{"gallery.text", "gallery.empty"} : new String[]{c + ".text"}) board("card_" + t, n * 16, 48, p -> Boards.card(p, p.tr("paintedprophunt.lobby.card." + c), p.tr("paintedprophunt.lobby.card." + t), n, paint));
        }
        board("plate", 120, 90, p -> Boards.plate(p, "Derek", 20 * 252 + 7, 20 * 41.5, false, 0xE0FFC52E));
        board("plate_win", 120, 90, p -> Boards.plate(p, "WWWWWWWWWWWWWWWW", 72000, 72000, true, 0xE086DCC8));
        board("back", 120, 90, p -> Boards.back(p, "Derek"));
        board("next", 40, 40, p -> Boards.turner(p, true)); board("prev", 40, 40, p -> Boards.turner(p, false)); board("page", 60, 30, p -> Boards.pageNumber(p, 6, 6));
        // fitted sizes
        check(Boards.time(252).equals("4:12") && Boards.time(3600).equals("60:00") && Boards.time(5).equals("0:05"), "clock");
        check(Works.scale(.2f, .3f) == 2, "small forms at most double"); check(Works.scale(3, 1) * 3 <= 1.501f && Works.scale(.5f, 8) * 8 <= 2.401f, "large forms stay on their pot");
    }
    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
