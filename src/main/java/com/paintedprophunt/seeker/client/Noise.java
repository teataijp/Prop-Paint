package com.paintedprophunt.seeker.client;

import com.paintedprophunt.seeker.Sounds;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

/** The rifle's sounds, played by each client from what it sees. All come from a place in the world. */
enum Noise {
    SHOT(Sounds.SHOT, 1, 0.06f), OPEN(Sounds.BOLT_OPEN, 0.8f, 0.04f), CHAMBER(Sounds.CHAMBER, 0.7f, 0.05f), CLOSE(Sounds.BOLT_CLOSE, 0.8f, 0.04f), CASING(Sounds.CASING, 0.5f, 0.12f), DRY(Sounds.DRY, 0.7f, 0.05f), EQUIP(Sounds.EQUIP, 0.7f, 0.04f);

    private final Supplier<SoundEvent> event; private final float volume, spread;
    Noise(Supplier<SoundEvent> event, float volume, float spread) { this.event = event; this.volume = volume; this.spread = spread; }

    private float pitch() { return 1 + (Minecraft.getInstance().level.random.nextFloat() * 2 - 1) * spread; }
    /** Follows the body. Others hear it a little softer than the owner. */
    void at(Entity e, boolean own) { if (!e.isSilent()) Minecraft.getInstance().level.playLocalSound(e, event.get(), SoundSource.PLAYERS, own ? volume : volume * 0.8f, pitch()); }
    void at(Vec3 p) { Minecraft.getInstance().level.playLocalSound(p.x, p.y, p.z, event.get(), SoundSource.PLAYERS, volume, pitch(), false); }
}
