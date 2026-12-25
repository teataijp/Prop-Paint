package com.paintedprophunt.dev.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The free film camera of a tour client: a fixed viewpoint, one that follows an entity, or somebody's eyes. */
public final class Film {
    public record Shot(Vec3 eye, float yaw, float pitch) {}
    private interface Source { Shot at(float partial); }
    private static Source source;
    private static int inside = -1;
    private Film() {}

    public static boolean on() { return source != null; }
    static void off() { source = null; inside = -1; }
    /** This entity must not be drawn, because the camera is in its head. */
    static boolean hides(int entity) { return entity == inside; }

    static Shot aim(Vec3 eye, Vec3 target) {
        Vec3 v = target.subtract(eye);
        return new Shot(eye, (float) Math.toDegrees(Mth.atan2(-v.x, v.z)), (float) -Math.toDegrees(Mth.atan2(v.y, Math.hypot(v.x, v.z))));
    }

    static void fixed(Vec3 eye, Vec3 target) { inside = -1; Shot s = aim(eye, target); source = p -> s; }

    /** side: degrees around the entity's body, 0 = in front of it. */
    static void track(int entity, double dist, double height, double side) {
        inside = -1;
        source = p -> {
            var mc = Minecraft.getInstance(); Entity t = mc.level == null ? null : mc.level.getEntity(entity);
            if (t == null) return null;
            Vec3 at = t.getPosition(p).add(0, t.getBbHeight() * .55, 0);
            double yaw = Math.toRadians(t.getYRot() + side);
            Vec3 eye = at.add(-Math.sin(yaw) * dist, height, Math.cos(yaw) * dist);
            var hit = mc.level.clip(new ClipContext(at, eye, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, t));
            if (hit.getType() != HitResult.Type.MISS) eye = hit.getLocation().add(at.subtract(eye).normalize().scale(.35)); // never from inside a wall
            return aim(eye, at);
        };
    }

    /** Looks out of another entity's eyes, as this client knows them. */
    static void eyes(int entity) {
        inside = entity;
        source = p -> { var l = Minecraft.getInstance().level; Entity t = l == null ? null : l.getEntity(entity); return t == null ? null : new Shot(t.getEyePosition(p), t.getViewYRot(p), t.getViewXRot(p)); };
    }

    public static Shot now(float partial) { return source == null ? null : source.at(partial); }
}
