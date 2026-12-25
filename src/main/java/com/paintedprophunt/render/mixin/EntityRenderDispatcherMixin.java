package com.paintedprophunt.render.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.paintedprophunt.render.client.Bodies;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void pph$body(Entity e, double x, double y, double z, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (Bodies.render(e, x, y, z, partial, pose, buffers, light)) ci.cancel();
    }
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void pph$visible(Entity e, Frustum f, double x, double y, double z, CallbackInfoReturnable<Boolean> ci) {
        Boolean b = Bodies.visible(e, f, x, y, z); if (b != null) ci.setReturnValue(b);
    }
}
