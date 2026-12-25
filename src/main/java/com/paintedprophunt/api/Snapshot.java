package com.paintedprophunt.api;

import com.paintedprophunt.core.paint.Painting;

import java.util.UUID;

/** Immutable final form of a hider for the burst, results and gallery. painting is a private copy nobody may change. Times are active hunt ticks. pose: head and limbs at that moment. */
public record Snapshot(UUID player, String name, Appearance appearance, Painting painting, float bodyYaw, long survivedTicks, double viewTicks, boolean survivor, FinalPose pose) {
    public Snapshot(UUID player, String name, Appearance appearance, Painting painting, float bodyYaw, long survivedTicks, double viewTicks, boolean survivor) { this(player, name, appearance, painting, bodyYaw, survivedTicks, viewTicks, survivor, FinalPose.NONE); }
}
