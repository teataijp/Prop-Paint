package com.paintedprophunt.form.mixin;

import com.paintedprophunt.form.Bodies;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(Entity.class)
public abstract class EntityMixin {
    /**
     * Stepping up looks at a taller box than the one the entity collisions were asked for. Blocks are looked up again for it, so disguises are too;
     * otherwise somebody could step into a disguise that hangs just above.
     */
    @ModifyVariable(method = "collectColliders", at = @At("HEAD"), argsOnly = true)
    private static List<VoxelShape> paintedprophunt$step(List<VoxelShape> found, Entity e, Level level, List<VoxelShape> same, AABB box) { return Bodies.collisions(level, e, box, found); }

    /** Nothing moves a locked body: no gravity, piston, current or shove. */
    @Inject(method = "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$locked(MoverType type, Vec3 by, CallbackInfo ci) {
        Bodies.Body b = Bodies.of((Entity) (Object) this);
        if (b != null && b.lock() != null) { ((Entity) (Object) this).setDeltaMovement(Vec3.ZERO); ci.cancel(); }
    }
}
