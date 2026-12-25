package com.paintedprophunt.seeker;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.FormService;
import com.paintedprophunt.api.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * What stops a bullet, on either side:
 * - every visible block a body would bump into (walls, glass, leaves, fences, carpets, doors, lanterns, pots), by its outline;
 * - the collision boxes of scenery meshes;
 * - ordinary mobs and pictures, harmlessly;
 * - every living participant but the shooter, by the real shape of the form, flowers and buttons included.
 * It passes through whatever a player walks through (real flowers, grass, signs, buttons, torches, rails, fluids) and through invisible limits.
 */
public record WorldScene(Level level, Entity shooter) implements Ballistics.Scene {
    @Override public Ballistics.Impact first(Vec3 from, Vec3 to) {
        Vec3 block = block(from, to), end = block == null ? to : block;
        FormService.Hit h = Services.forms.trace(level, from, end, v -> v.alive() && v.entityId() != shooter.getId());
        if (h != null) end = h.point();
        AABB way = new AABB(from, end).inflate(1);
        EntityHitResult e = ProjectileUtil.getEntityHitResult(level, shooter, from, end, way, WorldScene::obstacle, 0);
        if (e != null) return new Ballistics.Impact(onBox(e.getEntity(), from, end), null);
        return h != null ? new Ballistics.Impact(end, h) : block != null ? new Ballistics.Impact(block, null) : null;
    }

    /**
     * What a barrel visibly bumps into: blocks, and forms that imitate solid blocks. A disguise as a flower or a cow is left out on purpose,
     * because the rifle does not mind real ones and must not give the false ones away.
     */
    Ballistics.Impact scenery(Vec3 from, Vec3 to) {
        Vec3 block = block(from, to);
        FormService.Hit h = Services.forms.trace(level, from, block == null ? to : block, v -> v.livingHider() && !v.sunk() && v.appearance().kind() == Appearance.Kind.BLOCK && solid(v.appearance()));
        return h != null ? new Ballistics.Impact(h.point(), h) : block != null ? new Ballistics.Impact(block, null) : null;
    }
    private static boolean solid(Appearance a) { return !a.anchor().getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty(); }
    /** 0: the barrel is free, 1: no room for it at all. */
    public float blocked(Vec3 eye, float yaw, float pitch, boolean prone) { return Ballistics.blocked(this::scenery, eye, yaw, pitch, prone); }

    private static Vec3 onBox(Entity e, Vec3 from, Vec3 to) { return e.getBoundingBox().clip(from, to).orElse(from); }

    private static boolean obstacle(Entity e) {
        return !e.isSpectator() && e.isPickable() && !e.isInvisible() && e.getType() != EntityType.INTERACTION && BodyView.of(e) == null
                && !BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("ragdollified");
    }

    private Vec3 block(Vec3 from, Vec3 to) {
        Vec3 b = cell(from, to);
        var mesh = Services.maps.solidHit(level, from, b == null ? to : b);
        return mesh == null ? b : mesh.point();
    }
    private Vec3 cell(Vec3 from, Vec3 to) {
        return BlockGetter.traverseBlocks(from, to, this, (s, p) -> {
            // Never loads a chunk: beyond the built area there is nothing.
            if (!level.hasChunk(p.getX() >> 4, p.getZ() >> 4)) return null;
            VoxelShape shape = stops(level.getBlockState(p), level, p);
            if (shape.isEmpty()) return null;
            BlockHitResult h = shape.clip(from, to, p);
            return h == null ? null : h.getLocation();
        }, s -> null);
    }

    static VoxelShape stops(BlockState s, BlockGetter level, BlockPos p) {
        if (s.isAir() || s.getRenderShape() == RenderShape.INVISIBLE) return Shapes.empty();
        if (s.is(Blocks.POWDER_SNOW)) return Shapes.block();
        return s.getCollisionShape(level, p, CollisionContext.empty()).isEmpty() ? Shapes.empty() : s.getShape(level, p, CollisionContext.empty());
    }
}
