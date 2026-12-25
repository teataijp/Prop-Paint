package com.paintedprophunt.remains.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A flake of paint with a piece of the real picture on it: a small turning square of n by n colours, seen from both sides. */
final class Chip extends Particle {
    private static final Quaternionf FLAT = new Quaternionf().rotationX((float) Math.PI / 2);
    private final TextureAtlasSprite white;
    private final int n;
    /** 0xFFRRGGBB, 0 where the shape has a hole. */
    private final int[] px;
    private final float size, spin;
    private final Vector3f axis;
    private final Quaternionf rot, old = new Quaternionf(), q = new Quaternionf();
    private final Vector3f u = new Vector3f(), v = new Vector3f();

    Chip(ClientLevel level, Vec3 at, Vec3 velocity, TextureAtlasSprite white, int n, int[] px, float size, int life) {
        super(level, at.x, at.y, at.z);
        this.white = white; this.n = n; this.px = px; this.size = size;
        xd = velocity.x; yd = velocity.y; zd = velocity.z;
        gravity = .72f; friction = .95f; lifetime = life;
        axis = new Vector3f(random.nextFloat() - .5f, random.nextFloat() - .5f, random.nextFloat() - .5f + 1e-3f).normalize();
        spin = .25f + random.nextFloat() * .5f;
        rot = new Quaternionf().rotationXYZ(random.nextFloat() * 6, random.nextFloat() * 6, random.nextFloat() * 6); old.set(rot);
        setSize(.06f, .02f); setPos(at.x, at.y, at.z);
    }

    @Override public void tick() {
        old.set(rot);
        super.tick();
        if (onGround) rot.slerp(FLAT, .35f); else rot.premul(q.rotationAxis(spin, axis)).normalize();
    }

    @Override public void render(VertexConsumer out, Camera camera, float partial) {
        Vec3 c = camera.getPosition();
        float s = size * Mth.clamp((lifetime - age - partial) / 8, 0, 1) / n;
        if (s <= 0) return;
        old.slerp(rot, partial, q);
        q.transform(u.set(s, 0, 0)); q.transform(v.set(0, -s, 0));
        float x = (float) (Mth.lerp(partial, xo, this.x) - c.x) - (u.x + v.x) * n / 2, y = (float) (Mth.lerp(partial, yo, this.y) - c.y) + .012f - (u.y + v.y) * n / 2, z = (float) (Mth.lerp(partial, zo, this.z) - c.z) - (u.z + v.z) * n / 2;
        int light = getLightColor(partial);
        float tu = white.getU(.5f), tv = white.getV(.5f);
        for (int j = 0; j < n; j++) for (int i = 0; i < n; ) {
            int col = px[j * n + i], e = i + 1;
            while (e < n && px[j * n + e] == col) e++;
            if (col != 0) {
                float ax = x + u.x * i + v.x * j, ay = y + u.y * i + v.y * j, az = z + u.z * i + v.z * j, w = e - i;
                corner(out, ax, ay, az, col, light, tu, tv); corner(out, ax + v.x, ay + v.y, az + v.z, col, light, tu, tv);
                corner(out, ax + v.x + u.x * w, ay + v.y + u.y * w, az + v.z + u.z * w, col, light, tu, tv); corner(out, ax + u.x * w, ay + u.y * w, az + u.z * w, col, light, tu, tv);
                corner(out, ax, ay, az, col, light, tu, tv); corner(out, ax + u.x * w, ay + u.y * w, az + u.z * w, col, light, tu, tv);
                corner(out, ax + v.x + u.x * w, ay + v.y + u.y * w, az + v.z + u.z * w, col, light, tu, tv); corner(out, ax + v.x, ay + v.y, az + v.z, col, light, tu, tv);
            }
            i = e;
        }
    }
    private static void corner(VertexConsumer o, float x, float y, float z, int c, int light, float u, float v) { o.addVertex(x, y, z).setUv(u, v).setColor(c).setLight(light); }

    @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_OPAQUE; }
}
