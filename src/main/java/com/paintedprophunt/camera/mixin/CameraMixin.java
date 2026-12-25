package com.paintedprophunt.camera.mixin;

import com.paintedprophunt.camera.client.Director;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applied late, so this runs after Ragdollified's own injection at the same place. */
@Mixin(value = Camera.class, priority = 1500)
abstract class CameraMixin {
    @Shadow private boolean detached;
    @Shadow private float roll;
    @Shadow protected abstract void setRotation(float yaw, float pitch, float roll);
    @Shadow protected abstract void setPosition(Vec3 pos);

    @Inject(method = "setup", at = @At("TAIL"))
    private void paintedprophunt$place(BlockGetter level, Entity entity, boolean thirdPerson, boolean mirrored, float partial, CallbackInfo ci) {
        Director.Shot s = Director.frame((Camera) (Object) this, partial);
        if (s == null) return;
        // Vanilla draws the camera entity only when detached, so this also hides or shows the own body.
        detached = s.showSelf();
        if (s.pos() == null) return;
        setRotation(s.yaw(), s.pitch(), Director.roll(roll));
        setPosition(s.pos());
    }
}
