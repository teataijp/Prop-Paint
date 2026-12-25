package com.paintedprophunt.remains.mixin;

import com.paintedprophunt.remains.client.Rag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** This variant with an impact point is what punches use, local ones and those the server passes on. Our own launch uses the short one. */
@Pseudo
@Mixin(targets = "com.raiiiden.ragdollified.client.ClientRagdollManager", remap = false)
abstract class RagdollManagerMixin {
    @Inject(method = "enqueueImpulse(IIFFFIZDDD)V", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void paintedprophunt$noPunch(int id, int part, float x, float y, float z, int revision, boolean apply, double px, double py, double pz, CallbackInfo ci) { if (Rag.ours(id)) ci.cancel(); }
}
