package com.paintedprophunt.client;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The camera of the last rendered level frame, taken after collision, zoom and every other camera change. Immutable.
 * gameplay: a living participant's own view of the game (not the editor, not a spectator, not the lobby). fov is vertical, in degrees.
 * serial grows by one per frame.
 */
public record CameraFrame(long serial, Vec3 position, Quaternionf rotation, float yaw, float pitch, double fov, float aspect, boolean gameplay) {
    private static volatile CameraFrame last = new CameraFrame(0, Vec3.ZERO, new Quaternionf(), 0, 0, 70, 1.78f, false);
    public static CameraFrame last() { return last; }
    /** Camera module only. */
    public static void publish(CameraFrame f) { last = f; }
}
