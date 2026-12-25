package com.paintedprophunt.game.mixin;

import com.paintedprophunt.game.Engine;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** In spectator mode vanilla would put the camera inside the clicked entity without any cancellable event. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerAttackMixin {
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$noAttack(Entity target, CallbackInfo ci) { if (Engine.INSTANCE.guarded((ServerPlayer) (Object) this)) ci.cancel(); }
}
