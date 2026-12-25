package com.paintedprophunt.scenery.mixin;

import com.raiiiden.ragdollified.client.ClientPhysicsWorld;
import com.raiiiden.ragdollified.physics.PhysicsBody;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Pseudo
@Mixin(value = ClientPhysicsWorld.BuiltBlockCollisionGeometry.class, remap = false)
public interface RagdollGeometryAccessor { @Accessor(value = "bodies", remap = false) List<PhysicsBody> pph$bodies(); }
