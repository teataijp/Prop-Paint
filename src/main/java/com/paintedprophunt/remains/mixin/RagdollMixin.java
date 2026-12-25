package com.paintedprophunt.remains.mixin;

import com.paintedprophunt.remains.client.Rag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Remains are scenery: walking into one does not wake or push it. Everybody else's ragdolls stay as they are. */
@Pseudo
@Mixin(targets = "com.raiiiden.ragdollified.client.ClientRagdoll", remap = false)
abstract class RagdollMixin {
    @Shadow(remap = false) public abstract int getId();

    @Inject(method = "playerWalkingInto", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void paintedprophunt$noTouch(CallbackInfoReturnable<Boolean> cir) { if (Rag.ours(getId())) cir.setReturnValue(false); }

    @Inject(method = "applyPlayerCollisions", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void paintedprophunt$noPush(CallbackInfo ci) { if (Rag.ours(getId())) ci.cancel(); }
}
