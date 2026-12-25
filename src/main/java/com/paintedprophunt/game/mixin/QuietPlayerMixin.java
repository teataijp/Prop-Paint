package com.paintedprophunt.game.mixin;

import com.paintedprophunt.api.BodyView;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moving hiders step, splash and land as audibly as anybody. A locked one is a thing and makes no sound at all, not even for itself. Taunts do not come this way. */
@Mixin(Player.class)
abstract class QuietPlayerMixin {
    @Inject(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$silent(SoundEvent s, float volume, float pitch, CallbackInfo ci) {
        Player me = (Player) (Object) this;
        BodyView v = BodyView.of(me);
        if (v != null && v.livingHider() && v.lock().isPresent()) ci.cancel();
    }
}
