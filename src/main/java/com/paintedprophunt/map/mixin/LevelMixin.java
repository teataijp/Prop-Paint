package com.paintedprophunt.map.mixin;

import com.paintedprophunt.map.Dims;
import com.paintedprophunt.map.WorldRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The game levels borrow the overworld's level data, so their own hour and game rules are answered here. Every time packet is built from these two. */
@Mixin(Level.class)
abstract class LevelMixin {
    @Shadow private int skyDarken;

    @Inject(method = "getDayTime", at = @At("HEAD"), cancellable = true)
    private void pph$time(CallbackInfoReturnable<Long> ci) { if (Dims.serverGame((Level) (Object) this)) ci.setReturnValue(WorldRules.time((Level) (Object) this)); }

    @Inject(method = "getGameRules", at = @At("HEAD"), cancellable = true)
    private void pph$rules(CallbackInfoReturnable<GameRules> ci) { if (Dims.serverGame((Level) (Object) this)) ci.setReturnValue(WorldRules.gameRules()); }

    /** Shape updates would drop a lantern whose chain is gone or grow a fence towards a new neighbour. */
    @Inject(method = "neighborShapeChanged", at = @At("HEAD"), cancellable = true)
    private void pph$shape(Direction d, BlockState s, BlockPos p, BlockPos from, int flags, int depth, CallbackInfo ci) { if (Dims.serverGame((Level) (Object) this)) ci.cancel(); }

    @Inject(method = "updateSkyBrightness", at = @At("HEAD"), cancellable = true)
    private void pph$sky(CallbackInfo ci) {
        Level l = (Level) (Object) this;
        if (!Dims.serverGame(l)) return;
        double rain = 1 - l.getRainLevel(1) * 5 / 16, thunder = 1 - l.getThunderLevel(1) * 5 / 16, sun = 0.5 + 2 * Mth.clamp(Mth.cos(l.dimensionType().timeOfDay(WorldRules.time(l)) * Mth.TWO_PI), -0.25, 0.25);
        skyDarken = (int) ((1 - sun * rain * thunder) * 11);
        ci.cancel();
    }
}
