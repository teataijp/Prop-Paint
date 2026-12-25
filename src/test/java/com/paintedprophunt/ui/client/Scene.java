package com.paintedprophunt.ui.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.core.paint.Painting;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipFile;

/** Stand-ins for the parts of the game that need a graphics card: a block room behind the interface and simple painted forms. */
final class Scene {
    private static final Map<String, BufferedImage> TEX = new HashMap<>();
    static BufferedImage tex(String n) {
        return TEX.computeIfAbsent(n, k -> {
            for (String e : System.getProperty("java.class.path").split(":")) if (e.endsWith("mc-dev.jar")) try (ZipFile z = new ZipFile(e); var in = z.getInputStream(z.getEntry("assets/minecraft/textures/block/" + k + ".png"))) { BufferedImage i = Headless.argb(ImageIO.read(in)); return i.getSubimage(0, 0, 16, 16); } catch (java.io.IOException x) { throw new RuntimeException(x); }
            throw new IllegalStateException("mc-dev.jar is not on the class path");
        });
    }
    private static String[] block(int x, int y, int z) {
        if (y < 0) return new String[]{"spruce_planks"};
        if (y > 3) return new String[]{"oak_planks"};
        if (z > 7) return x == 1 && y < 2 || x == -4 && y < 3 ? new String[]{"bookshelf", "oak_planks"} : new String[]{y == 0 ? "stone_bricks" : "calcite"};
        if (x < -6 || x > 6) return new String[]{"bricks"};
        if (z == 7 && y == 0 && x >= -3 && x <= -1) return new String[]{x == -2 ? "furnace_front" : "smooth_stone", "furnace_top"};
        if (z == 7 && y == 0 && x == 3) return new String[]{"barrel_side", "barrel_top"};
        if (z == 6 && y == 0 && x == 3) return new String[]{"barrel_side", "barrel_top"};
        if (z == 5 && y == 0 && x == -5) return new String[]{"*white", "*white"};
        if (z == 7 && y == 1 && x == 3) return new String[]{"red_wool"};
        return null;
    }
    static BufferedImage room(int w, int h) {
        BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); double f = Math.tan(Math.toRadians(35));
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
            double[] d = {(2.0 * (i + .5) / w - 1) * f * w / h, (1 - 2.0 * (j + .5) / h) * f - .12, 1}, p = {.5, 1.7, -1.5}; int[] c = new int[3], s = new int[3]; double[] t = new double[3], dt = new double[3];
            for (int a = 0; a < 3; a++) { c[a] = (int) Math.floor(p[a]); s[a] = d[a] > 0 ? 1 : -1; dt[a] = Math.abs(1 / d[a]); t[a] = (d[a] > 0 ? c[a] + 1 - p[a] : p[a] - c[a]) * dt[a]; }
            int a = 2; double at = 0; String[] b = null;
            for (int n = 0; n < 60 && b == null; n++) { a = t[0] < t[1] ? t[0] < t[2] ? 0 : 2 : t[1] < t[2] ? 1 : 2; at = t[a]; t[a] += dt[a]; c[a] += s[a]; b = block(c[0], c[1], c[2]); }
            double x = p[0] + d[0] * at, y = p[1] + d[1] * at, z = p[2] + d[2] * at, u = a == 0 ? z : x, v = a == 1 ? z : -y; u -= Math.floor(u); v -= Math.floor(v);
            String n = b == null ? "calcite" : b[a == 1 && b.length > 1 ? 1 : 0]; int q = n.startsWith("*") ? 0xFFF4F2EE : tex(n).getRGB((int) (u * 16), (int) (v * 16));
            double l = (a == 1 ? s[1] < 0 ? 1 : .55 : a == 0 ? .72 : .86) * Math.max(.35, 1.12 - at * .055);
            o.setRGB(i, j, (int) Math.min(255, (q >> 16 & 255) * l) << 16 | (int) Math.min(255, (q >> 8 & 255) * l) << 8 | (int) Math.min(255, (q & 255) * l));
        }
        return o;
    }

    /** Boxes by the first letter of the player's id: painted on some faces, white on the others. */
    static final class Forms implements ClientServices.Forms {
        final Headless screen; final Map<UUID, Integer> kinds = new HashMap<>();
        Forms(Headless h) { screen = h; }
        private static final float[][][] SHAPES = {{{-.5f, 0, -.5f, .5f, 1, .5f}}, {{-.5f, 0, -.5f, .5f, .5f, .5f}}, {{-.5f, 0, -.09f, .5f, 2, .09f}}, {{-.5f, 0, -.5f, .5f, .5f, .5f}, {-.5f, .5f, -.5f, .5f, 1, 0}}, {{-.19f, 0, -.06f, .19f, .25f, .06f}}, {{-.25f, .37f, -.125f, .25f, .75f, .125f}, {-.25f, .75f, -.25f, .25f, 1, .25f}, {-.13f, 0, -.12f, .13f, .37f, .12f}}};
        private static final String[][] SKINS = {{"furnace_front", null}, {"stone_bricks", "stone_bricks"}, {"oak_planks", null}, {"bricks", null}, {"stone", "stone"}, {"light_blue_wool", null}, {"bookshelf", null}, {"barrel_side", "barrel_side"}};
        private int kind(UUID u) { return kinds.getOrDefault(u, 0); }
        @Override public FormMesh mesh(Appearance a, UUID u) {
            List<FormMesh.Surface> l = new ArrayList<>(); int id = 0;
            for (float[] b : SHAPES[kind(u) % SHAPES.length]) for (float[][] f : faces(b)) l.add(new FormMesh.Surface(id++, "", 64, 64, v(f[0]), v(f[1]), v(f[2]), v(f[3]), new Vector3f(0, 1, 0), false, null, null));
            return new FormMesh(l);
        }
        private static Vector3f v(float[] f) { return new Vector3f(f[0], f[1], f[2]); }
        /** Front (+z) first, then left, right, back, top, bottom; corners as in FormMesh. */
        private static float[][][] faces(float[] b) {
            float x0 = b[0], y0 = b[1], z0 = b[2], x1 = b[3], y1 = b[4], z1 = b[5];
            return new float[][][]{{{x0, y1, z1}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}}, {{x0, y1, z0}, {x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}}, {{x1, y1, z1}, {x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}}, {{x1, y1, z0}, {x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}}, {{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}}, {{x0, y0, z1}, {x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}}};
        }
        @Override public void draw(Object key, Appearance a, UUID u, Painting painting, PoseStack pose, MultiBufferSource buffers, int light, float yaw, float age) {
            if (!screen.paint) return;
            pose.pushPose(); pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-yaw)); Matrix4f m = pose.last().pose(); int k = kind(u); String[] skin = SKINS[k % SKINS.length];
            record Face(float[] v, float z, String tex, float light) {} List<Face> l = new ArrayList<>(); float[] shade = {.92f, .75f, .8f, .7f, 1, .6f};
            for (float[] b : SHAPES[k % SHAPES.length]) { int i = 0; for (float[][] f : faces(b)) {
                float[] v = new float[16]; float z = 0; float[][] uv = {{0, 0}, {0, 16}, {16, 16}, {16, 0}};
                for (int c = 0; c < 4; c++) { Vector3f p = m.transformPosition(v(f[c])); v[c * 4] = p.x * screen.scale; v[c * 4 + 1] = p.y * screen.scale; v[c * 4 + 2] = uv[c][0]; v[c * 4 + 3] = uv[c][1]; z += p.z; }
                float area = (v[4] - v[0]) * (v[9] - v[1]) - (v[5] - v[1]) * (v[8] - v[0]);
                if (area < 0) l.add(new Face(v, z, i == 0 ? skin[0] : i == 1 ? skin[1] : null, shade[i]));
                i++; } }
            l.sort((x, y) -> Float.compare(x.z, y.z)); BufferedImage white = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB); for (int i = 0; i < 256; i++) white.setRGB(i % 16, i / 16, 0xFFFFFFFF);
            for (Face f : l) { int s = (int) (255 * f.light); BufferedImage t = f.tex == null ? white : Headless.argb(tex(f.tex)); screen.quad(t, f.v, 0xFF000000 | s << 16 | s << 8 | s); }
            pose.popPose();
        }
    }
}
