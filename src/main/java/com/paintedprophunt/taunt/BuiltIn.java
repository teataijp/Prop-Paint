package com.paintedprophunt.taunt;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.List;
import java.util.UUID;

/** The pool every installation has: short, silly, recognisable voices of the game itself, no music. The order is part of the protocol. */
public final class BuiltIn {
    private BuiltIn() {}
    /** pitch varies by up to spread in both directions. */
    public record Voice(SoundEvent sound, float pitch, float spread) {}

    public static final List<Voice> ALL = List.of(
            new Voice(SoundEvents.VILLAGER_NO, 1, .08f), new Voice(SoundEvents.VILLAGER_AMBIENT, .75f, .05f), new Voice(SoundEvents.VILLAGER_CELEBRATE, 1.35f, .1f),
            new Voice(SoundEvents.WANDERING_TRADER_NO, 1.2f, .1f), new Voice(SoundEvents.GOAT_SCREAMING_AMBIENT, 1, .1f), new Voice(SoundEvents.CHICKEN_AMBIENT, .7f, .05f),
            new Voice(SoundEvents.COW_AMBIENT, 1.5f, .1f), new Voice(SoundEvents.PIG_AMBIENT, .7f, .05f), new Voice(SoundEvents.SHEEP_AMBIENT, .65f, .05f),
            new Voice(SoundEvents.CAT_HISS, 1, .1f), new Voice(SoundEvents.WITCH_CELEBRATE, 1.1f, .1f), new Voice(SoundEvents.PLAYER_BURP, .8f, .1f),
            new Voice(SoundEvents.DONKEY_AMBIENT, 1.1f, .1f), new Voice(SoundEvents.PANDA_SNEEZE, .9f, .1f), new Voice(SoundEvents.FOX_SCREECH, 1, .1f),
            new Voice(SoundEvents.GHAST_AMBIENT, 1.6f, .1f), new Voice(SoundEvents.PARROT_AMBIENT, .8f, .1f), new Voice(SoundEvents.LLAMA_SPIT, 1, .1f),
            new Voice(SoundEvents.FROG_AMBIENT, .8f, .1f), new Voice(SoundEvents.DOLPHIN_PLAY, 1, .1f), new Voice(SoundEvents.EVOKER_PREPARE_WOLOLO, 1.25f, .05f));

    /** What everybody hears instead of a clip they do not have. */
    public static int insteadOf(UUID clip) { return Math.floorMod(clip.hashCode(), ALL.size()); }
}
