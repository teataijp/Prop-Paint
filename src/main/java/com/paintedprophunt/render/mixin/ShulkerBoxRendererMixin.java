package com.paintedprophunt.render.mixin;

import com.paintedprophunt.render.client.Capture;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The only block entity renderer that asks the level for its state. A disguise stands in an air cell, so it would always point up. */
@Mixin(ShulkerBoxRenderer.class)
public abstract class ShulkerBoxRendererMixin {
    @ModifyVariable(method = "render(Lnet/minecraft/world/level/block/entity/ShulkerBoxBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At(value = "STORE"), ordinal = 0)
    private BlockState pph$state(BlockState world, ShulkerBoxBlockEntity e) { return Capture.active != null ? e.getBlockState() : world; }
}
