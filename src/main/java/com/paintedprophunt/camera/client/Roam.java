package com.paintedprophunt.camera.client;

import com.paintedprophunt.camera.Drift;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.FormActions;
import com.paintedprophunt.client.InputContext;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** A living hider looks around while a key is held: the camera flies, the body stays, and neither blocks nor scenery let the camera through. */
final class Roam implements InputContext {
    /** Without an arena (practice in the lobby) the camera stays this near. */
    private static final double LEASH = 24;
    private final Drift drift = new Drift();
    private boolean on, outside;
    float yaw, pitch;

    private static boolean may() { return ClientState.hiding() && !ClientServices.editor.isOpen(); }
    boolean on() { return on && may(); }

    void start(Vec3 at, float yaw, float pitch) { drift.start(at.x, at.y, at.z); outside = false; this.yaw = yaw; this.pitch = Mth.clamp(pitch, -90, 90); }

    /** own: the hider. Its own disguise is as solid as everything else once the camera has left it; a first person view starts inside. */
    Vec3 step(WorldSolids solids, UUID own, AABB bounds, Vec3 home, double r, double dt) {
        solids.own = null;
        if (!outside) { outside = !drift.buried(solids); if (!outside) solids.own = own; }
        Vec3 f = Vec3.directionFromRotation(pitch, yaw), side = Vec3.directionFromRotation(0, yaw + 90);
        double ahead = held(Action.FORWARD, Action.BACK), right = held(Action.RIGHT, Action.LEFT), up = held(Action.JUMP, Action.SHIFT);
        Vec3 w = f.scale(ahead).add(side.scale(right)).add(0, up, 0);
        if (w.lengthSqr() > 1) w = w.normalize();
        if (!drift.step(solids, w.x, w.y, w.z, r, dt)) start(home, yaw, pitch);
        double[] p = drift.at;
        AABB b = bounds != null ? bounds : new AABB(home, home).inflate(LEASH);
        p[0] = Mth.clamp(p[0], b.minX, b.maxX); p[1] = Mth.clamp(p[1], b.minY, b.maxY); p[2] = Mth.clamp(p[2], b.minZ, b.maxZ);
        return new Vec3(p[0], p[1], p[2]);
    }
    private static int held(Action plus, Action minus) { return (Controls.ROUTER.isHeld(plus) ? 1 : 0) - (Controls.ROUTER.isHeld(minus) ? 1 : 0); }

    @Override public int priority() { return 750; }
    @Override public boolean active() { return may(); }
    @Override public boolean blocksMovement() { return on; }
    @Override public boolean press(Action a) {
        if (a == Action.FREE_CAMERA) {
            if (FormActions.locking) return false;
            // Whatever was held for the body, such as sliding in a picture, ends here.
            Controls.ROUTER.releaseAll();
            return on = true;
        }
        if (!on) return false;
        return switch (a) { case ATTACK, USE, SHIFT, FORWARD, BACK, LEFT, RIGHT, JUMP, REVERT, TURN_LEFT, TURN_RIGHT, WATCH, SCROLL_IN, SCROLL_OUT -> true; default -> false; };
    }
    @Override public void release(Action a, int ticks) { if (a == Action.FREE_CAMERA) on = false; }
}
