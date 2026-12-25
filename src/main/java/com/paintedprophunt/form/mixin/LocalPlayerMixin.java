package com.paintedprophunt.form.mixin;

import com.paintedprophunt.form.Bodies;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vanilla would make a form crouch, and crawl along, under every low ceiling. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = {"isCrouching", "isMovingSlowly"}, at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$upright(CallbackInfoReturnable<Boolean> ci) { if (Bodies.of((LocalPlayer) (Object) this) != null) ci.setReturnValue(false); }
}
