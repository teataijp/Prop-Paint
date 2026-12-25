package com.paintedprophunt.api;

import com.paintedprophunt.core.paint.Painting;

import java.util.UUID;

/** Immutable final form of a hider for the burst, results and gallery. painting is a private copy nobody may change. Times are active hunt ticks. */
public record Snapshot(UUID player, String name, Appearance appearance, Painting painting, float bodyYaw, long survivedTicks, double viewTicks, boolean survivor) {}
