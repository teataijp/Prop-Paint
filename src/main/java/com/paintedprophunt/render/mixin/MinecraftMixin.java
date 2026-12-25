package com.paintedprophunt.render.mixin;

import com.paintedprophunt.render.client.Bodies;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Participants never glow for vanilla's reasons (spectral arrows, the spectator key), only as teammates the host lets hiders see. */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void pph$glow(Entity e, CallbackInfoReturnable<Boolean> ci) { if (Bodies.participant(e)) ci.setReturnValue(Bodies.glows(e)); }
}
