package com.paintedprophunt.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.FormService;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.camera.ViewMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.Function;
import java.util.function.Predicate;

/**
 * What the crosshair means. The camera ray finds the point under the crosshair (things between the camera and the own body do not count); the
 * interaction is then traced again from the player's real eyes to that point. Reach is always measured from the eyes, so zoom never adds any.
 * The server has the last word: send positions, never victims.
 */
public final class Aim {
    private Aim() {}
    public record Ray(Vec3 origin, Vec3 dir) { public Vec3 at(double t) { return origin.add(dir.scale(t)); } }
    /** At most one of block, entity, body is set. point is the impact, distance is from the eyes. */
    public record Target(Vec3 point, double distance, BlockHitResult block, Entity entity, FormService.Hit body) {
        boolean empty() { return block == null && entity == null && body == null; }
        boolean same(Target o) {
            return block != null ? o.block != null && block.getBlockPos().equals(o.block.getBlockPos())
                    : entity != null ? entity == o.entity : o.body != null && body != null && body.view().id().equals(o.body.view().id());
        }
    }

    /** The gameplay camera of this moment. Installed by the camera module; the default is vanilla's first person view. */
    public static volatile Function<Float, Ray> source = partial -> {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null ? new Ray(Vec3.ZERO, new Vec3(0, 0, 1)) : new Ray(p.getEyePosition(partial), p.getViewVector(partial));
    };

    public static Ray cameraRay(float partial) { return source.apply(partial); }

    /** Point under the crosshair at most reach from the eyes: the first obstacle, or thin air at the end of the reach. */
    public static Vec3 point(double reach, float partial, ClipContext.Block shape) {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null ? Vec3.ZERO : crosshair(p, reach, partial, shape).point;
    }

    /** What the crosshair covers inside the reach ball; a target of thin air has neither block nor entity nor body. */
    private static Target crosshair(LocalPlayer p, double reach, float partial, ClipContext.Block shape) {
        Vec3 eye = p.getEyePosition(partial);
        Ray r = cameraRay(partial);
        Vec3 c = r.origin.subtract(eye);
        double from = Math.max(0, -c.dot(r.dir)), to = ViewMath.exit(c.x, c.y, c.z, r.dir.x, r.dir.y, r.dir.z, reach);
        if (to < 0) return new Target(eye.add(r.at(from).subtract(eye).normalize().scale(reach)), reach, null, null, null);
        Target t = first(p, r.at(Math.min(from, to)), r.at(to), shape);
        return t == null ? new Target(r.at(to), reach, null, null, null) : t;
    }

    /** First thing on the line from the eyes to the crosshair point. Null when nothing is in reach, or when something else hides the aimed thing from the eyes. */
    public static Target target(double reach, float partial, Predicate<BodyView> bodies) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return null;
        Target c = crosshair(p, reach, partial, ClipContext.Block.OUTLINE);
        Vec3 eye = p.getEyePosition(partial), d = c.point.subtract(eye);
        double len = d.length();
        if (c.empty() || len < 1e-4) return null;
        // A little past the point, so rounding does not stop just in front of the surface.
        Target t = first(p, eye, eye.add(d.scale(Math.min(len + 0.03, reach) / len)), ClipContext.Block.OUTLINE);
        if (t == null || !t.same(c)) return null;
        return t.body != null && !bodies.test(t.body.view()) ? null : t;
    }

    /** Block within reach that may be interacted with, or null. */
    public static BlockHitResult block(double reach, float partial) { Target t = target(reach, partial, v -> true); return t == null ? null : t.block; }
    /** Ordinary entity (mob, NPC) within reach, or null. */
    public static Entity entity(double reach, float partial) { Target t = target(reach, partial, v -> true); return t == null ? null : t.entity; }
    /** Participant whose real shape is under the crosshair within reach and visible to the eyes, or null. */
    public static FormService.Hit participant(double reach, float partial, Predicate<BodyView> filter) { Target t = target(reach, partial, filter); return t == null ? null : t.body; }

    /** Direction in which something at muzzle must point to hit what the crosshair shows. Only solid blocks and bodies count. Unit length. */
    public static Vec3 direction(Vec3 muzzle, double range, float partial) {
        Vec3 dir = cameraRay(partial).dir, d = point(range, partial, ClipContext.Block.COLLIDER).subtract(muzzle);
        // Something right in front of, or beside, the muzzle: aiming back at it would turn the shot around.
        return d.dot(dir) < 0.35 ? dir : d.normalize();
    }

    /** Nearest block, ordinary entity, living participant or scenery mesh on a segment, never the local player. Null if the way is free; a mesh is a target without anything in it. */
    public static Target first(LocalPlayer me, Vec3 from, Vec3 to, ClipContext.Block shape) {
        BlockHitResult b = me.level().clip(new ClipContext(from, to, shape, ClipContext.Fluid.NONE, me));
        boolean solid = b.getType() == HitResult.Type.BLOCK;
        Vec3 end = solid ? b.getLocation() : to;
        FormService.Hit h = Services.forms.trace(me.level(), from, end, v -> !v.id().equals(me.getUUID()));
        if (h != null) end = h.point();
        var mesh = Services.maps.solidHit(me.level(), from, end);
        if (mesh != null) end = mesh.point();
        EntityHitResult e = ProjectileUtil.getEntityHitResult(me, from, end, new AABB(from, end).inflate(1), x -> !x.isSpectator() && x.isPickable() && BodyView.of(x) == null && !remains(x), from.distanceToSqr(end));
        if (e != null) return new Target(e.getLocation(), e.getLocation().distanceTo(from), null, e.getEntity(), null);
        if (mesh != null) return new Target(end, end.distanceTo(from), null, null, null);
        if (h != null) return new Target(h.point(), h.point().distanceTo(from), null, null, h);
        return solid ? new Target(end, end.distanceTo(from), b, null, null) : null;
    }

    /** Fallen bodies are scenery: no aim, no copy. */
    private static boolean remains(Entity e) { return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("ragdollified"); }
}
