package com.paintedprophunt.remains.client;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.core.paint.Canvas;
import com.paintedprophunt.core.paint.Painting;
import com.paintedprophunt.remains.RemainsNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;
import java.util.Random;

/** The painted shape flies apart: flakes cut out of its real surfaces, with the picture that was on them. At most FLAKES + CRUMBS particles. */
final class Burst {
    private Burst() {}
    private static final int FLAKES = 64, CRUMBS = 60, WHITE = 0xFFFBFAF6;
    /** Paint pixels along a flake; every second one is shown. */
    private static final int PATCH = 8, GRID = 4;
    static final String SOUNDS = PaintedPropHunt.MODID + "_remains";

    static void sound(ClientLevel l, String name, Vec3 at, float volume, float pitch) {
        l.playLocalSound(at.x, at.y, at.z, SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(SOUNDS, name)), SoundSource.PLAYERS, volume, pitch, false);
    }

    /** Must run before the client learns that the hider has no disguise any more: the pose on the screen is still the last one. */
    static void go(RemainsNet.Fall f) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !level.dimension().location().equals(f.body().level())) return;
        Random r = new Random();
        Vec3 middle = f.origin().add(0, f.height() / 2, 0);
        sound(level, "burst", middle, 3, .94f + r.nextFloat() * .12f);
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(middle) > 96 * 96) return;
        double many = switch (mc.options.particles().get()) { case ALL -> 1; case DECREASED -> .6; case MINIMAL -> .3; };

        Painting art = ClientServices.paints.get(f.body().player(), f.form().formKey());
        BodyView v = ClientState.body(f.body().player());
        Entity e = v == null || v.entityId() < 0 ? null : level.getEntity(v.entityId());
        FormMesh mesh = e != null && v.alive() && v.appearance().equals(f.form()) ? ClientServices.forms.posed(e, v, 1) : FormMesh.EMPTY;
        boolean world = !mesh.surfaces.isEmpty();
        if (!world) mesh = ClientServices.forms.mesh(f.form(), f.body().player());
        List<FormMesh.Surface> faces = mesh.surfaces;
        TextureAtlasSprite white = ((TextureAtlas) mc.getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES)).getSprite(ResourceLocation.fromNamespaceAndPath(SOUNDS, "chip"));
        double[] area = new double[faces.size()]; double total = 0;
        for (int i = 0; i < area.length; i++) { FormMesh.Surface s = faces.get(i); area[i] = total += s.a().distance(s.d()) * s.a().distance(s.b()); }
        if (!(total > 1e-6)) return;

        // Small shapes give fewer flakes, never fewer than a handful.
        int flakes = (int) (many * Math.clamp(total * 14, 14, FLAKES)), crumbs = (int) (many * Math.clamp(total * 16, 20, CRUMBS));
        double turn = Math.toRadians(-f.turn()), sin = Math.sin(turn), cos = Math.cos(turn);
        for (int k = 0; k < flakes + crumbs; k++) {
            boolean crumb = k >= flakes;
            int n = crumb ? 1 : GRID, patch = crumb ? 1 : PATCH;
            for (int attempt = 0; attempt < 6; attempt++) {
                double pick = r.nextDouble() * total; int i = 0;
                while (i < area.length - 1 && area[i] < pick) i++;
                FormMesh.Surface s = faces.get(i);
                Canvas c = art == null ? null : art.get(s.id());
                if (c != null && (c.w != s.w() || c.h != s.h())) c = null;
                int pw = Math.min(patch, s.w()), ph = Math.min(patch, s.h()), x0 = r.nextInt(s.w() - pw + 1), y0 = r.nextInt(s.h() - ph + 1);
                int[] px = new int[n * n]; int solid = 0;
                for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
                    int sx = x0 + x * patch / n, sy = y0 + y * patch / n;
                    if (sx >= s.w() || sy >= s.h() || !s.opaque(sx, sy)) continue;
                    int col = c == null ? 0 : c.get(sx, sy);
                    if (col == 0 && world) col = 0xFF000000 | ClientServices.forms.colour(e, v, s, sx, sy);
                    if (col == 0 || col == -1) col = s.base() == null ? WHITE : 0xFF000000 | s.base()[sy * s.w() + sx];
                    px[y * n + x] = col; solid++;
                }
                if (solid == 0) continue;
                Vector3f a = s.a(), ab = new Vector3f(s.b()).sub(a), ad = new Vector3f(s.d()).sub(a);
                float gu = (x0 + pw / 2f) / s.w(), gv = (y0 + ph / 2f) / s.h();
                Vec3 at = new Vec3(a.x + ad.x * gu + ab.x * gv, a.y + ad.y * gu + ab.y * gv, a.z + ad.z * gu + ab.z * gv), normal = new Vec3(s.normal());
                if (!world) { at = turned(at, sin, cos).add(f.origin()); normal = turned(normal, sin, cos); }
                float size = crumb ? .035f + r.nextFloat() * .03f : ad.length() / s.w() * patch * (.9f + r.nextFloat() * .5f);
                Vec3 out = at.subtract(middle), away = out.lengthSqr() < 1e-6 ? normal : out.normalize();
                double force = (crumb ? .2 : .13) + r.nextDouble() * .14;
                Vec3 vel = away.scale(force * .7).add(normal.scale(force * .5)).add(f.dir().scale(.04 + r.nextDouble() * .16)).add(r.nextGaussian() * .03, .08 + r.nextDouble() * .14, r.nextGaussian() * .03);
                mc.particleEngine.add(new Chip(level, at.add(normal.scale(.02)), vel, white, n, px, size, 34 + r.nextInt(38)));
                break;
            }
        }
    }
    private static Vec3 turned(Vec3 p, double sin, double cos) { return new Vec3(p.x * cos + p.z * sin, p.y, p.z * cos - p.x * sin); }
}
