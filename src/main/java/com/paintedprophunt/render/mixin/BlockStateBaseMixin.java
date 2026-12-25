package com.paintedprophunt.render.mixin;

import com.paintedprophunt.render.client.Ghosts;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ambient occlusion only; nothing on the server asks for this value. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
    @Inject(method = "getShadeBrightness", at = @At("HEAD"), cancellable = true)
    private void pph$ghost(BlockGetter level, BlockPos pos, CallbackInfoReturnable<Float> ci) {
        BlockState g = Ghosts.at(pos);
        if (g != null && (Object) this != g) ci.setReturnValue(g.getShadeBrightness(level, pos));
    }
}
