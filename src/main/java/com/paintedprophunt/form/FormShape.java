package com.paintedprophunt.form;

import com.google.common.collect.MapMaker;
import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.Lock;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Physical geometry of one Appearance, the same on both sides. Frame: origin at the bottom centre of the anchor cell for blocks, at the
 * feet for everything else, unturned. Outline boxes are what can be hit; collision comes from the block itself once locked.
 */
public final class FormShape {
    /** The vanilla player model is drawn at this scale. */
    private static final double PX = 0.9375 / 16;
    public static final float HIDER = 0.5f, SEEKER = 1.5f;
    private static final EntityDimensions PRONE = size(0.6f * SEEKER, 0.6f * SEEKER, 0.4f * SEEKER);
    private static final Map<Appearance, FormShape> CACHE = new MapMaker().weakKeys().makeMap();

    /** One box of a humanoid; head boxes turn about the neck. */
    record Limb(AABB box, boolean head) {}
    static final double NECK = 24 * PX;
    private static final List<Limb> SMALL = limbs(HIDER, false), TALL = limbs(SEEKER, false), LYING = limbs(SEEKER, true);

    /** Never the Appearance itself: it is the weak key of the cache. */
    private final Appearance.Kind kind;
    /** Blocks only: outline boxes per part, without the random plant offset. */
    final List<List<AABB>> parts;
    public final AABB bounds;
    /** Unlocked blocks: position of the frame origin relative to the feet, before turning. */
    public final Vec3 rest;
    public final EntityDimensions free, locked;

    /** Cached by identity, so equal looks may be computed twice but a lookup never hashes a whole object. */
    public static FormShape of(Appearance a) {
        FormShape s = CACHE.get(a);
        if (s == null) CACHE.put(a, s = new FormShape(a));
        return s;
    }

    private FormShape(Appearance a) {
        kind = a.kind();
        switch (a.kind()) {
            case BLOCK -> {
                parts = new ArrayList<>();
                AABB all = null;
                for (Appearance.Part p : a.parts()) {
                    BlockPos o = p.offset();
                    List<AABB> l = new ArrayList<>();
                    for (AABB b : outline(p.state()).toAabbs()) l.add(b.move(o.getX() - 0.5, o.getY(), o.getZ() - 0.5));
                    for (AABB b : l) all = all == null ? b : all.minmax(b);
                    parts.add(l);
                }
                bounds = all == null ? new AABB(-0.5, 0, -0.5, 0.5, 1, 0.5) : all;
                Vec3 c = bounds.getCenter();
                rest = new Vec3(-c.x, -bounds.minY, -c.z);
                double w = Math.max(bounds.getXsize(), bounds.getZsize());
                // A hair narrower than the grid, so a cube slides through a one block gap like a player would.
                float width = (float) Math.max(0.1, w >= 0.98 ? w - 0.02 : w), h = (float) Math.max(0.0625, bounds.getYsize());
                free = size(width, h, h * 0.85f);
                locked = size(width, (float) Math.max(0.0625, bounds.maxY), (float) bounds.minY + h * 0.85f);
            }
            case ENTITY -> {
                CompoundTag t = a.visual();
                if (a.picture()) {
                    // Wide as it is, somebody has to carry the board through doors: the body in the middle is no wider than a player. Hits use the board itself.
                    double w = a.pictureW() / 2.0, h = a.pictureH();
                    free = size(0.6f, (float) h, (float) h * 0.85f); locked = size(FLAT, (float) h, (float) h * 0.85f);
                    parts = List.of(); rest = Vec3.ZERO; bounds = new AABB(-w, 0, -1 / 32.0, w, h, 1 / 32.0);
                    break;
                }
                EntityDimensions d = a.entity().orElseThrow().getDimensions();
                free = locked = t.contains("W") ? size(Mth.clamp(t.getFloat("W"), 0.05f, 20), Mth.clamp(t.getFloat("H"), 0.05f, 20), Mth.clamp(t.getFloat("E"), 0.02f, 20)) : size(d.width(), d.height(), d.eyeHeight());
                parts = List.of(); rest = Vec3.ZERO; bounds = free.makeBoundingBox(Vec3.ZERO);
            }
            default -> {
                float s = a.kind() == Appearance.Kind.SEEKER ? SEEKER : HIDER;
                free = locked = size(0.6f * s, 1.8f * s, 1.62f * s);
                parts = List.of(); rest = Vec3.ZERO; bounds = free.makeBoundingBox(Vec3.ZERO);
            }
        }
    }

    private static EntityDimensions size(float w, float h, float eye) { return EntityDimensions.fixed(w, h).withEyeHeight(eye); }

    /** Width of a body that lies in or on a wall: nothing of it may reach into the blocks behind. */
    private static final float FLAT = 0.05f;

    public EntityDimensions dims(Lock lock, boolean prone) {
        return lock != null && lock.sunk() != null ? size(FLAT, locked.height(), locked.eyeHeight()) : prone && kind == Appearance.Kind.SEEKER ? PRONE : lock != null ? locked : free;
    }

    public boolean isBlock() { return kind == Appearance.Kind.BLOCK; }

    /** Outline without the position dependent offset of plants. */
    static VoxelShape outline(BlockState s) {
        try {
            VoxelShape v = s.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
            if (!v.isEmpty() && s.hasOffsetFunction() && carriesOffset(s, v)) {
                Vec3 o = s.getOffset(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                return v.move(-o.x, -o.y, -o.z);
            }
            return v;
        } catch (RuntimeException e) { return Shapes.block(); } // a modded block that insists on its world
    }

    /** Flowers move their outline with the model, tall grass does not. */
    private static boolean carriesOffset(BlockState s, VoxelShape at0) {
        for (int x = 1; x < 6; x++) {
            BlockPos p = new BlockPos(x, 0, 0);
            if (s.getOffset(EmptyBlockGetter.INSTANCE, p).equals(s.getOffset(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))) continue;
            return !s.getShape(EmptyBlockGetter.INSTANCE, p, CollisionContext.empty()).bounds().equals(at0.bounds());
        }
        return false;
    }

    /** Solid shape of a part standing at a cell, in world coordinates. */
    static VoxelShape collision(BlockState s, BlockPos at, CollisionContext who) {
        try {
            VoxelShape v = s.getCollisionShape(EmptyBlockGetter.INSTANCE, at, who);
            return v.isEmpty() ? v : v.move(at.getX(), at.getY(), at.getZ());
        } catch (RuntimeException e) { return Shapes.block().move(at.getX(), at.getY(), at.getZ()); }
    }

    /** Boxes of the standing player model, or lying on its front with the head towards where it faces. */
    static List<Limb> limbs(Appearance.Kind kind, boolean prone) { return kind == Appearance.Kind.SEEKER ? prone ? LYING : TALL : SMALL; }

    private static List<Limb> limbs(float scale, boolean prone) {
        int[][] m = {{-4, 24, -4, 4, 32, 4}, {-4, 12, -2, 4, 24, 2}, {-8, 12, -2, -4, 24, 2}, {4, 12, -2, 8, 24, 2}, {-4, 0, -2, 0, 12, 2}, {0, 0, -2, 4, 12, 2}};
        double u = PX * scale;
        List<Limb> l = new ArrayList<>();
        for (int i = 0; i < m.length; i++) {
            int[] b = m[i];
            if (i == 0 && prone) { l.add(new Limb(new AABB(-4 * u, 2 * u, -4 * u, 4 * u, 10 * u, 4 * u), false)); continue; }
            double top = 2; // lying: up becomes forward, front becomes down, everything rests on the floor
            l.add(new Limb(prone ? new AABB(b[0] * u, (top - b[5]) * u, (b[1] - 24) * u, b[3] * u, (top - b[2]) * u, (b[4] - 24) * u)
                    : new AABB(b[0] * u, b[1] * u, b[2] * u, b[3] * u, b[4] * u, b[5] * u), i == 0 && !prone));
        }
        return l;
    }

    // ---- turning ----

    /** Quarter turns clockwise from above, offsets about the anchor. */
    public static List<Appearance.Part> turned(List<Appearance.Part> parts, int k) {
        Rotation r = Rotation.values()[k & 3];
        if (r == Rotation.NONE) return parts;
        List<Appearance.Part> l = new ArrayList<>(parts.size());
        for (Appearance.Part p : parts) l.add(new Appearance.Part(p.offset().rotate(r), p.state().rotate(r), p.visual()));
        return l;
    }

    /** Frame vector to world: yaw 0 looks south, 90 west. */
    static Vec3 turn(Vec3 v, float yaw) {
        double c = Math.cos(Math.toRadians(yaw)), s = Math.sin(Math.toRadians(yaw));
        return new Vec3(v.x * c - v.z * s, v.y, v.x * s + v.z * c);
    }

    public static int quarter(float degrees) { return Math.floorMod(Math.round(degrees / 90), 4); }
}
