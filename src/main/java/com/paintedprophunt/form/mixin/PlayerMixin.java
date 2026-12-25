package com.paintedprophunt.form.mixin;

import com.paintedprophunt.form.Bodies;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No sneaking, crawling, swimming or gliding for participants: their size comes from the form alone. */
@Mixin(Player.class)
public abstract class PlayerMixin {
    private boolean paintedprophunt$in() { return Bodies.of((Player) (Object) this) != null; }

    @Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$pose(CallbackInfo ci) { if (paintedprophunt$in()) { ((Player) (Object) this).setPose(Pose.STANDING); ci.cancel(); } }

    @Inject(method = "updateSwimming", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$swim(CallbackInfo ci) { if (paintedprophunt$in()) { ((Player) (Object) this).setSwimming(false); ci.cancel(); } }

    @Inject(method = "tryToStartFallFlying", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$glide(CallbackInfoReturnable<Boolean> ci) { if (paintedprophunt$in()) ci.setReturnValue(false); }

    @Inject(method = "isStayingOnGroundSurface", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$edge(CallbackInfoReturnable<Boolean> ci) { if (paintedprophunt$in()) ci.setReturnValue(false); }
}
