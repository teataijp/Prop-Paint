package com.paintedprophunt.camera.mixin;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Services;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Both sides: a locked body never turns with the view, an unlocked block turns with it exactly. Mobs and humanoids keep the ordinary lag. */
@Mixin(LivingEntity.class)
abstract class BodyTurnMixin {
    @Inject(method = "tickHeadTurn", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$turn(float yaw, float walk, CallbackInfoReturnable<Float> cir) {
        if (!((Object) this instanceof Player p) || !Services.maps.isGameLevel(p.level())) return;
        BodyView v = BodyView.of(p);
        if (v == null || !v.alive()) return;
        if (v.lock().isEmpty()) { if (v.appearance().kind() != Appearance.Kind.BLOCK) return; p.yBodyRot = p.getYRot(); }
        cir.setReturnValue(walk);
    }
}
