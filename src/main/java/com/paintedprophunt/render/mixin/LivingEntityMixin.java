package com.paintedprophunt.render.mixin;

import com.paintedprophunt.render.client.Bodies;
import com.paintedprophunt.render.client.Dummies;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Client only. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    /** The vanilla crosshair would react to a hidden player (attack indicator, debug target line). */
    @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void pph$pick(CallbackInfoReturnable<Boolean> ci) {
        Entity e = (Entity) (Object) this; if (e.level().isClientSide && Bodies.participant(e)) ci.setReturnValue(false);
    }
    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void pph$dummy(CallbackInfo ci) { if (Dummies.ticking(((Entity) (Object) this).level())) ci.cancel(); }
}
