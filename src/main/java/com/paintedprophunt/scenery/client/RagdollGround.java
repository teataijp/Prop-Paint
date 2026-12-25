package com.paintedprophunt.scenery.client;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.scenery.Scenery;
import com.raiiiden.ragdollified.client.ClientPhysicsWorld;
import com.raiiiden.ragdollified.config.RagdollifiedConfig;
import com.raiiiden.ragdollified.physics.PhysTransform;
import com.raiiiden.ragdollified.physics.PhysicsBody;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

import java.util.function.Function;

/** Every reference to Ragdollified's physics. The mod counts, caches and removes these bodies together with those of the block in the same cell. */
public final class RagdollGround {
    private RagdollGround() {}
    private static boolean broken;

    public static Function<BlockPos, ClientPhysicsWorld.BuiltBlockCollisionGeometry> with(ClientPhysicsWorld world, Function<BlockPos, ClientPhysicsWorld.BuiltBlockCollisionGeometry> blocks) {
        Scenery.Placed s = broken ? null : Scenery.at(world.getLevel());
        return s == null || s.solids().count() == 0 ? blocks : p -> {
            var built = blocks.apply(p);
            try { for (AABB b : s.solids().in(new AABB(p))) add(world, built, b.intersect(new AABB(p)), p.immutable()); } catch (RuntimeException | LinkageError e) { broken = true; PaintedPropHunt.LOG.warn("Ragdolls fall through scenery: {}", e.toString()); }
            return built;
        };
    }

    private static void add(ClientPhysicsWorld world, ClientPhysicsWorld.BuiltBlockCollisionGeometry built, AABB b, BlockPos cell) {
        if (b.getXsize() < .01 || b.getYsize() < .01 || b.getZsize() < .01) return;
        PhysTransform at = new PhysTransform(); at.setIdentity(); at.origin.set((float) b.getCenter().x, (float) b.getCenter().y, (float) b.getCenter().z);
        PhysicsBody body = world.getPhysics().createStaticBody(world.internedBoxShape((float) b.getXsize() / 2, (float) b.getYsize() / 2, (float) b.getZsize() / 2), at);
        if (body == null) return;
        body.setFriction(((Number) RagdollifiedConfig.get(RagdollifiedConfig.FRICTION)).floatValue()); body.setRestitution(0); body.setUserPointer(cell);
        world.getPhysics().addBody(body); ((com.paintedprophunt.scenery.mixin.RagdollGeometryAccessor) (Object) built).pph$bodies().add(body);
    }
}
