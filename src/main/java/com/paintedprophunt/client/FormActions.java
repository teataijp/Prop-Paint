package com.paintedprophunt.client;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** Read-only state of the own hider for HUD and rendering. Written by the form module, main thread only. */
public final class FormActions {
    private FormActions() {}

    /**
     * Where a held Shift would lock. look stands exactly as it would in the world with its anchor in cell, or, for mobs and humanoids, with its
     * feet at pos turned by turns * 90 degrees. support points from the cell to what carries it. problem is null when the spot is valid. lock is what would be committed.
     */
    public record Preview(BlockPos cell, Direction support, int turns, Appearance look, Vec3 pos, Component problem, com.paintedprophunt.api.Lock lock) { public boolean valid() { return problem == null; } }

    /** 0..1 while the lock fills, confirmed by the server. */
    public static float lockProgress;
    /** Null while Shift is not held, or when no surface is aimed at. */
    public static Preview preview;
    /** Shift is held for a lock right now. */
    public static boolean locking;
    /** Last refusal and its age in client ticks; null once it is REASON_TICKS old. */
    public static Component reason;
    public static int reasonAge;
    public static final int REASON_TICKS = 60;
    /** Name of what a click would copy, or null. A disguise under the crosshair is named like the real thing. */
    public static Component targetName;

    public static boolean locked() { BodyView m = ClientState.me(); return m != null && m.lock().isPresent(); }
    /** Pressed into a picture: other keys. */
    public static boolean sunk() { BodyView m = ClientState.me(); return m != null && m.sunk(); }
    /** What the own body currently looks like, for the HUD. */
    public static Component disguiseName() { BodyView m = ClientState.me(); return m == null ? Component.empty() : name(m.appearance()); }

    public static Component name(Appearance a) {
        return switch (a.kind()) {
            case HUMANOID -> Component.translatable("paintedprophunt.form.humanoid");
            case SEEKER -> Component.translatable("paintedprophunt.form.seeker");
            case BLOCK -> a.anchor().getBlock().getName();
            case ENTITY -> a.entity().orElseThrow().getDescription();
        };
    }
}
