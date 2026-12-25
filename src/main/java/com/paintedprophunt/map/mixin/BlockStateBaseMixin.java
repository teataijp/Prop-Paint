package com.paintedprophunt.map.mixin;

import com.paintedprophunt.map.Dims;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Touching decorations does nothing on either side: no pressed plates, webs, thorns, portals or fire. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
    @Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
    private void pph$inside(Level l, BlockPos p, Entity e, CallbackInfo ci) { if (Dims.game(l)) ci.cancel(); }
}
