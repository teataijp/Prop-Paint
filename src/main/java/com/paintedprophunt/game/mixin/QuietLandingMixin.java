package com.paintedprophunt.game.mixin;

import com.paintedprophunt.api.BodyView;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The server sends a cloud of block crumbs for every long fall. A hider's thud stays, the cloud does not. */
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

    /** Answering "effects already made" skips vanilla's own cloud; the fall itself, and its sound, go on. */
    @Redirect(method = "checkFallDamage", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;addLandingEffects(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/LivingEntity;I)Z"))
    private boolean paintedprophunt$noCrumbs(BlockState on, ServerLevel level, BlockPos at, BlockState same, LivingEntity me, int count) {
        BodyView v = me instanceof Player ? BodyView.of(me) : null;
        return v != null && v.livingHider() || on.addLandingEffects(level, at, same, me, count);
    }
}
