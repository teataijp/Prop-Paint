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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Game levels are never written to disk: they are rebuilt from the package, so a crash cannot leave half an arena behind. */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
    @Shadow @Final private ServerLevel level;
    @Shadow @Final private it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<net.minecraft.server.level.ChunkHolder> pendingUnloads;

    /**
     * Vanilla bug, in every level: a chunk that is wanted again while it unloads goes back into use, but its unload job stays queued and queues
     * itself again for as long as the chunk is being made. MinecraftServer.stopServer drains that queue without a time limit, so the server thread
     * never gets to the work the chunk waits for, and "Save and quit" hangs forever. The job has nothing left to do once its chunk is no longer
     * waiting to be unloaded; a later unload starts its own.
     */
    @Inject(method = "scheduleUnload", at = @At("HEAD"), cancellable = true)
    private void pph$revived(long pos, net.minecraft.server.level.ChunkHolder holder, CallbackInfo ci) { if (pendingUnloads.get(pos) != holder) ci.cancel(); }

    @Inject(method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z", at = @At("HEAD"), cancellable = true)
    private void pph$volatile(ChunkAccess c, CallbackInfoReturnable<Boolean> ci) { if (Dims.game(level)) { c.setUnsaved(false); ci.setReturnValue(false); } }
}
