package com.paintedprophunt.game.mixin;

import com.paintedprophunt.api.BodyView;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Dust under running feet and splashes are made by every client for every player it sees; a furnace has neither. */
@Mixin(Entity.class)
abstract class QuietEntityMixin {
    private boolean paintedprophunt$hides() { BodyView v = BodyView.of((Entity) (Object) this); return v != null && v.livingHider(); }

    @Inject(method = "canSpawnSprintParticle", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$noDust(CallbackInfoReturnable<Boolean> ci) { if (paintedprophunt$hides()) ci.setReturnValue(false); }

    /** Shift (1) and sprint (3) keys would be broadcast as entity flags. Shift means: about to lock. */
    @Inject(method = "setSharedFlag", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$noKeys(int flag, boolean on, CallbackInfo ci) {
        if (on && (flag == 1 || flag == 3) && (Object) this instanceof net.minecraft.server.level.ServerPlayer p && p.connection != null && paintedprophunt$hides()) ci.cancel();
    }

    /** The splash is heard but not seen. */
    @Redirect(method = "doWaterSplashEffect", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void paintedprophunt$noSplash(Level level, ParticleOptions o, double x, double y, double z, double dx, double dy, double dz) {
        if (!paintedprophunt$hides()) level.addParticle(o, x, y, z, dx, dy, dz);
    }
}
