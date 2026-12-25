package com.paintedprophunt.form.mixin;

import com.paintedprophunt.form.Bodies;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    /** Participants neither push nor get pushed, or a crowd would find hiders by bumping. */
    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$unpushable(CallbackInfoReturnable<Boolean> ci) { if (Bodies.of((LivingEntity) (Object) this) != null) ci.setReturnValue(false); }

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$pushNobody(CallbackInfo ci) { if (Bodies.of((LivingEntity) (Object) this) != null) ci.cancel(); }

    /** Gravity must not add up while locked. */
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$locked(Vec3 input, CallbackInfo ci) {
        Bodies.Body b = Bodies.of((LivingEntity) (Object) this);
        if (b != null && b.lock() != null) { ((LivingEntity) (Object) this).setDeltaMovement(Vec3.ZERO); ci.cancel(); }
    }
}
