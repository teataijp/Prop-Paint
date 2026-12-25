package com.paintedprophunt.remains;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiFunction;

/** One bouncing box for one body. The server's estimate of where it ends, and the picture itself where Ragdollified cannot be used. Blocks and ticks. */
public final class Tumble {
    static final double HALF = .28;
    /** (box, wanted movement) to possible movement. */
    private final BiFunction<AABB, Vec3, Vec3> world;
    public Vec3 pos, before, vel;
    /** Degrees away from upright. */
    public float tilt, tiltBefore;
    public boolean still;
    private int calm, age;

    public Tumble(Vec3 pos, Vec3 blocksPerSecond, BiFunction<AABB, Vec3, Vec3> world) { this.pos = before = pos; vel = blocksPerSecond.scale(.05); this.world = world; }

    public void tick() {
        before = pos; tiltBefore = tilt;
        if (still) return;
        vel = vel.add(0, -.0375, 0).scale(.99);
        Vec3 can = world.apply(new AABB(pos.x - HALF, pos.y - HALF, pos.z - HALF, pos.x + HALF, pos.y + HALF, pos.z + HALF), vel);
        boolean wallX = Math.abs(can.x - vel.x) > 1e-6, wallZ = Math.abs(can.z - vel.z) > 1e-6, floor = can.y - vel.y > 1e-6, roof = vel.y - can.y > 1e-6;
        pos = pos.add(can);
        double y = floor ? vel.y < -.16 ? -vel.y * .35 : 0 : roof ? -vel.y * .2 : vel.y, drag = floor ? .72 : 1;
        vel = new Vec3(vel.x * (wallX ? -.35 : 1) * drag, y, vel.z * (wallZ ? -.35 : 1) * drag);
        if (!floor) tilt += (float) Math.min(24, 5 + vel.length() * 22);
        else { float flat = Math.round((tilt - 90) / 180) * 180 + 90; tilt += (flat - tilt) * .4f; }
        calm = floor && vel.lengthSqr() < 1e-4 ? calm + 1 : 0;
        still = calm > 12 || ++age > 600;
    }

    /** Runs to the end, or to the lowest height that matters. */
    public Vec3 settle(double lowest) {
        while (!still && pos.y > lowest) tick();
        return pos;
    }
}
