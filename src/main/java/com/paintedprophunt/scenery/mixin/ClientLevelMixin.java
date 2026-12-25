package com.paintedprophunt.scenery.mixin;

import com.paintedprophunt.scenery.client.SceneryClient;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sections whose blocks or light arrive or change. In the level itself, because Sodium replaces what the renderer does with them. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
    @Inject(method = "setSectionDirtyWithNeighbors", at = @At("HEAD"))
    private void pph$section(int x, int y, int z, CallbackInfo ci) { SceneryClient.changed((ClientLevel) (Object) this, x, y, z); }
    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void pph$block(BlockPos p, BlockState from, BlockState to, int flags, CallbackInfo ci) { SceneryClient.changed((ClientLevel) (Object) this, p.getX() >> 4, p.getY() >> 4, p.getZ() >> 4); }
}
