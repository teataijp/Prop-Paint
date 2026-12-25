package com.paintedprophunt.remains;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** How a body lies: torso centre in the world, and for torso, head, left leg, right leg, left arm, right arm the offset from it and the rotation (x y z, x y z w). */
public record Rest(Vec3 torso, float[] parts) {
    public static final int PARTS = 6, STRIDE = 7;
    /** Offsets of the limbs' centres from the torso's centre, standing, facing north like the physics bodies do. */
    private static final float[][] STANDING = {{0, 0, 0}, {0, .625f, 0}, {-.119f, -.75f, 0}, {.119f, -.75f, 0}, {-.3125f, 0, 0}, {.3125f, 0, 0}};

    public Rest { if (parts.length != PARTS * STRIDE) throw new IllegalArgumentException("body parts"); }

    /** Flat on the back, head pointing along (x, z). For bodies no client has told the server about. */
    public static Rest lying(Vec3 torso, double x, double z) {
        Quaternionf q = new Quaternionf().rotateY((float) Math.atan2(x, z)).rotateX((float) Math.PI / 2);
        float[] p = new float[PARTS * STRIDE];
        for (int i = 0; i < PARTS; i++) {
            Vector3f o = q.transform(new Vector3f(STANDING[i]));
            float[] v = {o.x, o.y, o.z, q.x, q.y, q.z, q.w};
            System.arraycopy(v, 0, p, i * STRIDE, STRIDE);
        }
        return new Rest(torso, p);
    }

    public boolean sound() {
        if (!Double.isFinite(torso.x) || !Double.isFinite(torso.y) || !Double.isFinite(torso.z)) return false;
        for (int i = 0; i < PARTS; i++) {
            int a = i * STRIDE; float d = 0, q = 0;
            for (int k = 0; k < 3; k++) d += parts[a + k] * parts[a + k];
            for (int k = 3; k < 7; k++) q += parts[a + k] * parts[a + k];
            // written so that NaN fails
            if (!(d <= (i == 0 ? .01 : 1.7 * 1.7)) || !(q > .8 && q < 1.2)) return false;
        }
        return true;
    }

    void write(FriendlyByteBuf b) { b.writeDouble(torso.x); b.writeDouble(torso.y); b.writeDouble(torso.z); for (float f : parts) b.writeFloat(f); }
    static Rest read(FriendlyByteBuf b) {
        Vec3 t = new Vec3(b.readDouble(), b.readDouble(), b.readDouble());
        float[] p = new float[PARTS * STRIDE];
        for (int i = 0; i < p.length; i++) p[i] = b.readFloat();
        return new Rest(t, p);
    }
}
