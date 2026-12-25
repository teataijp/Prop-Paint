package com.paintedprophunt.camera.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.paintedprophunt.camera.client.Director;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GameRenderer.class, priority = 1500)
abstract class GameRendererMixin {
    @Shadow @Final Minecraft minecraft;
    @Unique private boolean paintedprophunt$hand;

    /** After vanilla and Zarith have picked. */
    @Inject(method = "pick(F)V", at = @At("TAIL"))
    private void paintedprophunt$pick(float partial, CallbackInfo ci) { Director.afterPick(minecraft, partial); }

    @Inject(method = "renderItemInHand", at = @At("HEAD"))
    private void paintedprophunt$handOn(Camera camera, float partial, Matrix4f pose, CallbackInfo ci) { paintedprophunt$hand = true; }
    @Inject(method = "renderItemInHand", at = @At("RETURN"))
    private void paintedprophunt$handOff(Camera camera, float partial, Matrix4f pose, CallbackInfo ci) { paintedprophunt$hand = false; }

    /** Bobbing shifts the world under the crosshair and dips tiny eyes into the floor. Only the held rifle keeps it. */
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void paintedprophunt$steady(PoseStack pose, float partial, CallbackInfo ci) { if (!paintedprophunt$hand && Director.active()) ci.cancel(); }
}
