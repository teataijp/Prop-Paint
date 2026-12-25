package com.paintedprophunt.editor.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.client.CameraFrame;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.core.paint.Canvas;
import com.paintedprophunt.core.paint.Painting;
import com.paintedprophunt.editor.Faces;
import com.paintedprophunt.editor.Orbit;
import com.paintedprophunt.editor.StrokePath;
import com.paintedprophunt.editor.Turn;
import com.paintedprophunt.editor.View;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.UUID;

/**
 * The model being painted, the camera around it, and what is under the mouse. Two ways of seeing it: the true pose, drawn by the world as
 * always and hidden by whatever stands in front of it, and the turned one, an isolated drawing over the same place while the world's own is
 * suppressed for this player only. Rays are answered from the picture last drawn, which is what the player clicked on.
 */
class Easel implements ClientServices.CameraOverride {
    static final int NOTHING = -1, HIDDEN = -2;
    private static final double REACH = 64;
    /** Texture cache entry of the turned drawing. */
    private static final Object KEY = new Object();

    final Orbit orbit = new Orbit();
    final Turn turn = new Turn();
    private final EditorSolids solids = new EditorSolids();
    private UUID target;
    FormMesh rest = FormMesh.EMPTY; private FormMesh posed;
    private boolean truth, suppressed;
    /** Facing of the picture the model lies in, or null. */
    private net.minecraft.core.Direction wall;
    /** So far in front of the picture is the point the camera looks at. */
    private static final double BEFORE = 0.16;
    private View view;
    private float partial;
    private long stamp;
    private double tightFor;
    private final double[] o = new double[3], d = new double[3], p = new double[3];

    // ---- life ----
    void begin(UUID who) {
        unsuppress();
        target = who; view = null; posed = null; rest = FormMesh.EMPTY; turn.reset(); turn.snap(); truth = false; tightFor = 0; wall = null; stamp = System.nanoTime();
        locate(1); tick();
        CameraFrame f = CameraFrame.last(); turn.centre(p);
        orbit.begin(f.yaw(), f.pitch(), f.position().distanceTo(new Vec3(p[0], p[1], p[2])), turn.radius(), f.fov());
        if (wall != null) orbit.face(wall.getOpposite().toYRot(), true, turn.radius(), f.fov());
        ClientServices.cameras.override(this);
    }
    void end() { unsuppress(); ClientServices.cameras.override(null); ClientServices.forms.release(KEY); target = null; view = null; posed = null; rest = FormMesh.EMPTY; }
    private void unsuppress() { if (suppressed && target != null) ClientServices.forms.suppress(target, false); suppressed = false; }
    void tick() { var l = Minecraft.getInstance().level; if (l != null) solids.refresh(l, target); }

    private BodyView body() { return target == null ? null : ClientState.body(target); }
    private Entity entity() { BodyView v = body(); var l = Minecraft.getInstance().level; return v == null || l == null ? null : l.getEntity(v.entityId()); }
    boolean present() { return entity() != null; }

    /** Space: the disguise as it really stands. */
    void truth(boolean on) { truth = on; }
    boolean truth() { return truth; }
    boolean inspecting() { return !truth && turn.turned(); }
    /** For more than a moment there was no room for the camera on this side. */
    boolean tight() { return tightFor > .4 && !inspecting(); }

    // ---- frame ----
    private void locate(float partial) {
        BodyView v = body(); Entity e = entity();
        if (v == null || e == null) return;
        FormMesh m = ClientServices.forms.mesh(v.appearance(), target);
        if (m != rest) {
            rest = m;
            float x0 = 9e9f, y0 = 9e9f, z0 = 9e9f, x1 = -9e9f, y1 = -9e9f, z1 = -9e9f;
            for (FormMesh.Surface s : m.surfaces) for (Vector3f c : new Vector3f[]{s.a(), s.b(), s.c(), s.d()}) { x0 = Math.min(x0, c.x); y0 = Math.min(y0, c.y); z0 = Math.min(z0, c.z); x1 = Math.max(x1, c.x); y1 = Math.max(y1, c.y); z1 = Math.max(z1, c.z); }
            if (x1 < x0) turn.box(-.3, 0, -.3, .3, .9, .3); else turn.box(x0, y0, z0, x1, y1, z1);
        }
        Vec3 at = Services.forms.origin(e, v, partial);
        turn.place(at.x, at.y, at.z, Services.forms.yaw(e, v, partial));
        var now = v.sunk() ? v.lock().get().sunk().facing() : null;
        turn.flat = now != null;
        if (now != null) {
            // The full model, for the turned view, floats just before the picture; its middle is what the camera circles.
            turn.centre(p);
            double go = BEFORE - (p[0] - at.x) * now.getStepX() - (p[2] - at.z) * now.getStepZ();
            turn.place(at.x + now.getStepX() * go, at.y, at.z + now.getStepZ() * go, turn.yaw());
        }
        if (now != wall) { wall = now; if (view != null) { if (now == null) orbit.free(); else orbit.face(now.getOpposite().toYRot(), false, turn.radius(), CameraFrame.last().fov()); } }
    }

    /** First of the three calls the camera makes in every frame. */
    @Override public Vec3 position(float partial) {
        long now = System.nanoTime(); double dt = Math.min(.1, (now - stamp) / 1e9); stamp = now;
        locate(partial); turn.step(dt);
        CameraFrame f = CameraFrame.last();
        orbit.step(dt, solids, turn, f.fov(), f.aspect());
        tightFor = orbit.tight() ? tightFor + dt : 0;
        boolean hide = inspecting();
        if (hide != suppressed && target != null) { suppressed = hide; ClientServices.forms.suppress(target, hide); }
        return new Vec3(orbit.x, orbit.y, orbit.z);
    }
    @Override public float yaw(float partial) { return orbit.yaw(); }
    @Override public float pitch(float partial) { return orbit.pitch(); }

    /** The level has been drawn with this camera. */
    void drawn(View v, float partial, org.joml.Matrix4f modelView) {
        view = v; this.partial = partial; posed = null;
        BodyView b = body();
        if (!inspecting() || b == null || !present()) return;
        Minecraft mc = Minecraft.getInstance();
        turn.centre(p);
        int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(p[0], p[1], p[2]));
        light = LightTexture.pack(Math.max(8, LightTexture.block(light)), LightTexture.sky(light));
        // Over everything else: a wall behind a turned model must not cut into it, and nothing else of the world is revealed by that.
        RenderSystem.clear(256, Minecraft.ON_OSX);
        var stack = RenderSystem.getModelViewStack(); stack.pushMatrix(); stack.mul(modelView); RenderSystem.applyModelViewMatrix();
        Lighting.setupLevel();
        PoseStack pose = new PoseStack(); pose.mulPose(turn.matrix(v.x, v.y, v.z));
        var buffers = mc.renderBuffers().bufferSource();
        ClientServices.forms.draw(KEY, b.appearance(), target, ClientServices.paints.get(target, b.appearance().formKey()), pose, buffers, light, turn.yaw(), b.appearance().kind() == Appearance.Kind.ENTITY ? .9999f : 0); // the moment mesh() shows
        buffers.endBatch();
        stack.popMatrix(); RenderSystem.applyModelViewMatrix();
    }

    // ---- what is under the mouse ----
    boolean ready() { return view != null; }

    /** Surfaces as they were last drawn: in rest coordinates while turned, in world coordinates otherwise. */
    private FormMesh mesh() { return inspecting() ? rest : trueMesh(); }
    FormMesh trueMesh() { if (posed == null) { Entity e = entity(); posed = e == null ? FormMesh.EMPTY : ClientServices.forms.posed(e, body(), partial); } return posed; }
    FormMesh.Surface surface(int id) { return mesh().byId(id); }

    private void ray(double sx, double sy, boolean local) {
        o[0] = view.x; o[1] = view.y; o[2] = view.z; view.dir(sx, sy, d);
        if (local) { turn.toRest(o); turn.dirToRest(d); }
    }
    /** Nearest visible paint pixel of the model, or null. */
    FormMesh.Hit pick(double sx, double sy) {
        if (view == null) return null;
        boolean turned = inspecting(); ray(sx, sy, turned);
        FormMesh.Hit h = mesh().trace(new Vec3(o[0], o[1], o[2]), new Vec3(d[0], d[1], d[2]), REACH);
        return h == null || !turned && covered(h.distance()) ? null : h;
    }
    /** Something of the world stands in front of a point on the present world ray. */
    boolean covered(double distance) {
        Minecraft mc = Minecraft.getInstance(); double t = distance - .02;
        if (t <= 0 || mc.level == null || mc.player == null) return false;
        Vec3 a = new Vec3(o[0], o[1], o[2]), b = new Vec3(o[0] + d[0] * t, o[1] + d[1] * t, o[2] + d[2] * t); UUID own = target;
        return Services.maps.solidHit(mc.level, a, b) != null || mc.level.clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.BLOCK
                || Services.forms.trace(mc.level, a, b, v -> !v.id().equals(own)) != null;
    }

    /** Follows one face for a stroke: see StrokePath. */
    int probe(int surface, double sx, double sy, double[] out) {
        FormMesh.Surface s = view == null ? null : surface(surface);
        if (s == null) return StrokePath.NOWHERE;
        boolean turned = inspecting(); ray(sx, sy, turned);
        if (!s.twoSided() && s.normal().x * d[0] + s.normal().y * d[1] + s.normal().z * d[2] >= 0 || !Faces.at(s, o, d, p)) return StrokePath.NOWHERE;
        out[0] = p[0]; out[1] = p[1]; double t = p[2];
        FormMesh.Hit h = mesh().trace(new Vec3(o[0], o[1], o[2]), new Vec3(d[0], d[1], d[2]), t);
        return h != null && h.surface().id() != surface && h.distance() < t - 1e-3 || !turned && covered(t) ? StrokePath.COVERED : StrokePath.ON;
    }

    /** Colour 0xRRGGBB under the mouse without light: the model's paint, or the world where it is really visible. NOTHING or HIDDEN otherwise. */
    int sample(double sx, double sy) {
        if (view == null) return NOTHING;
        if (inspecting()) {
            FormMesh.Hit h = pick(sx, sy);
            if (h != null) return painted(h);
            ray(sx, sy, false);
            FormMesh.Hit real = trueMesh().trace(new Vec3(o[0], o[1], o[2]), new Vec3(d[0], d[1], d[2]), REACH);
            if (real != null && !covered(real.distance())) return HIDDEN;
        }
        ray(sx, sy, false);
        int c = ClientServices.forms.sample(new Vec3(o[0], o[1], o[2]), new Vec3(d[0], d[1], d[2]), 128, partial);
        return c < 0 ? NOTHING : c & 0xFFFFFF;
    }
    private int painted(FormMesh.Hit h) {
        BodyView v = body(); FormMesh.Surface s = h.surface(); int i = h.y() * s.w() + h.x();
        Painting all = v == null ? null : ClientServices.paints.get(target, v.appearance().formKey()); Canvas c = all == null ? null : all.get(s.id());
        int paint = c == null || c.w != s.w() || c.h != s.h() ? 0 : c.px[i];
        return (paint != 0 ? paint : s.base() != null ? s.base()[i] : 0xFFFFFF) & 0xFFFFFF;
    }

    /** Screen corners (top left, bottom left, bottom right, top right) of a rectangle of paint pixels. False when it cannot be seen. */
    boolean corners(FormMesh.Surface s, double x0, double y0, double x1, double y1, float[] out) {
        return point(s, x0, y0, out, 0) && point(s, x0, y1, out, 2) && point(s, x1, y1, out, 4) && point(s, x1, y0, out, 6);
    }
    boolean point(FormMesh.Surface s, double x, double y, float[] out, int i) {
        if (view == null) return false;
        Faces.point(s, x, y, p); if (inspecting()) turn.toWorld(p);
        return view.project(p[0], p[1], p[2], out, i);
    }
    /** The face looks towards the camera. */
    boolean facing(FormMesh.Surface s) {
        if (view == null) return false;
        if (s.twoSided()) return true;
        o[0] = view.x; o[1] = view.y; o[2] = view.z; if (inspecting()) turn.toRest(o);
        return (o[0] - s.a().x) * s.normal().x + (o[1] - s.a().y) * s.normal().y + (o[2] - s.a().z) * s.normal().z > 0;
    }
}
