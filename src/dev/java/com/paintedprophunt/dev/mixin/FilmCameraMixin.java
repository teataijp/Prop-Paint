package com.paintedprophunt.dev.mixin;

import com.paintedprophunt.dev.client.Film;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applied last, so a film camera wins over the mod's own cameras without touching player, input or zoom. */
@Mixin(value = Camera.class, priority = 9000)
abstract class FilmCameraMixin {
    @Shadow private boolean detached;
    @Shadow protected abstract void setPosition(double x, double y, double z);
    @Shadow protected abstract void setRotation(float yaw, float pitch, float roll);

    @Inject(method = "setup", at = @At("TAIL"))
    private void film(BlockGetter level, Entity entity, boolean third, boolean mirrored, float partial, CallbackInfo ci) {
        Film.Shot s = Film.now(partial);
        if (s == null) return;
        detached = true;
        setRotation(s.yaw(), s.pitch(), 0);
        setPosition(s.eye().x, s.eye().y, s.eye().z);
    }
}
