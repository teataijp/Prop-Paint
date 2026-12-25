package com.paintedprophunt.camera.mixin;

import com.paintedprophunt.camera.client.Keys;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Our keys replace the vanilla ones they overlap (F, for one), so the controls screen must not mark them as clashes. */
@Mixin(KeyMapping.class)
abstract class KeyMappingMixin {
    @Inject(method = "same", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$separate(KeyMapping other, CallbackInfoReturnable<Boolean> cir) {
        if (Keys.isOurs((KeyMapping) (Object) this) != Keys.isOurs(other)) cir.setReturnValue(false);
    }
}
