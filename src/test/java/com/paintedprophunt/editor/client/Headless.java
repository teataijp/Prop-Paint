package com.paintedprophunt.editor.client;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.paintedprophunt.client.Ui;
import com.paintedprophunt.client.UiArt;
import com.paintedprophunt.client.UiBox;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.imageio.ImageIO;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The ui module's offline rasteriser (same file there). Runs the shipped drawing code without a client: a small software rasteriser behind Ui.Backend. Also notes everything that left the picture. */
final class Headless implements Ui.Backend {
    static final Path ASSETS = Path.of(System.getProperty("assets", "src/main/resources/assets/paintedprophunt"));
    /** Texts outside the screen or the clip, or wider than nothing: collected for the test. */
    final List<String> stray = new ArrayList<>();
    final Map<ResourceLocation, BufferedImage> pictures = new HashMap<>();
    int scale = 2, gw, gh; long now = 100_000;
    BufferedImage out; boolean paint = true;
    private int[] px; private final Deque<UiBox> clips = new ArrayDeque<>(); private final Font[] fonts = new Font[3];
    private static final FontRenderContext FRC = new FontRenderContext(null, true, true);
    private final Map<Integer, BufferedImage> sheets = new HashMap<>();

    Headless() throws Exception {
        for (Ui.Type t : Ui.Type.values()) fonts[t.ordinal()] = Font.createFont(Font.TRUETYPE_FONT, ASSETS.resolve("font/" + t.file + ".ttf").toFile()).deriveFont(10f);
        Map<String, String> lang = new HashMap<>();
        for (File f : new File("src/main/lang").listFiles()) JsonParser.parseString(Files.readString(f.toPath())).getAsJsonObject().entrySet().forEach(e -> lang.put(e.getKey(), e.getValue().getAsString()));
        Language.inject(new Language() {
            @Override public String getOrDefault(String k, String d) { return lang.getOrDefault(k, d); }
            @Override public boolean has(String k) { return lang.containsKey(k); }
            @Override public boolean isDefaultRightToLeft() { return false; }
            @Override public FormattedCharSequence getVisualOrder(FormattedText t) { return s -> t.visit((st, x) -> net.minecraft.util.StringDecomposer.iterateFormatted(x, st, s) ? Optional.empty() : FormattedText.STOP_ITERATION, Style.EMPTY).isPresent(); }
        });
        Ui.backend = this; Ui.millis = () -> now;
    }

    GuiGraphics begin(BufferedImage background, int w, int h, int scale) {
        this.scale = scale; gw = w / scale; gh = h / scale; clips.clear(); stray.clear();
        out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        if (background != null) out.createGraphics().drawImage(background, 0, 0, w, h, null);
        px = ((DataBufferInt) out.getRaster().getDataBuffer()).getData();
        return graphics();
    }
    static GuiGraphics graphics() {
        try {
            Field u = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); u.setAccessible(true);
            GuiGraphics g = (GuiGraphics) ((sun.misc.Unsafe) u.get(null)).allocateInstance(GuiGraphics.class);
            set(g, "pose", new PoseStack());
            var c = Class.forName("net.minecraft.client.gui.GuiGraphics$ScissorStack").getDeclaredConstructor(); c.setAccessible(true); set(g, "scissorStack", c.newInstance());
            return g;
        } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
    }
    private static void set(Object o, String f, Object v) throws ReflectiveOperationException { Field x = GuiGraphics.class.getDeclaredField(f); x.setAccessible(true); x.set(o, v); }

    private UiBox clip() { return clips.isEmpty() ? new UiBox(0, 0, gw, gh) : clips.peek(); }
    @Override public int scale() { return scale; }
    @Override public void clip(GuiGraphics g, int x, int y, int w, int h) { UiBox c = clip(); int x0 = Math.max(x, c.x()), y0 = Math.max(y, c.y()), x1 = Math.min(x + w, c.right()), y1 = Math.min(y + h, c.bottom()); clips.push(new UiBox(x0, y0, Math.max(0, x1 - x0), Math.max(0, y1 - y0))); }
    @Override public void unclip(GuiGraphics g) { clips.pop(); }
    @Override public float width(String s, Ui.Type t) { return (float) fonts[t.ordinal()].getStringBounds(s, FRC).getWidth(); }

    private BufferedImage sheet() {
        int k = UiArt.SCALES[UiArt.SCALES.length - 1]; for (int s : UiArt.SCALES) if (s >= scale) { k = s; break; }
        return sheets.computeIfAbsent(k, s -> { try { return argb(ImageIO.read(ASSETS.resolve("textures/gui/ui_" + s + ".png").toFile())); } catch (java.io.IOException e) { throw new RuntimeException(e); } });
    }
    static BufferedImage argb(BufferedImage i) { BufferedImage o = new BufferedImage(i.getWidth(), i.getHeight(), BufferedImage.TYPE_INT_ARGB); o.createGraphics().drawImage(i, 0, 0, null); return o; }

    @Override public void quads(GuiGraphics g, float[] q, int[] colours, int count) {
        if (!paint) return;
        Matrix4f m = g.pose().last().pose(); BufferedImage t = sheet(); float k = (float) t.getWidth() / UiArt.SHEET_W;
        for (int i = 0; i < count; i++) {
            float[] v = new float[16];
            for (int c = 0; c < 4; c++) { int p = i * 16 + c * 4; Vector3f a = m.transformPosition(q[p], q[p + 1], 0, new Vector3f()); v[c * 4] = a.x * scale; v[c * 4 + 1] = a.y * scale; v[c * 4 + 2] = q[p + 2] * k; v[c * 4 + 3] = q[p + 3] * k; }
            quad(t, v, colours[i]);
        }
    }
    @Override public void picture(GuiGraphics g, ResourceLocation r, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int colour) {
        BufferedImage t = pictures.get(r); if (!paint || t == null) return;
        Matrix4f m = g.pose().last().pose(); float[][] c = {{x, y, u0, v0}, {x, y + h, u0, v1}, {x + w, y + h, u1, v1}, {x + w, y, u1, v0}}; float[] v = new float[16];
        for (int i = 0; i < 4; i++) { Vector3f a = m.transformPosition(c[i][0], c[i][1], 0, new Vector3f()); v[i * 4] = a.x * scale; v[i * 4 + 1] = a.y * scale; v[i * 4 + 2] = c[i][2] * t.getWidth(); v[i * 4 + 3] = c[i][3] * t.getHeight(); }
        quad(t, v, colour);
    }
    void quad(BufferedImage t, float[] v, int colour) { tri(t, v, 0, 1, 2, colour); tri(t, v, 0, 2, 3, colour); }
    /** Bilinear, straight alpha, pixel centres, top-left rule by half-open edges. */
    private void tri(BufferedImage t, float[] v, int a, int b, int c, int colour) {
        float ax = v[a * 4], ay = v[a * 4 + 1], bx = v[b * 4], by = v[b * 4 + 1], cx = v[c * 4], cy = v[c * 4 + 1], area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
        if (Math.abs(area) < 1e-6) return;
        UiBox k = clip(); int W = out.getWidth(), H = out.getHeight();
        int x0 = Math.max(Math.max(0, k.x() * scale), (int) Math.floor(Math.min(ax, Math.min(bx, cx)))), x1 = Math.min(Math.min(W, k.right() * scale), (int) Math.ceil(Math.max(ax, Math.max(bx, cx))) + 1);
        int y0 = Math.max(Math.max(0, k.y() * scale), (int) Math.floor(Math.min(ay, Math.min(by, cy)))), y1 = Math.min(Math.min(H, k.bottom() * scale), (int) Math.ceil(Math.max(ay, Math.max(by, cy))) + 1);
        int[] tex = ((DataBufferInt) t.getRaster().getDataBuffer()).getData(); int tw = t.getWidth(), th = t.getHeight();
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
            float X = x + .5f + 1e-4f, Y = y + .5f + 1.3e-4f, wa = ((bx - X) * (cy - Y) - (by - Y) * (cx - X)) / area, wb = ((cx - X) * (ay - Y) - (cy - Y) * (ax - X)) / area, wc = 1 - wa - wb;
            if (wa < 0 || wb < 0 || wc < 0) continue;
            float U = wa * v[a * 4 + 2] + wb * v[b * 4 + 2] + wc * v[c * 4 + 2] - .5f, V = wa * v[a * 4 + 3] + wb * v[b * 4 + 3] + wc * v[c * 4 + 3] - .5f;
            int u = (int) Math.floor(U), w = (int) Math.floor(V); float fu = U - u, fv = V - w;
            float A = 0, R = 0, G = 0, B = 0;
            for (int j = 0; j < 4; j++) { int p = tex[Math.clamp(w + (j >> 1), 0, th - 1) * tw + Math.clamp(u + (j & 1), 0, tw - 1)]; float f = ((j & 1) == 0 ? 1 - fu : fu) * ((j >> 1) == 0 ? 1 - fv : fv); A += f * (p >>> 24); R += f * (p >> 16 & 255); G += f * (p >> 8 & 255); B += f * (p & 255); }
            blend(y * W + x, A / 255 * (colour >>> 24) / 255, R * (colour >> 16 & 255) / 255, G * (colour >> 8 & 255) / 255, B * (colour & 255) / 255);
        }
    }
    private void blend(int i, float a, float r, float g, float b) { int o = px[i]; px[i] = (int) (r * a + (o >> 16 & 255) * (1 - a) + .5f) << 16 | (int) (g * a + (o >> 8 & 255) * (1 - a) + .5f) << 8 | (int) (b * a + (o & 255) * (1 - a) + .5f); }

    @Override public void text(GuiGraphics g, String s, float x, float y, Ui.Type t, int colour) {
        Matrix4f m = g.pose().last().pose();
        Vector3f a = m.transformPosition(x, y + 7 - t.cap, 0, new Vector3f()), b = m.transformPosition(x + width(s, t) - 1, y + 7, 0, new Vector3f());
        UiBox c = clip();
        if (Math.min(a.x, b.x) < -.6f || Math.max(a.x, b.x) > gw + .6f || clips.isEmpty() && (Math.min(a.y, b.y) < -.6f || Math.max(a.y, b.y) > gh + .6f) || !clips.isEmpty() && (a.x < c.x() - .6f || b.x > c.right() + .6f)) stray.add(s);
        if (!paint) return;
        Graphics2D d = out.createGraphics();
        d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); d.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        d.clipRect(c.x() * scale, c.y() * scale, c.w() * scale, c.h() * scale);
        d.transform(new AffineTransform(m.m00() * scale, m.m01() * scale, m.m10() * scale, m.m11() * scale, m.m30() * scale, m.m31() * scale));
        d.setColor(new java.awt.Color(colour, true)); d.setFont(fonts[t.ordinal()]); d.drawString(s, x, y + 7); d.dispose();
    }
}
