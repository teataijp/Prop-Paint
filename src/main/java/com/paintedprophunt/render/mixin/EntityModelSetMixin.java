package com.paintedprophunt.render.mixin;

import com.paintedprophunt.render.client.CubeInfo;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityModelSet.class)
public abstract class EntityModelSetMixin {
    @Inject(method = "bakeLayer", at = @At("RETURN"))
    private void pph$name(ModelLayerLocation layer, CallbackInfoReturnable<ModelPart> ci) { CubeInfo.nameLayer(layer.toString(), ci.getReturnValue()); }
}
