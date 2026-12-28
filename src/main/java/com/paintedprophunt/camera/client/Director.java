package com.paintedprophunt.camera.client;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.camera.Boom;
import com.paintedprophunt.camera.Rig;
import com.paintedprophunt.client.*;
import com.paintedprophunt.core.ElimMode;
import com.paintedprophunt.core.Role;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.UUID;

/** Decides who owns the view in this frame and where it is. Client thread only. */
public final class Director implements ClientServices.Cameras {
    /** PEEK: a locked hider watches somebody else. ROAM: a hider holds the free camera key. In both the own body stays where it is. */
    public enum Mode { OFF, GAMEPLAY, FOLLOW, FREE, OVERRIDE, PEEK, ROAM }
    /** Result for one frame; pos is null for vanilla's own position. */
    public record Shot(Vec3 pos, float yaw, float pitch, boolean showSelf) {}
    private record Life(int matchId, Role role, boolean practice) {}

    static final Director INSTANCE = new Director();
    private static final WorldSolids SOLIDS = new WorldSolids();
    private static final Rig RIG = new Rig(true), ORBIT = new Rig(false);
    private static final Rig.Body BODY = new Rig.Body();
    private static final double[] OUT = new double[3];
    private static ClientServices.CameraOverride override;
    private static CameraType vanillaType;
    private static Mode last = Mode.OFF;
    private static Life life;
    private static long stamp, serial;
    private static double fov = 70;
    /** Camera angles other modules added on top of the player's own, such as recoil. */
    private static float kickYaw, kickPitch;
    // follow
    static final Spectate SPECTATE = new Spectate();
    static final Roam ROAM = new Roam();
    static float orbitYaw, orbitPitch;
    private static UUID shown, inside;
    private static Vec3 anchor;
    private static AABB bounds;
    /** View of the last frame, where a free camera starts. */
    private static Vec3 eye;
    private static float eyeYaw, eyePitch;
    private Director() {}

    public static Mode mode() {
        if (!Controls.inGame()) return Mode.OFF;
        if (override != null) return Mode.OVERRIDE;
        if (!ClientState.phase.inMatch()) return ClientState.practice ? Mode.GAMEPLAY : Mode.OFF;
        BodyView me = ClientState.me();
        if (me != null && me.alive() && me.role() != Role.SPECTATOR) return ROAM.on() ? Mode.ROAM : SPECTATE.peek() != null ? Mode.PEEK : Mode.GAMEPLAY;
        return ClientState.settings.elimination() == ElimMode.FREE ? Mode.FREE : Mode.FOLLOW;
    }
    /** Recoil may roll the view a little; spectators and the editor get a level horizon. */
    public static float roll(float roll) { return last == Mode.GAMEPLAY && Math.abs(roll) <= 20 ? roll : 0; }
    public static boolean active() { return mode() != Mode.OFF; }

    static void zoom(int notchesOut) {
        switch (mode()) { case GAMEPLAY -> RIG.zoom(notchesOut); case FOLLOW, PEEK -> ORBIT.zoom(notchesOut); default -> {} }
    }
    static void bounds(AABB b) { bounds = b.getSize() < 1 ? null : b; }

    // ---- frame ----

    private static double radius() {
        var w = Minecraft.getInstance().getWindow();
        return Boom.radius(Math.max(fov, 60), (double) w.getWidth() / Math.max(1, w.getHeight()));
    }

    private static void body(Entity e, BodyView v, float partial) {
        BODY.x = Mth.lerp(partial, e.xo, e.getX()); BODY.y = Mth.lerp(partial, e.yo, e.getY()); BODY.z = Mth.lerp(partial, e.zo, e.getZ());
        BODY.eye = e.getEyeHeight(); BODY.width = e.getBbWidth();
        BODY.height = v == null ? e.getBbHeight() : Services.forms.height(v);
        BODY.hanging = v != null && v.gridBlock() && v.lock().get().support() == Direction.UP;
    }

    /** Called at the end of vanilla's own camera setup, once per frame. Null leaves the camera alone. */
    public static Shot frame(Camera camera, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (camera != mc.gameRenderer.getMainCamera()) return null;
        Mode m = mode();
        LocalPlayer p = mc.player;
        if (m == Mode.OFF || p == null || mc.level == null) { enter(Mode.OFF); return null; }
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - stamp) / 1e9);
        stamp = now;
        if (SOLIDS.level != mc.level) SOLIDS.refresh(mc.level);
        enter(m);
        Shot s = switch (m) {
            case GAMEPLAY -> gameplay(camera, p, partial, dt);
            case FOLLOW -> follow(mc, p, SPECTATE.current(), false, partial, dt);
            case PEEK -> follow(mc, p, SPECTATE.peek(), true, partial, dt);
            case ROAM -> roam(p, partial, dt);
            case OVERRIDE -> new Shot(override.position(partial), override.yaw(partial), override.pitch(partial), true);
            default -> new Shot(null, camera.getYRot(), camera.getXRot(), false);
        };
        CameraType type = m == Mode.FREE || m == Mode.GAMEPLAY && RIG.firstPerson() ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK;
        if (mc.options.getCameraType() != type) { mc.options.setCameraType(type); mc.levelRenderer.needsUpdate(); }
        eye = s.pos() == null ? camera.getPosition() : s.pos(); eyeYaw = s.yaw(); eyePitch = s.pitch();
        return s;
    }

    private static void enter(Mode m) {
        if (m == Mode.GAMEPLAY) {
            BodyView me = ClientState.me();
            Life l = new Life(ClientState.matchId, me == null ? Role.HIDER : me.role(), ClientState.practice);
            if (!l.equals(life)) { life = l; RIG.reset(); }
        }
        if (m == last) return;
        Minecraft mc = Minecraft.getInstance();
        if (last == Mode.OFF) vanillaType = mc.options.getCameraType();
        if (m == Mode.OFF) {
            if (vanillaType != null) mc.options.setCameraType(vanillaType);
            vanillaType = null; life = null; kickYaw = kickPitch = 0;
            KeyMapping.resetToggleKeys();
        }
        if (m == Mode.GAMEPLAY) RIG.cut();
        if (m == Mode.ROAM && mc.player != null) ROAM.start(eye == null ? mc.player.getEyePosition() : eye, eyeYaw, eyePitch);
        if (m == Mode.FOLLOW || m == Mode.PEEK && last != Mode.ROAM) { ORBIT.reset(); shown = null; if (mc.player != null) { orbitYaw = mc.player.getYRot(); orbitPitch = Math.max(10, mc.player.getXRot()); } }
        if (last == Mode.FOLLOW) SPECTATE.leave();
        if (last == Mode.FOLLOW || last == Mode.PEEK) hide(null);
        last = m;
    }

    private static Shot gameplay(Camera camera, LocalPlayer p, float partial, double dt) {
        float yaw = p.getViewYRot(partial), pitch = p.getViewXRot(partial);
        kickYaw = Mth.wrapDegrees(camera.getYRot() - yaw); kickPitch = camera.getXRot() - pitch;
        // A kick is small. Anything else is another mod's camera, which has no say here.
        if (Math.abs(kickYaw) > 20 || Math.abs(kickPitch) > 20) kickYaw = kickPitch = 0;
        yaw += kickYaw; pitch = Mth.clamp(pitch + kickPitch, -90, 90);
        BodyView v = ClientState.me();
        body(p, v, partial);
        SOLIDS.own = p.getUUID();
        Vec3 f = Vec3.directionFromRotation(pitch, yaw);
        double r = radius();
        // Seekers hunt through their own eyes. Only the paint editor, which brings its own camera, shows them from outside.
        RIG.pinToEyes(v != null && v.role() == Role.SEEKER);
        RIG.step(SOLIDS, BODY, -f.x, -f.y, -f.z, r, dt);
        RIG.place(SOLIDS, BODY, -f.x, -f.y, -f.z, r, OUT);
        // An unlocked block turns with the view in the same frame, not a tick later.
        if (v != null && v.appearance().kind() == Appearance.Kind.BLOCK && v.lock().isEmpty()) { p.yBodyRot = p.getYRot(); p.yBodyRotO = p.yRotO; }
        return new Shot(new Vec3(OUT[0], OUT[1], OUT[2]), yaw, pitch, !RIG.firstPerson());
    }

    private static Shot follow(Minecraft mc, LocalPlayer p, UUID id, boolean self, float partial, double dt) {
        BodyView v = id == null ? null : ClientState.body(id);
        Entity e = v == null ? null : mc.level.getEntity(v.entityId());
        if (e != null) { body(e, v, partial); anchor = new Vec3(BODY.x, BODY.y, BODY.z); if (!id.equals(shown)) { shown = id; ORBIT.cut(); } }
        else {
            // Not in range yet: keep looking at the last place. Nobody left: overview of the arena.
            if (id == null || anchor == null) { anchor = bounds == null ? p.getPosition(partial) : new Vec3(bounds.getCenter().x, Mth.lerp(0.6, bounds.minY, bounds.maxY), bounds.getCenter().z); shown = null; }
            BODY.x = anchor.x; BODY.y = anchor.y; BODY.z = anchor.z; BODY.eye = 1.62; BODY.height = 1.8; BODY.width = 0.6; BODY.hanging = false;
        }
        SOLIDS.own = id;
        Vec3 f = Vec3.directionFromRotation(orbitPitch, orbitYaw);
        double r = radius();
        ORBIT.step(SOLIDS, BODY, -f.x, -f.y, -f.z, r, dt);
        ORBIT.place(SOLIDS, BODY, -f.x, -f.y, -f.z, r, OUT);
        hide(e != null && ORBIT.distance() < (inside == null ? 0.4 : 0.6) * Rig.size(BODY.height) ? id : null);
        return new Shot(new Vec3(OUT[0], OUT[1], OUT[2]), orbitYaw, orbitPitch, self);
    }

    private static Shot roam(LocalPlayer p, float partial, double dt) {
        SOLIDS.own = p.getUUID();
        return new Shot(ROAM.step(SOLIDS, bounds, p.getEyePosition(partial), radius(), dt), ROAM.yaw, ROAM.pitch, true);
    }

    /** A followed body in a tight corner would fill the view from inside. */
    private static void hide(UUID id) {
        if (java.util.Objects.equals(id, inside)) return;
        if (inside != null) ClientServices.forms.suppress(inside, false);
        if (id != null) ClientServices.forms.suppress(id, true);
        inside = id;
    }

    /** After vanilla and all mods agreed on the field of view of this frame. */
    static void publish(Camera c, double fovNow) {
        fov = fovNow;
        var w = Minecraft.getInstance().getWindow();
        CameraFrame.publish(new CameraFrame(++serial, c.getPosition(), new Quaternionf(c.rotation()), c.getYRot(), c.getXRot(), fovNow, (float) w.getWidth() / Math.max(1, w.getHeight()),
                last == Mode.GAMEPLAY && ClientState.phase.playing()));
    }

    /** Mouse movement in view degrees times 1/0.15, as Entity.turn gets it. True when it is not the player's to have. */
    public static boolean turn(double dx, double dy) {
        Mode m = mode();
        if (m == Mode.OFF) return Controls.blocksLook();
        if (m == Mode.OVERRIDE || Controls.blocksLook()) return true;
        if (m == Mode.ROAM) { ROAM.yaw += (float) (dx * 0.15); ROAM.pitch = Mth.clamp(ROAM.pitch + (float) (dy * 0.15), -90, 90); return true; }
        if (m != Mode.FOLLOW && m != Mode.PEEK) return false;
        orbitYaw += (float) (dx * 0.15); orbitPitch = Mth.clamp(orbitPitch + (float) (dy * 0.15), -89, 89);
        return true;
    }

    // ---- tick ----

    static void tick(Minecraft mc) {
        SPECTATE.keep();
        Mode m = mode();
        if (m == Mode.OFF) { enter(m); SOLIDS.level = null; return; }
        SOLIDS.refresh(mc.level);
        if (m == Mode.FOLLOW) SPECTATE.tick();
        if (m == Mode.FREE && bounds != null && mc.player != null) {
            Vec3 a = mc.player.position(), b = new Vec3(Mth.clamp(a.x, bounds.minX, bounds.maxX), Mth.clamp(a.y, bounds.minY, bounds.maxY - 1.8), Mth.clamp(a.z, bounds.minZ, bounds.maxZ));
            if (!a.equals(b)) {
                Vec3 v = mc.player.getDeltaMovement();
                mc.player.setPos(b); mc.player.setDeltaMovement(a.x == b.x ? v.x : 0, a.y == b.y ? v.y : 0, a.z == b.z ? v.z : 0);
            }
        }
    }

    /** Session or world left. */
    static void leave() { override = null; SPECTATE.home(); eye = null; enter(Mode.OFF); bounds = null; anchor = null; shown = null; SOLIDS.level = null; }

    // ---- aim ----

    static Aim.Ray ray(float partial) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return new Aim.Ray(Vec3.ZERO, new Vec3(0, 0, 1));
        if (last != Mode.GAMEPLAY || mode() != Mode.GAMEPLAY || SOLIDS.level != mc.level) return new Aim.Ray(p.getEyePosition(partial), p.getViewVector(partial));
        Vec3 f = Vec3.directionFromRotation(Mth.clamp(p.getViewXRot(partial) + kickPitch, -90, 90), p.getViewYRot(partial) + kickYaw);
        body(p, ClientState.me(), partial);
        SOLIDS.own = p.getUUID();
        RIG.place(SOLIDS, BODY, -f.x, -f.y, -f.z, radius(), OUT);
        return new Aim.Ray(new Vec3(OUT[0], OUT[1], OUT[2]), f);
    }

    /** After vanilla's own pick. In a match nothing is ever picked, so no outline, tooltip mod or debug line can tell a disguise from a block. */
    public static void afterPick(Minecraft mc, float partial) {
        if (!active() || mc.player == null) return;
        HitResult h = null;
        if (!ClientState.phase.inMatch() && mode() == Mode.GAMEPLAY) {
            Aim.Target t = Aim.target(mc.player.blockInteractionRange(), partial, v -> false);
            if (t != null) h = t.block() != null ? t.block() : new EntityHitResult(t.entity(), t.point());
        }
        if (h == null) { Vec3 e = mc.player.getEyePosition(partial); h = BlockHitResult.miss(e, Direction.UP, net.minecraft.core.BlockPos.containing(e)); }
        mc.hitResult = h;
        mc.crosshairPickEntity = h instanceof EntityHitResult x ? x.getEntity() : null;
    }

    // ---- Cameras ----

    @Override public Vec3 aimPoint(double reach, float partial) { return Aim.point(reach, partial, ClipContext.Block.COLLIDER); }
    @Override public boolean firstPerson() {
        return switch (mode()) { case OFF -> Minecraft.getInstance().options.getCameraType().isFirstPerson(); case GAMEPLAY -> last == Mode.GAMEPLAY && RIG.firstPerson(); case FREE -> true; default -> false; };
    }
    @Override public void override(ClientServices.CameraOverride o) { override = o; }
    @Override public UUID followed() { return mode() == Mode.FOLLOW ? SPECTATE.current() : null; }
    @Override public UUID watched() { return mode() == Mode.PEEK ? SPECTATE.peek() : null; }
    @Override public boolean roaming() { return mode() == Mode.ROAM; }
}
