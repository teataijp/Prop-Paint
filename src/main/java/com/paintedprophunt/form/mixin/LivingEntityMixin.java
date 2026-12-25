package com.paintedprophunt.form.mixin;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.form.Bodies;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Shadow public float yBodyRot;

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

    /** Moving block forms turn with the look, without the lag of a walking body. A locked mob or humanoid faces its quarter turn, wherever its owner looks. */
    @Inject(method = "tickHeadTurn", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$bodyYaw(float to, float walk, CallbackInfoReturnable<Float> ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        Bodies.Body b = Bodies.of(self);
        if (b == null || b.look().kind() != Appearance.Kind.BLOCK && b.lock() == null) return;
        yBodyRot = b.look().kind() == Appearance.Kind.BLOCK ? self.getYHeadRot() : b.lock().turns() * 90;
        ci.setReturnValue(walk);
    }
}
