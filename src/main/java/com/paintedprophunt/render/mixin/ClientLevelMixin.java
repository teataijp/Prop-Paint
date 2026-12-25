package com.paintedprophunt.render.mixin;

import com.paintedprophunt.render.client.Dummies;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The private mob dummies of disguises stay silent and leave no particles. */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    @Inject(method = {"addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V", "addAlwaysVisibleParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"}, at = @At("HEAD"), cancellable = true)
    private void pph$particle(ParticleOptions o, double x, double y, double z, double dx, double dy, double dz, CallbackInfo ci) { if (Dummies.ticking((ClientLevel) (Object) this)) ci.cancel(); }
    @Inject(method = {"addParticle(Lnet/minecraft/core/particles/ParticleOptions;ZDDDDDD)V", "addAlwaysVisibleParticle(Lnet/minecraft/core/particles/ParticleOptions;ZDDDDDD)V"}, at = @At("HEAD"), cancellable = true)
    private void pph$particle(ParticleOptions o, boolean far, double x, double y, double z, double dx, double dy, double dz, CallbackInfo ci) { if (Dummies.ticking((ClientLevel) (Object) this)) ci.cancel(); }
    @Inject(method = "playSound", at = @At("HEAD"), cancellable = true)
    private void pph$sound(double x, double y, double z, SoundEvent s, SoundSource c, float v, float p, boolean delay, long seed, CallbackInfo ci) { if (Dummies.ticking((ClientLevel) (Object) this)) ci.cancel(); }
}
