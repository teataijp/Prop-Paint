package com.paintedprophunt.game.mixin;

import com.paintedprophunt.api.BodyView;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The server sends a cloud of block crumbs and a thud for every long fall. Not for hiders. */
@Mixin(LivingEntity.class)
abstract class QuietLandingMixin {
    /** A click would be sent to everybody as a swing of the arm. */
    @Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Z)V", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$noSwing(net.minecraft.world.InteractionHand hand, boolean self, CallbackInfo ci) {
        LivingEntity me = (LivingEntity) (Object) this;
        if (!(me instanceof Player) || me.level().isClientSide) return;
        BodyView v = BodyView.of(me);
        if (v != null && v.livingHider()) ci.cancel();
    }

    @Inject(method = "checkFallDamage", at = @At("HEAD"))
    private void paintedprophunt$softLanding(double dy, boolean ground, BlockState on, BlockPos at, CallbackInfo ci) {
        LivingEntity me = (LivingEntity) (Object) this;
        if (!ground || me.fallDistance <= 0 || !(me instanceof Player)) return;
        BodyView v = BodyView.of(me);
        if (v != null && v.livingHider()) me.fallDistance = 0;
    }
}
