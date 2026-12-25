package com.paintedprophunt.game.mixin;

import com.paintedprophunt.game.Engine;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundTeleportToEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A following spectator's server position is the followed body, so the client's own idea of it is ignored. The vanilla spectator menu may not jump to anyone. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class SpectatorPacketsMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "handleMovePlayer", cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V"))
    private void paintedprophunt$followed(ServerboundMovePlayerPacket packet, CallbackInfo ci) { if (Engine.INSTANCE.following(player)) ci.cancel(); }

    @Inject(method = "handleTeleportToEntityPacket", cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V"))
    private void paintedprophunt$noJump(ServerboundTeleportToEntityPacket packet, CallbackInfo ci) { if (Engine.INSTANCE.guarded(player)) ci.cancel(); }
}
