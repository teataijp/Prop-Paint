package com.paintedprophunt.form.mixin;

import com.paintedprophunt.form.Bodies;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;

/** Level inherits this query; the override adds locked disguises for movement, fit checks and the server's movement validation alike. */
@Mixin(Level.class)
public abstract class LevelMixin implements LevelAccessor {
    @Override public List<VoxelShape> getEntityCollisions(Entity e, AABB box) { return Bodies.collisions((Level) (Object) this, e, box, LevelAccessor.super.getEntityCollisions(e, box)); }
}
