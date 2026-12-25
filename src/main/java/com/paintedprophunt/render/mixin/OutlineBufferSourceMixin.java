package com.paintedprophunt.render.mixin;

import com.paintedprophunt.render.client.Glow;
import net.minecraft.client.renderer.OutlineBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(OutlineBufferSource.class)
public abstract class OutlineBufferSourceMixin {
    @Inject(method = "endOutlineBatch", at = @At("HEAD"))
    private void pph$flush(CallbackInfo ci) { Glow.flush(); }
}
