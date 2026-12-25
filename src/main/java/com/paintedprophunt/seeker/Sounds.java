package com.paintedprophunt.seeker;

import com.paintedprophunt.PaintedPropHunt;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Synthesised by tools/assets/seeker_sounds.py. How far each carries stands in sounds.json. */
public final class Sounds {
    private Sounds() {}
    static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, PaintedPropHunt.MODID);
    public static final DeferredHolder<SoundEvent, SoundEvent> SHOT = add("shot"), BOLT_OPEN = add("bolt_open"), BOLT_CLOSE = add("bolt_close"), CHAMBER = add("chamber"),
            CASING = add("casing"), DRY = add("dry"), EQUIP = add("equip");

    private static DeferredHolder<SoundEvent, SoundEvent> add(String n) { return SOUNDS.register("rifle." + n, () -> SoundEvent.createVariableRangeEvent(PaintedPropHunt.id("rifle." + n))); }
}
