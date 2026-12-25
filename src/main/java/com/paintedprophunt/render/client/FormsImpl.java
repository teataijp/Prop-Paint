package com.paintedprophunt.render.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.FinalPose;
import com.paintedprophunt.api.Lock;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.core.paint.Painting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Shapes, poses, atlases and drawing of every painted form. Render thread only. */
final class FormsImpl implements ClientServices.Forms {
    static final FormsImpl INSTANCE = new FormsImpl();
    private static final int IDLE = 20 * 30, MAX_FORMS = 192;
    /** visual is kept without the turn and yaw entries; turns stays, because names depend on it. */
    private record Key(Appearance.Kind kind, List<Appearance.Part> parts, Object entity, CompoundTag visual, int turns, PlayerSkin skin) {}
    private record World(UUID player) {}

    /** What one participant's body looked like last, with its private animated dummy. */
    static final class Body {
        Form form; Appearance appearance; Entity dummy; final Shape.Pose pose = new Shape.Pose(); final Form.Motion motion = new Form.Motion(); final Matrix4f rightArm = new Matrix4f();
        double x, y, z; float partial = -1; long frame = -1; boolean locked; Hem hem; private Form hemForm; private float hemYaw; private net.minecraft.core.Direction hemSide; FormMesh mesh; long lastUse;
    }

    private final Map<Key, Form> forms = new LinkedHashMap<>(64, .75f, true);
    private final Map<Object, PaintTexture> textures = new HashMap<>();
    private final Map<UUID, Body> bodies = new HashMap<>();
    private final Set<UUID> hidden = new HashSet<>();
    private static final Form EMPTY = new Form.Empty();
    /** clock: unpaused client ticks. frame: distinguishes calls inside one frame. */
    long clock, frame;

    // ---- shapes

    Form form(Appearance a, UUID owner) {
        if (Minecraft.getInstance().level == null) return EMPTY;
        PlayerSkin skin = a.kind() == Appearance.Kind.SEEKER ? skin(owner) : null;
        CompoundTag visual = a.visual();
        if (visual.contains("yaw") || visual.contains("turns")) { visual = visual.copy(); visual.remove("yaw"); visual.remove("turns"); }
        Key k = new Key(a.kind(), a.parts(), a.entity().orElse(null), visual, a.kind() == Appearance.Kind.BLOCK ? a.turns() : 0, skin);
        Form f = forms.get(k);
        if (f == null) {
            try {
                f = switch (a.kind()) {
                    case HUMANOID, SEEKER -> new HumanForm(skin);
                    case BLOCK -> a.parts().isEmpty() ? EMPTY : new BlockForm(a, s -> Minecraft.getInstance().getBlockRenderer().getBlockModel(s), true);
                    case ENTITY -> a.entity().isEmpty() ? EMPTY : a.picture() ? new PictureForm(a.pictureW(), a.pictureH()) : new MobForm(a.entity().get(), visual);
                };
            } catch (RuntimeException e) { PaintedPropHunt.LOG.error("no shape for {}", a, e); f = EMPTY; }
            if (forms.size() >= MAX_FORMS) { Iterator<Form> i = forms.values().iterator(); i.next(); i.remove(); }
            forms.put(k, f);
        }
        f.lastUse = clock;
        return f;
    }

    static PlayerSkin skin(UUID owner) {
        var c = Minecraft.getInstance().getConnection(); PlayerInfo i = c == null || owner == null ? null : c.getPlayerInfo(owner);
        return i != null ? i.getSkin() : DefaultPlayerSkin.get(owner == null ? net.minecraft.Util.NIL_UUID : owner);
    }

    @Override public FormMesh mesh(Appearance a, UUID owner) { return form(a, owner).shape.mesh(); }

    // ---- bodies in the world

    /** Seeker skins of players who left are kept: the body they left behind must not change its look or its canvas sizes. */
    private Form formOf(Body b, BodyView v) {
        if (b.form == null || !v.appearance().equals(b.appearance) || v.appearance().kind() == Appearance.Kind.SEEKER && online(v.id())) {
            Form f = form(v.appearance(), v.id());
            if (f != b.form) { b.dummy = f instanceof MobForm m ? m.dummy(Minecraft.getInstance().level) : null; b.frame = -1; }
            b.form = f; b.appearance = v.appearance();
        }
        b.form.lastUse = clock;
        return b.form;
    }
    private static boolean online(UUID id) { var c = Minecraft.getInstance().getConnection(); return c != null && c.getPlayerInfo(id) != null; }

    private static boolean placed() { return Services.forms.getClass().getEnclosingClass() != Services.class; }

    /** The body as it is drawn at this moment; computed once per frame. */
    Body body(Entity e, BodyView v, float partial, boolean fresh) {
        Body b = bodies.computeIfAbsent(v.id(), k -> new Body());
        b.lastUse = clock;
        Form f = formOf(b, v);
        if (!fresh && b.frame == frame && b.partial == partial) return b;
        b.frame = frame; b.partial = partial; b.mesh = null;
        Lock lock = v.lock().orElse(null); boolean block = v.appearance().kind() == Appearance.Kind.BLOCK;
        Form.Motion m = b.motion;
        m.level = e.level(); m.partial = ClientState.paused ? 1 : partial; m.dummy = b.dummy; b.locked = m.locked = v.gridBlock();
        boolean sunk = v.sunk();
        b.x = Mth.lerp(partial, e.xOld, e.getX()); b.y = Mth.lerp(partial, e.yOld, e.getY()); b.z = Mth.lerp(partial, e.zOld, e.getZ());
        float yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        if (m.locked) { m.cell = lock.cell(); b.x = m.cell.getX() + .5; b.y = m.cell.getY(); b.z = m.cell.getZ() + .5; m.yaw = 0; }
        else if (block) { m.cell = BlockPos.containing(b.x, b.y + .01, b.z); m.yaw = yaw - v.appearance().baseYaw(); }
        else if (lock != null) { m.yaw = m.headYaw = lock.turns() * 90; m.pitch = 0; m.limb = m.stride = 0; }
        else if (e instanceof LivingEntity l) {
            m.yaw = Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot); m.headYaw = Mth.rotLerp(partial, l.yHeadRotO, l.yHeadRot); m.pitch = Mth.lerp(partial, l.xRotO, l.getXRot());
            m.stride = Math.min(1, l.walkAnimation.speed(m.partial)); m.limb = l.walkAnimation.position(m.partial);
        } else { m.yaw = yaw; m.headYaw = e.getYHeadRot(); m.pitch = Mth.lerp(partial, e.xRotO, e.getXRot()); m.limb = m.stride = 0; } // a stand-in keeps looking where its player looked
        if (placed()) { // the form module's word on where and how far turned, shared with its hit tests
            Vec3 o = Services.forms.origin(e, v, partial); float turn = Services.forms.yaw(e, v, partial);
            if (!block && lock != null) m.headYaw = turn;
            b.x = o.x; b.y = o.y; b.z = o.z; m.yaw = turn;
        }
        m.age = clock + m.partial;
        // Paint does not breathe: in a picture the resting pose, the one the server knows as well.
        if (sunk) { m.dummy = null; m.age = 0; m.partial = 1; m.limb = m.stride = m.pitch = 0; }
        m.posing = sunk || RenderHooks.posing.isEmpty() ? null : (model, root, pt) -> { for (RenderHooks.Posing h : RenderHooks.posing) h.pose(e, v, model, root, pt); };
        f.pose(b.pose, m);
        if (sunk) {
            var side = lock.sunk().facing(); boolean known = b.hemForm == f && b.hemYaw == m.yaw && b.hemSide == side;
            float[] normals = known ? null : b.pose.n.clone();
            Pressed.flatten(b.pose, side);
            if (!known) { b.hem = Hem.of(f.shape, normals, b.pose, side); b.hemForm = f; b.hemYaw = m.yaw; b.hemSide = side; }
        } else { b.hem = null; b.hemForm = null; }
        if (f instanceof HumanForm h) b.rightArm.set(h.rightArm);
        return b;
    }

    @Override public FormMesh posed(Entity e, BodyView v, float partial) {
        if (e == null || v == null) return FormMesh.EMPTY;
        Body b = body(e, v, partial, false);
        if (b.mesh == null) b.mesh = b.form.shape.mesh(b.pose, b.x, b.y, b.z);
        return b.mesh;
    }

    Matrix4f rightArm(Entity e, BodyView v, float partial) {
        if (e == null || v == null) return null;
        Body b = body(e, v, partial, false);
        return b.form instanceof HumanForm ? new Matrix4f(b.rightArm) : null;
    }

    /** World drawing. pose stands on the camera; cam is the camera's position. */
    void drawBody(Entity e, BodyView v, float partial, PoseStack pose, Vec3 cam, MultiBufferSource buffers, int light) {
        Body b = body(e, v, partial, v.appearance().kind() == Appearance.Kind.SEEKER); // the shared model must stand in this pose for the rifle
        Shape s = b.form.shape;
        if (s.faces.isEmpty()) return;
        PaintTexture t = texture(new World(v.id()), s, ClientServices.paints.get(v.id(), v.appearance().formKey()), b.hem);
        pose.pushPose(); pose.translate(b.x - cam.x, b.y - cam.y, b.z - cam.z);
        if (b.locked && b.form instanceof BlockForm f) {
            pose.pushPose(); pose.translate(-.5, 0, -.5); f.drawAsBlocks(e.level(), b.motion.cell, pose, buffers, t); pose.popPose();
            if (s.used[Shape.ENTITY] || s.used[Shape.ENTITY_TRANSLUCENT]) emit(s, b.pose, t, pose, buffers, f.light(e.level(), b.motion.cell), Shape.ENTITY);
        } else if (v.sunk()) Pressed.emit(s, b.pose, t, pose, buffers, e.level(), new Vec3(b.x, b.y, b.z), v.lock().get().sunk().facing());
        else if (b.form instanceof PictureForm f && v.lock().isPresent()) f.hang(b.pose, t, pose, buffers, e.level(), new Vec3(b.x, b.y, b.z));
        else emit(s, b.pose, t, pose, buffers, light, 0);
        if (v.livingSeeker() && b.form instanceof HumanForm h) for (RenderHooks.SeekerLayer l : RenderHooks.seekerLayers) {
            pose.pushPose(); pose.mulPose(b.rightArm); l.render(e, v, h.model, pose, buffers, light, partial); pose.popPose();
        }
        pose.popPose();
    }

    // ---- drawing

    @Override public int colour(Entity e, BodyView v, FormMesh.Surface s, int x, int y) {
        Painting p = ClientServices.paints.get(v.id(), v.appearance().formKey()); var c = p == null ? null : p.get(s.id()); int i = y * s.w() + x, paint = c == null || c.w != s.w() || c.h != s.h() ? 0 : c.px[i];
        if (paint == 0 && v.sunk()) { Body b = body(e, v, 1, false); int f = b.form.shape.index(s.id()), o = b.hem == null || f < 0 ? -1 : b.hem.colour(b.form.shape, p, f, i); if (o >= 0) return o; }
        return (paint != 0 ? paint : s.base() != null ? s.base()[i] : -1) & 0xFFFFFF;
    }

    private PaintTexture texture(Object key, Shape s, Painting p) { return texture(key, s, p, null); }
    private PaintTexture texture(Object key, Shape s, Painting p, Hem hem) {
        PaintTexture t = textures.get(key);
        if (t == null) textures.put(key, t = new PaintTexture());
        t.prepare(s, p, hem, clock); return t;
    }

    private static void emit(Shape s, Shape.Pose p, PaintTexture t, PoseStack stack, MultiBufferSource buffers, int light, int firstLayer) {
        Matrix4f m = stack.last().pose(); Vector3f v = new Vector3f(), n = new Vector3f();
        for (int layer = firstLayer; layer < Shape.LAYERS; layer++) {
            if (!s.used[layer]) continue;
            VertexConsumer out = buffers.getBuffer(t.type(layer)); boolean entity = layer >= Shape.ENTITY;
            for (int i = p.on.nextSetBit(0); i >= 0; i = p.on.nextSetBit(i + 1)) {
                Shape.Face f = s.faces.get(i);
                if (f.layer != layer) continue;
                float nx = p.n[i * 3], ny = p.n[i * 3 + 1], nz = p.n[i * 3 + 2]; int colour = -1;
                if (!entity && f.shade) { int g = (int) (255 * BlockForm.shade(nx, ny, nz)); colour = 0xFF000000 | g * 0x10101; }
                stack.last().transformNormal(nx, ny, nz, n);
                // a renderer that scales by a negative number turns quads inside out; the normal tells
                float[] a = p.p; int o = i * 12;
                float ux = a[o + 3] - a[o], uy = a[o + 4] - a[o + 1], uz = a[o + 5] - a[o + 2], wx = a[o + 9] - a[o], wy = a[o + 10] - a[o + 1], wz = a[o + 11] - a[o + 2];
                boolean flip = (uy * wz - uz * wy) * nx + (uz * wx - ux * wz) * ny + (ux * wy - uy * wx) * nz < 0;
                for (int side = 0; side < (f.twoSided ? 2 : 1); side++) for (int j = 0; j < 4; j++) {
                    int k = flip ^ side == 1 ? 3 - j : j;
                    m.transformPosition(a[o + k * 3], a[o + k * 3 + 1], a[o + k * 3 + 2], v);
                    out.addVertex(v.x, v.y, v.z, colour, BlockForm.u(s, f, k), BlockForm.v(s, f, k), OverlayTexture.NO_OVERLAY, f.glow ? Form.FULL_LIGHT : light, n.x, n.y, n.z);
                }
            }
        }
    }


    private final Shape.Pose picture = new Shape.Pose(); private final Form.Motion still = new Form.Motion();
    @Override public void draw(Object key, Appearance a, UUID owner, Painting painting, PoseStack pose, MultiBufferSource buffers, int light, float yaw, float age) { draw(key, a, owner, painting, pose, buffers, light, yaw, age, FinalPose.NONE); }
    @Override public void draw(Object key, Appearance a, UUID owner, Painting painting, PoseStack pose, MultiBufferSource buffers, int light, float yaw, float age, FinalPose end) {
        Form f = form(a, owner);
        if (f.shape.faces.isEmpty()) return;
        still.level = Minecraft.getInstance().level; still.yaw = yaw; still.headYaw = yaw + end.headTurn(); still.pitch = end.pitch(); still.limb = end.limb(); still.stride = end.stride(); still.age = age; still.partial = a.kind() == Appearance.Kind.ENTITY ? age - (int) age : 1;
        f.pose(picture, still);
        emit(f.shape, picture, texture(key, f.shape, painting), pose, buffers, light, 0);
    }
    @Override public void release(Object key) { PaintTexture t = textures.remove(key); if (t != null) t.free(); }

    @Override public void dirty(UUID player, String formKey, int surface, int x, int y, int w, int h) {
        Painting p = ClientServices.paints.get(player, formKey);
        if (p != null) for (PaintTexture t : textures.values()) if (t.painting() == p) t.dirty(surface, x, y, w, h);
    }

    @Override public void suppress(UUID player, boolean hide) { if (hide) hidden.add(player); else hidden.remove(player); }
    boolean suppressed(UUID player) { return hidden.contains(player); }

    @Override public int sample(Vec3 from, Vec3 dir, double reach, float partial) { return Sampler.sample(from, dir, reach, partial); }

    // ---- upkeep

    void tick(Minecraft mc) {
        frame++;
        if (mc.level == null) return;
        if (!ClientState.paused) {
            clock++;
            for (BodyView v : ClientState.bodies.values()) {
                Body b = bodies.get(v.id());
                if (b == null || b.form == null || v.sunk() || clock - b.lastUse > 40) continue;
                Entity e = mc.level.getEntity(v.entityId());
                if (e == null) continue;
                if (b.form instanceof MobForm m && b.dummy != null) {
                    boolean l = v.lock().isPresent(); float yaw = l ? v.lock().get().turns() * 90 : e instanceof LivingEntity le ? le.yBodyRot : e.getYRot();
                    m.tick(b.dummy, new Vec3(e.xo, e.yo, e.zo), e.position(), yaw, l ? yaw : e.getYHeadRot(), l ? 0 : e.getXRot(), e.onGround() || l);
                } else if (b.form instanceof BlockForm f && b.locked) f.tick(b.motion.cell);
            }
        }
        if (clock % 40 == 0) {
            textures.values().removeIf(t -> { if (clock - t.lastUse < IDLE) return false; t.free(); return true; });
            bodies.values().removeIf(b -> clock - b.lastUse > IDLE);
            forms.values().removeIf(f -> clock - f.lastUse > IDLE * 4);
        }
        Ghosts.tick(mc);
    }

    /** New match, reconnect, leaving, resource reload. */
    void clear() {
        textures.values().forEach(PaintTexture::free); textures.clear(); bodies.clear(); forms.clear(); hidden.clear();
        Pix.clear(); HumanForm.forget(); Ghosts.clear();
    }

    String describe(Appearance a) {
        Shape s = form(a, Minecraft.getInstance().getUser().getProfileId()).shape; s.settle(); long px = 0; for (Shape.Face f : s.faces) px += (long) f.w * f.h;
        return a.formKey() + ": " + s.faces.size() + " surfaces, " + px + " px, atlas " + s.atlasW + "x" + s.atlasH + (s.mips ? " mipped" : "") + ", " + s.collisions() + " id collisions";
    }
    String stats() { return forms.size() + " shapes, " + textures.size() + " atlases, " + bodies.size() + " bodies"; }
}
