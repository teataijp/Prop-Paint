package com.paintedprophunt.scenery.mixin;

import com.paintedprophunt.scenery.client.SceneryClient;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientChunkCache.class)
abstract class ClientChunkCacheMixin {
    @Shadow @Final ClientLevel level;
    @Inject(method = "onLightUpdate", at = @At("HEAD"))
    private void pph$light(LightLayer layer, SectionPos p, CallbackInfo ci) { SceneryClient.changed(level, p.x(), p.y(), p.z()); }
}
