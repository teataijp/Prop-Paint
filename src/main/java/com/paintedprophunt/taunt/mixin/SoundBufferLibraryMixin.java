package com.paintedprophunt.taunt.mixin;

import com.mojang.blaze3d.audio.SoundBuffer;
import com.paintedprophunt.taunt.client.TauntSound;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** The host's clips are no resource files: their samples come from memory the first time, and from vanilla's own cache afterwards. */
@Mixin(SoundBufferLibrary.class)
abstract class SoundBufferLibraryMixin {
    @Shadow @Final private Map<ResourceLocation, CompletableFuture<SoundBuffer>> cache;

    @Inject(method = "getCompleteBuffer", at = @At("HEAD"))
    private void paintedprophunt$fromMemory(ResourceLocation path, CallbackInfoReturnable<CompletableFuture<SoundBuffer>> cir) {
        if (!TauntSound.isClip(path) || cache.containsKey(path)) return;
        SoundBuffer b = TauntSound.buffer(path);
        if (b != null) cache.put(path, CompletableFuture.completedFuture(b));
    }
}
