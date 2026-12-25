package com.paintedprophunt.scenery.mixin;

import com.paintedprophunt.scenery.client.RagdollGround;
import com.raiiiden.ragdollified.client.ClientPhysicsWorld;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.function.Function;

/** Bodies fall onto meshes as they fall onto blocks: the mod asks cell by cell for solid shapes, and gets the boxes of our meshes in that cell as well. */
@Pseudo
@Mixin(value = ClientPhysicsWorld.class, remap = false)
abstract class RagdollGroundMixin {
    @ModifyVariable(method = "getOrCreateCollisionGeometry", at = @At("HEAD"), argsOnly = true, require = 0, remap = false)
    private Function<BlockPos, ClientPhysicsWorld.BuiltBlockCollisionGeometry> paintedprophunt$meshes(Function<BlockPos, ClientPhysicsWorld.BuiltBlockCollisionGeometry> blocks) { return RagdollGround.with((ClientPhysicsWorld) (Object) this, blocks); }
}
