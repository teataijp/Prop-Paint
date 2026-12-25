package com.paintedprophunt.remains;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Is what a client says about a body's place possible? It can only choose a place the shot could have thrown it to. */
public final class Settle {
    private Settle() {}
    static final double FAR = 36, BACK = 12, SIDE = 14, HIGHER = 8;

    /** bounds: the play area, or null. */
    public static boolean plausible(Rest r, Vec3 start, Vec3 velocity, AABB bounds) {
        if (r == null || !r.sound() || bounds != null && !bounds.inflate(3).contains(r.torso())) return false;
        Vec3 d = r.torso().subtract(start);
        double h = Math.hypot(velocity.x, velocity.z);
        if (d.y > HIGHER || Math.hypot(d.x, d.z) > FAR + Math.max(0, -d.y) || h < 1e-6) return false;
        double along = (d.x * velocity.x + d.z * velocity.z) / h, side = Math.abs(d.x * velocity.z - d.z * velocity.x) / h;
        return along >= -BACK && side <= SIDE;
    }
}
