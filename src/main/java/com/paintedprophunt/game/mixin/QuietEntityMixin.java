package com.paintedprophunt.game.mixin;

import com.paintedprophunt.api.BodyView;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Dust under running feet and splashes are made by every client for every player it sees; a furnace has neither. */
@Mixin(Entity.class)
abstract class QuietEntityMixin {
    private boolean paintedprophunt$hides() { BodyView v = BodyView.of((Entity) (Object) this); return v != null && v.livingHider(); }

    @Inject(method = "canSpawnSprintParticle", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$noDust(CallbackInfoReturnable<Boolean> ci) { if (paintedprophunt$hides()) ci.setReturnValue(false); }

    @Inject(method = "doWaterSplashEffect", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$noSplash(CallbackInfo ci) { if (paintedprophunt$hides()) ci.cancel(); }
}
