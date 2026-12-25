package com.paintedprophunt.form;

import com.google.common.collect.MapMaker;
import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Lock;
import com.paintedprophunt.api.Participant;
import com.paintedprophunt.api.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.entity.EntityEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/** Who has which physical body, on either side, and the solid shapes of everybody who is locked. */
public final class Bodies {
    private Bodies() {}

    /** The physical part of a participant's state. lock is null while moving. */
    public record Body(UUID id, Entity entity, Appearance look, Lock lock, boolean prone) {
        public FormShape shape() { return FormShape.of(look); }
        public EntityDimensions dims() { return shape().dims(lock, prone); }
        public Vec3 origin(float partial) { return Bodies.origin(entity, look, lock, partial); }
        public float yaw(float partial) { return Bodies.yaw(entity, look, lock, partial); }
        /** Fills cells of the grid like real blocks. */
        boolean lockedBlock() { return lock != null && lock.sunk() == null && look.kind() == Appearance.Kind.BLOCK; }
        /** Pressed into a picture. */
        public boolean sunk() { return lock != null && lock.sunk() != null; }
    }

    /** Installed by the client half: everything the server told us. */
    public static volatile Supplier<Collection<BodyView>> clientViews = List::of;

    /** Living participant this entity stands for, or null. Cheap for everything outside the game levels. */
    public static Body of(Entity e) {
        if (e == null || e.level() == null || !Services.maps.isGameLevel(e.level())) return null;
        if (e.level().isClientSide) { BodyView v = BodyView.of(e); return v == null || !v.alive() ? null : body(v, e); }
        Participant p = Services.game.of(e);
        return p == null || !active(p) || p.body() != e ? null : body(p, e);
    }

    static boolean active(Participant p) { return p.alive || Services.game.practice(p); }
    static Body body(BodyView v, Entity e) { return new Body(v.id(), e, v.appearance(), v.lock().orElse(null), v.prone()); }
    static Body body(Participant p, Entity e) { return new Body(p.id, e, p.appearance, p.lock.orElse(null), p.prone); }

    /** Every living participant body in this level. */
    public static List<Body> in(Level level) {
        if (!Services.maps.isGameLevel(level)) return List.of();
        List<Body> l = new ArrayList<>();
        if (level.isClientSide) {
            for (BodyView v : clientViews.get()) {
                Entity e = v.alive() && v.entityId() >= 0 ? level.getEntity(v.entityId()) : null;
                if (e != null) l.add(body(v, e));
            }
        } else for (Participant p : Services.game.all()) {
            Entity e = active(p) ? p.body() : null;
            if (e != null && e.level() == level && !e.isRemoved()) l.add(body(p, e));
        }
        return l;
    }

    /** Collision of locked block forms, exactly as if the blocks stood there, and of scenery meshes, added to what vanilla found. */
    public static List<VoxelShape> collisions(Level level, Entity mover, AABB box, List<VoxelShape> base) {
        if (!Services.maps.isGameLevel(level) || box.getSize() < 1.0E-7) return base;
        List<VoxelShape> out = Ropes.collisions(level, mover, box);
        CollisionContext ctx = null;
        if (level.isClientSide) {
            for (BodyView v : clientViews.get()) {
                if (!v.alive() || !v.gridBlock() || mover != null && mover.getId() == v.entityId()) continue;
                if (!near(v.appearance(), v.lock().get().cell(), box) || level.getEntity(v.entityId()) == null) continue;
                if (ctx == null) ctx = mover == null ? CollisionContext.empty() : CollisionContext.of(mover);
                out = collect(v.appearance(), v.lock().get().cell(), box, ctx, out);
            }
        } else for (Participant p : Services.game.all()) {
            if (p.lock.isEmpty() || p.lock.get().sunk() != null || p.appearance.kind() != Appearance.Kind.BLOCK || !near(p.appearance, p.lock.get().cell(), box) || !active(p)) continue;
            Entity e = p.body();
            if (e == null || e == mover || e.level() != level) continue;
            if (ctx == null) ctx = mover == null ? CollisionContext.empty() : CollisionContext.of(mover);
            out = collect(p.appearance, p.lock.get().cell(), box, ctx, out);
        }
        List<AABB> meshes = Services.maps.solids(level, box);
        if (!meshes.isEmpty()) { if (out == null) out = new ArrayList<>(); for (AABB b : meshes) out.add(Shapes.create(b)); }
        if (out == null) return base;
        out.addAll(base);
        return out;
    }

    /** Collision may stand half a block above the outline (fences) and a random offset aside. */
    private static boolean near(Appearance a, BlockPos cell, AABB box) {
        AABB b = FormShape.of(a).bounds;
        double x = cell.getX() + 0.5, y = cell.getY(), z = cell.getZ() + 0.5;
        return box.maxX > x + b.minX - 0.6 && box.minX < x + b.maxX + 0.6 && box.maxY > y + b.minY - 0.6 && box.minY < y + b.maxY + 0.6 && box.maxZ > z + b.minZ - 0.6 && box.minZ < z + b.maxZ + 0.6;
    }

    static List<VoxelShape> collect(Appearance a, BlockPos cell, AABB box, CollisionContext ctx, List<VoxelShape> out) {
        for (Appearance.Part part : a.parts()) {
            VoxelShape s = FormShape.collision(part.state(), cell.offset(part.offset()), ctx);
            // the shape itself has to be touched, not its bounding box: who stands on the lower step of a stair collides with nothing
            if (s.isEmpty() || !s.bounds().inflate(1e-7).intersects(box) || !Shapes.joinIsNotEmpty(s, Shapes.create(box.inflate(1e-7)), BooleanOp.AND)) continue;
            if (out == null) out = new ArrayList<>();
            out.add(s);
        }
        return out;
    }

    // ---- where a form stands ----

    /** Where a sunk body is drawn while it slides; the client half puts a smooth one here. */
    public interface Glide { Vec3 origin(Entity e, Lock.Sunk s, float partial); }
    public static volatile Glide glide = (e, s, partial) -> s.origin();

    static Vec3 origin(Entity e, Appearance a, Lock lock, float partial) {
        if (lock != null && lock.sunk() != null) return e.level().isClientSide ? glide.origin(e, lock.sunk(), partial) : lock.sunk().origin();
        if (a.kind() != Appearance.Kind.BLOCK) return e.getPosition(partial);
        return lock != null ? Vec3.atBottomCenterOf(lock.cell()) : e.getPosition(partial).add(FormShape.turn(FormShape.of(a).rest, yaw(e, a, null, partial)));
    }

    static float yaw(Entity e, Appearance a, Lock lock, float partial) {
        if (a.kind() == Appearance.Kind.BLOCK) return lock != null ? 0 : Mth.wrapDegrees(bodyYaw(e, partial) - a.baseYaw());
        return lock != null ? lock.turns() * 90 : bodyYaw(e, partial);
    }

    /** Stand-ins are not living entities but answer the same question. */
    static float bodyYaw(Entity e, float partial) { return e instanceof LivingEntity l ? Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : e.getVisualRotationYInDegrees(); }

    // ---- keeping entity dimensions in step ----

    /** By identity: an integrated server's player and the client's share an id and would be equal. */
    private static final Set<Entity> RESIZED = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

    /** Applies the dimensions of the current form, and puts vanilla ones back once the entity stops being a participant. */
    public static void refresh(Entity e) {
        Body b = of(e);
        if (b == null) { if (RESIZED.remove(e)) e.refreshDimensions(); return; }
        RESIZED.add(e);
        EntityDimensions d = b.dims();
        if (e.getBbWidth() != d.width() || e.getBbHeight() != d.height() || e.getEyeHeight() != d.eyeHeight()) e.refreshDimensions();
    }

    /** Vanilla asks for the size whenever it recomputes it. */
    static void size(EntityEvent.Size e) {
        if (!RESIZED.contains(e.getEntity())) return;
        Body b = of(e.getEntity());
        if (b != null) e.setNewSize(b.dims());
    }
}
