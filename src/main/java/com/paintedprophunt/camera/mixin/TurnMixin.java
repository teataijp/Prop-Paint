package com.paintedprophunt.camera.mixin;

import com.paintedprophunt.camera.client.Director;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only MouseHandler calls turn. A spectator's orbit and the editor take the movement before the player does. */
@Mixin(Entity.class)
abstract class TurnMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$turn(double dx, double dy, CallbackInfo ci) { if ((Object) this instanceof LocalPlayer && Director.turn(dx, dy)) ci.cancel(); }
}
