package com.paintedprophunt.editor.mixin;

import com.paintedprophunt.editor.client.EditorClient;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla passes on one movement per frame. A stroke needs all of them, or curves turn into corners at low frame rates. */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Shadow private double xpos;
    @Shadow private double ypos;
    @Inject(method = "onMove", at = @At("TAIL"))
    private void paintedprophunt$stroke(long window, double x, double y, CallbackInfo ci) { EditorClient.moved(xpos, ypos); }
}
