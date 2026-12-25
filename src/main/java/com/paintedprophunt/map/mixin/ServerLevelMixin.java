package com.paintedprophunt.map.mixin;

import com.paintedprophunt.map.Dims;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The build stands still: no weather, no scheduled, random or block entity ticks, no neighbour updates in the game levels. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    private boolean pph$game() { return Dims.game((Level) (Object) this); }

    @Inject(method = "advanceWeatherCycle", at = @At("HEAD"), cancellable = true)
    private void pph$weather(CallbackInfo ci) { if (pph$game()) ci.cancel(); }

    @Inject(method = "shouldTickBlocksAt(J)Z", at = @At("HEAD"), cancellable = true)
    private void pph$ticks(long chunk, CallbackInfoReturnable<Boolean> ci) { if (pph$game()) ci.setReturnValue(false); }

    @Inject(method = "updateNeighborsAt", at = @At("HEAD"), cancellable = true)
    private void pph$around(BlockPos p, Block b, CallbackInfo ci) { if (pph$game()) ci.cancel(); }

    @Inject(method = "updateNeighborsAtExceptFromFacing", at = @At("HEAD"), cancellable = true)
    private void pph$except(BlockPos p, Block b, Direction d, CallbackInfo ci) { if (pph$game()) ci.cancel(); }

    @Inject(method = "neighborChanged(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/BlockPos;)V", at = @At("HEAD"), cancellable = true)
    private void pph$one(BlockPos p, Block b, BlockPos from, CallbackInfo ci) { if (pph$game()) ci.cancel(); }

    @Inject(method = "neighborChanged(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/BlockPos;Z)V", at = @At("HEAD"), cancellable = true)
    private void pph$state(BlockState s, BlockPos p, Block b, BlockPos from, boolean moved, CallbackInfo ci) { if (pph$game()) ci.cancel(); }
}
