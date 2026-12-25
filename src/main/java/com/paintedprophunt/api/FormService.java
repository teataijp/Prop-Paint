package com.paintedprophunt.api;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/** Copying, reverting, locking, stacking, physical shape. Implemented by the form module. */
public interface FormService {
    record Hit(Entity body, BodyView view, Vec3 point, double distance) {}
    /** Sets the form a role starts with (half-size humanoid or 1.5x seeker) and drops lock and support links. */
    default void resetForm(Participant p) {}
    default void unlock(Participant p) {}
    /** Nearest living participant body whose real copied shape the segment touches. Pure query, both sides. World blocks are NOT considered. */
    default Hit trace(Level level, Vec3 from, Vec3 to, Predicate<BodyView> filter) { return null; }
    /** Height of the shape at its current pose. */
    default float height(BodyView v) { return 1.8f; }
}
