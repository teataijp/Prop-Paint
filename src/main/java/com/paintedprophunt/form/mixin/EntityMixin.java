package com.paintedprophunt.form.mixin;

import com.paintedprophunt.form.Bodies;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityMixin {
    /** Nothing moves a locked body: no gravity, piston, current or shove. */
    @Inject(method = "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$locked(MoverType type, Vec3 by, CallbackInfo ci) {
        Bodies.Body b = Bodies.of((Entity) (Object) this);
        if (b != null && b.lock() != null) { ((Entity) (Object) this).setDeltaMovement(Vec3.ZERO); ci.cancel(); }
    }
}
