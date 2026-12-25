package com.paintedprophunt.render.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.paintedprophunt.render.client.Capture;
import com.paintedprophunt.render.client.CubeInfo;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

@Mixin(ModelPart.Cube.class)
public abstract class CubeMixin implements CubeInfo.Holder {
    @Unique private CubeInfo pph$info;
    @Override public CubeInfo pph$info() { return pph$info; }

    /** The position arguments have been overwritten by the time the constructor returns, the public fields have not. */
    @Inject(method = "<init>", at = @At("RETURN"))
    private void pph$describe(int u, int v, float x, float y, float z, float dx, float dy, float dz, float gx, float gy, float gz, boolean mirror, float tw, float th, Set<Direction> dirs, CallbackInfo ci) {
        ModelPart.Cube c = (ModelPart.Cube) (Object) this;
        pph$info = new CubeInfo(u, v, c.minX, c.minY, c.minZ, dx, dy, dz, gx, gy, gz, mirror, tw, th, dirs);
    }

    /** At the very start, so ahead of Sodium's replacement. */
    @Inject(method = "compile", at = @At("HEAD"), cancellable = true)
    private void pph$capture(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color, CallbackInfo ci) {
        if (Capture.active != null && Capture.active.cube(pph$info, pose, buffer)) ci.cancel();
    }
}
