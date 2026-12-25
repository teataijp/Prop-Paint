package com.paintedprophunt.render.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.core.IdentMode;
import com.paintedprophunt.core.Role;
import com.paintedprophunt.render.mixin.EntityRenderDispatcherAccessor;
import com.paintedprophunt.render.mixin.EntityRendererAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Decides how each participant's body reaches the screen, in place of vanilla's player renderer. Everything that could tell a seeker where
 * a hider is (name, armour, held item, cape, shadow, fire, glow, hitbox) is absent because the vanilla renderer never runs for them.
 */
public final class Bodies {
    private Bodies() {}
    private enum Look { VANILLA, HIDDEN, PAINTED }

    private static Look look(Entity e, BodyView v) {
        if (v == null || !ClientState.open || !Services.maps.isGameLevel(e.level())) return Look.VANILLA;
        if (v.alive() && v.role() != Role.SPECTATOR) return Look.PAINTED;
        if (ClientState.phase.inMatch()) return Look.HIDDEN; // eliminated players and spectators
        boolean trying = ClientState.practice && e == Minecraft.getInstance().player || v.appearance().kind() == Appearance.Kind.BLOCK || v.appearance().kind() == Appearance.Kind.ENTITY;
        return trying ? Look.PAINTED : Look.VANILLA;
    }

    public static boolean participant(Entity e) { return ClientState.open && !ClientState.bodies.isEmpty() && look(e, BodyView.of(e)) != Look.VANILLA; }

    /** Null: vanilla decides. A disguise is visible as far as the block it imitates, whatever the size of the player's box. */
    public static Boolean visible(Entity e, Frustum frustum, double camX, double camY, double camZ) {
        if (!ClientState.open) return null;
        BodyView v = BodyView.of(e);
        return switch (look(e, v)) {
            case VANILLA -> null;
            case HIDDEN -> false;
            case PAINTED -> {
                if (e.distanceToSqr(camX, camY, camZ) > 256 * 256) yield false;
                Shape s = FormsImpl.INSTANCE.form(v.appearance(), v.id()).shape; double r = s.radius * 1.45 + .8;
                Vec3 p = v.lock().isPresent() && v.appearance().kind() == Appearance.Kind.BLOCK ? Vec3.atBottomCenterOf(v.lock().get().cell()) : e.position();
                yield frustum.isVisible(new AABB(p.x - r, p.y + s.minY - .5, p.z - r, p.x + r, p.y + s.maxY + .5, p.z + r));
            }
        };
    }

    /** True when the body has been dealt with and vanilla must not draw it. x, y, z: interpolated position relative to the camera. */
    public static boolean render(Entity e, double x, double y, double z, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!ClientState.open) return false;
        BodyView v = BodyView.of(e); Look look = look(e, v);
        if (look == Look.VANILLA) return false;
        Minecraft mc = Minecraft.getInstance(); FormsImpl forms = FormsImpl.INSTANCE;
        if (look == Look.HIDDEN || forms.suppressed(v.id()) || e == mc.player && ClientServices.cameras.firstPerson() && !ClientServices.editor.isOpen()) return true;
        Vec3 cam = new Vec3(net.minecraft.util.Mth.lerp(partial, e.xOld, e.getX()) - x, net.minecraft.util.Mth.lerp(partial, e.yOld, e.getY()) - y, net.minecraft.util.Mth.lerp(partial, e.zOld, e.getZ()) - z);
        boolean amHider = hiding();
        if (buffers instanceof OutlineBufferSource o) {
            // Teammates shine through walls when the host allows outlines at all; a seeker's outline ends where cover begins.
            if (v.livingSeeker()) buffers = Glow.around(mc.renderBuffers().bufferSource(), amHider ? Glow.FOE : Glow.FRIEND);
            else o.setColor(Glow.FRIEND >> 16 & 255, Glow.FRIEND >> 8 & 255, Glow.FRIEND & 255, 255);
        }
        forms.drawBody(e, v, partial, pose, cam, buffers, light);
        if (v.livingSeeker()) {
            shadow(mc, e, x, y, z, partial, pose, buffers, .8f, .75f);
            return true;
        }
        // A real cow has a round shadow. Its copy without one would stand out, so it gets exactly the shadow of the mob and never that of a player.
        if (v.appearance().kind() == Appearance.Kind.ENTITY && forms.body(e, v, partial, false).dummy instanceof Entity mob
                && mc.getEntityRenderDispatcher().getRenderer(mob) instanceof EntityRendererAccessor r) shadow(mc, e, x, y, z, partial, pose, buffers, r.pph$shadowStrength(), Math.min(32, r.pph$shadowRadius(mob)));
        if (amHider && e != mc.player && v.livingHider()) name(mc, forms, e, v, partial, pose, cam, buffers, x, y, z);
        return true;
    }

    private static void shadow(Minecraft mc, Entity e, double x, double y, double z, float partial, PoseStack pose, MultiBufferSource buffers, float strength, float radius) {
        float s = (float) (1 - (x * x + y * y + z * z) / 256) * strength;
        if (s <= 0 || radius <= 0 || mc.level == null || !mc.options.entityShadows().get()) return;
        pose.pushPose(); pose.translate(x, y, z); EntityRenderDispatcherAccessor.pph$shadow(pose, buffers, e, s, partial, mc.level, radius); pose.popPose();
    }

    /** Only a living hider is ever told who is who. */
    private static boolean hiding() { BodyView me = ClientState.me(); return me != null && me.livingHider() && ClientState.phase.playing(); }

    /** Who gets a glow outline: seekers for everybody who is playing, hiders only for fellow hiders and only when the host turned it on. Never a hider for a seeker. */
    public static boolean glows(Entity e) {
        BodyView me = ClientState.me(), v = BodyView.of(e);
        if (v == null || me == null || !me.alive() || e == Minecraft.getInstance().player || !ClientState.phase.playing()) return false;
        if (v.livingSeeker()) return me.role() != Role.SPECTATOR;
        return v.livingHider() && me.livingHider() && ClientState.settings.ident() == IdentMode.OUTLINE;
    }

    private static void name(Minecraft mc, FormsImpl forms, Entity e, BodyView v, float partial, PoseStack pose, Vec3 cam, MultiBufferSource buffers, double x, double y, double z) {
        IdentMode mode = ClientState.settings.ident();
        if (mode != IdentMode.NAMES && mode != IdentMode.LOOK) return;
        if (mode == IdentMode.LOOK && !lookedAt(mc, forms, e, v, partial, cam)) return;
        FormsImpl.Body b = forms.body(e, v, partial, false);
        pose.pushPose();
        pose.translate(b.x - cam.x, b.y - cam.y + b.form.shape.maxY + .35, b.z - cam.z); pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation()); pose.scale(.025f, -.025f, .025f);
        Font font = mc.font; float w = -font.width(v.name()) / 2f; var m = pose.last().pose();
        font.drawInBatch(v.name(), w, 0, 0x60FFFFFF, false, m, buffers, mode == IdentMode.NAMES ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL, 0x50302418, Form.FULL_LIGHT);
        font.drawInBatch(v.name(), w, 0, 0xFFFFF4DC, false, m, buffers, Font.DisplayMode.NORMAL, 0, Form.FULL_LIGHT);
        pose.popPose();
    }

    private static boolean lookedAt(Minecraft mc, FormsImpl forms, Entity e, BodyView v, float partial, Vec3 cam) {
        var c = mc.gameRenderer.getMainCamera().getLookVector(); Vec3 dir = new Vec3(c.x, c.y, c.z);
        if (e.position().subtract(cam).dot(dir) < 0) return false;
        FormMesh.Hit h = forms.posed(e, v, partial).trace(cam, dir, 48);
        if (h == null || mc.player == null) return false;
        HitResult wall = e.level().clip(new ClipContext(cam, cam.add(dir.scale(h.distance())), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (Services.maps.solidHit(e.level(), cam, cam.add(dir.scale(h.distance() - .02))) != null) return false;
        return wall.getType() == HitResult.Type.MISS || wall.getLocation().distanceTo(cam) > h.distance() - .02;
    }
}
