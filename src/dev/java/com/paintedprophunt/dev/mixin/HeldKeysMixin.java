package com.paintedprophunt.dev.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.paintedprophunt.dev.client.ClientRunner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Code that polls the keyboard (Screen.hasControlDown and friends) sees the keys a tour holds. */
@Mixin(InputConstants.class)
abstract class HeldKeysMixin {
    @Inject(method = "isKeyDown", at = @At("HEAD"), cancellable = true)
    private static void held(long window, int key, CallbackInfoReturnable<Boolean> cir) { if (ClientRunner.HELD.contains(key)) cir.setReturnValue(true); }
}
