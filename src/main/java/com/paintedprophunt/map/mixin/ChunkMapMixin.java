package com.paintedprophunt.map.mixin;

import com.paintedprophunt.map.Dims;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Game levels are never written to disk: they are rebuilt from the package, so a crash cannot leave half an arena behind. */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
    @Shadow @Final private ServerLevel level;

    @Inject(method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z", at = @At("HEAD"), cancellable = true)
    private void pph$volatile(ChunkAccess c, CallbackInfoReturnable<Boolean> ci) { if (Dims.game(level)) { c.setUnsaved(false); ci.setReturnValue(false); } }
}
