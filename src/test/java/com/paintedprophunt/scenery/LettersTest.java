package com.paintedprophunt.scenery;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Letters are read from the real fonts, filled completely and once, and closed on every side. */
public class LettersTest {
    static TrueType font(String n) throws Exception { return new TrueType(Files.readAllBytes(Path.of("src/main/resources/assets/paintedprophunt/font/" + n + ".ttf"))); }

    public static void main(String[] a) throws Exception {
        String all = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!?&%#@()-+'\"$ÄÖÜäöüßéçñ";
        for (String f : List.of("hand", "hand_bold", "marker")) {
            TrueType t = font(f); int quads = 0; check(t.cap > 500, f + " cap " + t.cap);
            for (int c : all.codePoints().toArray()) {
                check(t.has(c), f + " has " + Character.toString(c)); List<float[]> k = t.glyph(c).contours(); check(!k.isEmpty(), "outline");
                double want = 0, got = 0; boolean flip = false; double big = 0; for (float[] p : k) { double x = Letters.area(p); want += x; if (Math.abs(x) > Math.abs(big)) big = x; }
                List<float[]> use = k; if (big < 0) use = k.stream().map(p -> { float[] r = new float[p.length]; for (int i = 0; i < p.length; i += 2) { r[i] = p[p.length - 2 - i]; r[i + 1] = p[p.length - 1 - i]; } return r; }).toList();
                use = use.stream().map(p -> Letters.simple(p, t.cap * .009f)).toList(); double all2 = 0; for (float[] p : use) all2 += Letters.area(p); check(Math.abs(all2 - Math.abs(want)) < Math.abs(want) * .05, f + " simplified shape keeps its area"); want = all2;
                for (float[] p : Letters.triangles(use)) { double x = Letters.area(p); check(x > 0, "triangles face the reader"); got += x; }
                check(Math.abs(got - Math.abs(want)) < Math.abs(want) * .002, f + " " + Character.toString(c) + " is filled exactly: " + got + " of " + want);
            }
            for (int rim : new int[]{0, 0xFF2B2440}) {
                Letters.Solid s = Letters.build(t, "CLOSING TIME", 1, .2f, 0xFFFFCC33, rim); quads = s.quads();
                float lo = 9, hi = -9, l = 99, r = -99; for (int i = 0; i < s.vertices().length; i += 8) { l = Math.min(l, s.vertices()[i]); r = Math.max(r, s.vertices()[i]); lo = Math.min(lo, s.vertices()[i + 1]); hi = Math.max(hi, s.vertices()[i + 1]); check(Math.abs(s.vertices()[i + 2]) <= .1001, "depth"); }
                check(Math.abs(l + r) < .15 && Math.abs(lo + hi) < .25 && hi - lo > .95 && hi - lo < 1.6, "centred " + l + " " + r + " " + lo + " " + hi);
                double shut = volume(s.vertices()); check(shut > 0, "faces look outwards " + shut);
                System.out.println(f + (rim == 0 ? " plain " : " rim ") + quads + " quads for 11 letters");
                check(quads < 11 * 260, "quads " + quads);
            }
        }
    }
    /** Signed volume of the closed surface. */
    static double volume(float[] v) {
        double s = 0; for (int q = 0; q < v.length; q += 32) for (int t = 0; t < 2; t++) { int b = q + 8 + t * 8, c = b + 8; s += (v[q] * (v[b + 1] * v[c + 2] - v[b + 2] * v[c + 1]) - v[q + 1] * (v[b] * v[c + 2] - v[b + 2] * v[c]) + v[q + 2] * (v[b] * v[c + 1] - v[b + 1] * v[c])) / 6; }
        return s;
    }
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
