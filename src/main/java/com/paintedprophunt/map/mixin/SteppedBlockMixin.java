package com.paintedprophunt.map.mixin;

import com.paintedprophunt.map.Dims;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.SculkSensorBlock;
import net.minecraft.world.level.block.SculkShriekerBlock;
import net.minecraft.world.level.block.TurtleEggBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The vanilla blocks that change when somebody walks on them. */
@Mixin({RedStoneOreBlock.class, SculkSensorBlock.class, SculkShriekerBlock.class, TurtleEggBlock.class})
abstract class SteppedBlockMixin {
    @Inject(method = "stepOn", at = @At("HEAD"), cancellable = true)
    private void pph$step(Level l, BlockPos p, BlockState s, Entity e, CallbackInfo ci) { if (Dims.game(l)) ci.cancel(); }
}
