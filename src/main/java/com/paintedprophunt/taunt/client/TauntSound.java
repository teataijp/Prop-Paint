package com.paintedprophunt.taunt.client;

import com.mojang.blaze3d.audio.SoundBuffer;
import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.taunt.BuiltIn;
import com.paintedprophunt.taunt.TauntNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;

import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.UUID;

/** One positional taunt that fades to nothing at the match's taunt radius, whatever range the sound itself was made for. */
public final class TauntSound extends AbstractSoundInstance {
    private static final String CLIP = "taunt/", FILE = "sounds/" + CLIP;
    private final int radius;
    private final ClipStore.Pcm pcm;

    private TauntSound(ResourceLocation id, TauntNet.Note n, int radius, ClipStore.Pcm pcm) {
        super(id, SoundSource.PLAYERS, RandomSource.create(n.seed()));
        this.radius = radius; this.pcm = pcm; x = n.x(); y = n.y(); z = n.z(); pitch = pcm == null ? n.pitch() : 1;
    }

    static void play(TauntNet.Note n, int radius) {
        ClipStore.Pcm pcm = n.clip() == null ? null : ClipStore.get(n.clip());
        if (pcm == null && (n.builtin() < 0 || n.builtin() >= BuiltIn.ALL.size())) return;
        ResourceLocation id = pcm == null ? BuiltIn.ALL.get(n.builtin()).sound().getLocation() : PaintedPropHunt.id(CLIP + n.clip());
        Minecraft.getInstance().getSoundManager().play(new TauntSound(id, n, radius, pcm));
    }

    @Override public WeighedSoundEvents resolve(SoundManager m) {
        if (pcm == null) {
            WeighedSoundEvents e = super.resolve(m);
            if (sound != SoundManager.EMPTY_SOUND && sound != SoundManager.INTENTIONALLY_EMPTY_SOUND)
                sound = new Sound(sound.getLocation(), ConstantFloat.of(1), sound.getPitch(), 1, Sound.Type.FILE, sound.shouldStream(), false, radius);
            return e;
        }
        sound = new Sound(location, ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, false, false, radius);
        return new WeighedSoundEvents(location, "subtitles.paintedprophunt.taunt");
    }

    public static boolean isClip(ResourceLocation file) { return file.getNamespace().equals(PaintedPropHunt.MODID) && file.getPath().startsWith(FILE); }
    /** Samples of the clip behind this made-up file name, or null when they are gone (the sound is then silent). */
    public static SoundBuffer buffer(ResourceLocation file) {
        ClipStore.Pcm p = null;
        try { p = ClipStore.get(UUID.fromString(file.getPath().substring(FILE.length(), file.getPath().length() - 4))); } catch (IllegalArgumentException ignored) {}
        return p == null ? null : new SoundBuffer(ByteBuffer.allocateDirect(p.samples().length).order(ByteOrder.nativeOrder()).put(p.samples()).flip(), new AudioFormat(p.rate(), 16, 1, true, false));
    }
}
