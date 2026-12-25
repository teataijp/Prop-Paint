package com.paintedprophunt.seeker.mixin;

import com.paintedprophunt.seeker.client.SeekerClient;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lying down there is one speed: no sprint, no hop up a ledge. */
@Mixin(LocalPlayer.class)
abstract class CrawlMixin {
    @Inject(method = "canStartSprinting", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$crawl(CallbackInfoReturnable<Boolean> ci) { if (SeekerClient.lying((LocalPlayer) (Object) this)) ci.setReturnValue(false); }

    @Inject(method = "updateAutoJump", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$noHop(float x, float z, CallbackInfo ci) { if (SeekerClient.lying((LocalPlayer) (Object) this)) ci.cancel(); }
}
