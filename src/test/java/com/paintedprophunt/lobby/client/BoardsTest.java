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
import net.minecraft.world.phys.Vec3;

/**
 * Every board stays inside its paper, every text has a translation. Runs from the project folder.
 * With -Dlobby.out=DIR it also writes the boards as pictures (-Dlobby.fonts=DIR: folder with marker.ttf and hand_bold.ttf), which lobby.py puts into its views.
 */
public final class BoardsTest {
    private static JsonObject lang;
    private static Font marker, hand;
    private static BufferedImage sheet;

    /** Texts of our own must fit without an ellipsis. */
    private static boolean whole;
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
        /** The game draws both fonts ten pixels to the em; a capital is 7 pixels high in one and 14 in the other. */
        private Font at(float cap, boolean m) { return (m ? marker : hand).deriveFont(cap * 10 / (m ? 14 : 7)); }
        @Override public void text(String s, float x, float y, float cap, boolean m, int c, int layer) {
            if (whole && s.endsWith("…")) throw new AssertionError(name + ": cut short: " + s);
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
        for (String c : new String[]{"practice", "taunts"}) board("card_" + c, 4.2f * 16, 24, p -> Boards.card(p, p.tr("paintedprophunt.lobby.card." + c), 4.2f));
        board("plate", 120, 90, p -> Boards.plate(p, "Derek", 20 * 252 + 7, 20 * 41.5, false, 0xE0FFC52E));
        board("plate_win", 120, 90, p -> Boards.plate(p, "WWWWWWWWWWWWWWWW", 72000, 72000, true, 0xE086DCC8));
        board("reserved", 120, 74, p -> Boards.reserved(p)); board("waiting", 104, 104, p -> Boards.waiting(p, 0xE0FFC52E));
        for (String n : new String[]{"Grandma's House", "The Museum of Slightly Wrong Paintings", "Closing Time", "W".repeat(48), "The Wonderful Wandering Workshop Of Mister Wimble"}) board("name_" + n.length(), 304, 304, p -> Boards.map(p, n, longText, 6, 16, null, true));
        board("back", 120, 90, p -> Boards.back(p, "Derek"));
        board("next", 40, 40, p -> Boards.turner(p, true)); board("prev", 40, 40, p -> Boards.turner(p, false)); board("page", 60, 30, p -> Boards.pageNumber(p, 6, 6));
        whole = true;
        for (File dir : new File("src/main/resources/data/paintedprophunt/paintedprophunt_maps").listFiles()) {
            JsonObject j = JsonParser.parseString(Files.readString(dir.toPath().resolve("map.json"))).getAsJsonObject(), n = j.getAsJsonObject("players"); String d = j.get("description").getAsString();
            check(d.length() <= 60, dir.getName() + ": the description is longer than 60 letters");
            board("real_" + dir.getName(), 304, 304, p -> Boards.map(p, j.get("name").getAsString(), d, n.get("min").getAsInt(), n.get("max").getAsInt(), null, true));
        }
        board("settings_whole", 304, 304, p -> Boards.settings(p, MatchSettings.DEFAULT, "H")); board("reserved_whole", 120, 74, p -> Boards.reserved(p));
        for (String c : new String[]{"practice", "taunts"}) board("whole_" + c, 4.2f * 16, 24, p -> Boards.card(p, p.tr("paintedprophunt.lobby.card." + c), 4.2f));
        // the drawn curve lies on the paper of the mesh, a hair above it
        JsonObject marks = JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/paintedprophunt/desk/desk.json"))).getAsJsonObject().getAsJsonObject("markers");
        java.util.Map<String, com.paintedprophunt.api.MapService.Spot> m = new java.util.HashMap<>();
        marks.entrySet().forEach(e -> { var q = e.getValue().getAsJsonObject().getAsJsonArray("pos"); m.put(e.getKey(), new com.paintedprophunt.api.MapService.Spot(new Vec3(q.get(0).getAsDouble(), q.get(1).getAsDouble(), q.get(2).getAsDouble()), 0)); });
        JsonObject desk = JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/paintedprophunt/desk/desk.json"))).getAsJsonObject(), book = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/paintedprophunt/scenery/desk/sketchbook.json"))).getAsJsonObject();
        Vec3 foot = null; for (var e : desk.getAsJsonArray("scenery")) if (e.getAsJsonObject().get("mesh").getAsString().equals("desk/sketchbook")) { var q = e.getAsJsonObject().getAsJsonArray("pos"); foot = new Vec3(q.get(0).getAsDouble(), q.get(1).getAsDouble(), q.get(2).getAsDouble()); }
        Page[] leaves = {Page.of(m, "map_display", 1), Page.of(m, "settings_board", -1)}; int[] seen = {0, 0};
        for (var g : book.getAsJsonArray("groups")) if (g.getAsJsonObject().get("texture").getAsString().endsWith("/page")) {
            var v = g.getAsJsonObject().getAsJsonArray("vertices");
            for (int i = 0; i < v.size(); i += 8) {
                Vec3 at = foot.add(v.get(i).getAsDouble(), v.get(i + 1).getAsDouble(), v.get(i + 2).getAsDouble());
                for (int k = 0; k < 2; k++) {
                    Vec3 d = at.subtract(leaves[k].middle()); double x = d.dot(leaves[k].right()), y = d.dot(leaves[k].up()), z = d.dot(leaves[k].normal());
                    if (Math.abs(x) > Page.WIDTH / 2 - .7 || Math.abs(y) > Page.HEIGHT / 2 + .01 || k == 1 && x > Page.WIDTH / 2 - 1.2 && y < 1.2 - Page.HEIGHT / 2) continue; // the other leaf, the edges, the lifted corner
                    check(Math.abs(z - leaves[k].height(x)) < .004, "paper of leaf " + k + " at " + x + " " + y + " is " + z + " high, the lettering expects " + leaves[k].height(x)); seen[k]++;
                }
            }
        }
        check(seen[0] > 60 && seen[1] > 60, "both leaves were measured");
        Page l = leaves[0]; check(Math.abs(l.normal().dot(l.up())) < .001 && Math.abs(l.right().dot(l.up())) < .001 && l.normal().y > 0, "a leaf is a right-angled frame leaning back");
        Vec3 eye = l.middle().add(l.normal().scale(3)); check(l.hit(eye, l.normal().scale(-1)) < 3 && l.hit(eye, l.normal()) > 1e9 && l.hit(eye.add(l.right().scale(9)), l.normal().scale(-1)) > 1e9, "aiming at a leaf");
        double yaw = Math.toRadians(marks.getAsJsonObject("settings_board").get("yaw").getAsDouble()); Vec3 c = leaves[1].middle(), out = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), stand = new Vec3(c.x, 13 + 1.62, c.z).add(out.scale(5)), look = new Vec3(c.x, 16, c.z).add(out.scale(1.3)).subtract(stand).normalize();
        check(leaves[1].hit(stand, look) < 4.4, "a player in front of the wooden rest reaches the page: " + leaves[1].hit(stand, look));
        // fitted sizes
        check(Boards.time(252).equals("4:12") && Boards.time(3600).equals("60:00") && Boards.time(5).equals("0:05"), "clock");
        check(Works.scale(.2f, .3f) == 2, "small forms at most double"); check(Works.scale(3, 1) * 3 <= 1.501f && Works.scale(.5f, 8) * 8 <= 2.401f, "large forms stay on their pot");
    }
    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
