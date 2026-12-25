package com.paintedprophunt.game.mixin;

import com.paintedprophunt.api.BodyView;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Steps, swimming and the like of a hider are not sent to anybody; their own client still plays them. Taunts do not come this way. */
@Mixin(Player.class)
abstract class QuietPlayerMixin {
    @Inject(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$silent(SoundEvent s, float volume, float pitch, CallbackInfo ci) {
        Player me = (Player) (Object) this;
        if (me.level().isClientSide) return;
        BodyView v = BodyView.of(me);
        if (v != null && v.livingHider()) ci.cancel();
    }
}
