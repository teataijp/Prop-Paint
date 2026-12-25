package com.paintedprophunt.camera.mixin;

import com.paintedprophunt.camera.client.Controls;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    /** Never cancels, so other mods hooked into this method keep working. */
    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void paintedprophunt$keys(CallbackInfo ci) { Controls.beforeVanillaKeys((Minecraft) (Object) this); }
}
