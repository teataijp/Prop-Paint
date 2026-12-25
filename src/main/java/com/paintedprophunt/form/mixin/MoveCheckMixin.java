package com.paintedprophunt.form.mixin;

import com.paintedprophunt.api.Services;
import com.paintedprophunt.form.Bodies;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class MoveCheckMixin {
    @Shadow public ServerPlayer player;

    /** A locked body looks around but does not move, whatever is still under way from its client. After vanilla's own checks for bad values and open teleports. */
    @Inject(method = "handleMovePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;clampHorizontal(D)D", ordinal = 0), cancellable = true)
    private void paintedprophunt$locked(ServerboundMovePlayerPacket p, CallbackInfo ci) {
        Bodies.Body b = Bodies.of(player);
        if (b == null || b.lock() == null) return;
        player.setYRot(Mth.wrapDegrees(p.getYRot(player.getYRot())));
        player.setXRot(Mth.clamp(Mth.wrapDegrees(p.getXRot(player.getXRot())), -90, 90));
        ci.cancel();
    }

    /** Standing on a disguise in mid-air, or being one under a ceiling, is not flying. Neither is standing on a mesh, for anybody. */
    @Inject(method = "noBlocksAround", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$notFloating(Entity e, CallbackInfoReturnable<Boolean> ci) {
        if (Bodies.of(e) != null || !Services.maps.solids(e.level(), e.getBoundingBox().inflate(0.0625).expandTowards(0, -0.55, 0)).isEmpty()) ci.setReturnValue(false);
    }
}
