package com.paintedprophunt.api;

import net.minecraft.world.phys.Vec3;

/** One accepted hit. serial is unique inside the round and names the remains. eyeYaw and pos are the body's at impact, dir is the normalised shot direction. lock: how the body was locked at impact, or null; the participant is unlocked by then. */
public record Elimination(int serial, Participant victim, Participant shooter, Snapshot snapshot, Vec3 pos, float yaw, float height, Vec3 hit, Vec3 dir, Lock lock) {
    public Elimination(int serial, Participant victim, Participant shooter, Snapshot snapshot, Vec3 pos, float yaw, float height, Vec3 hit, Vec3 dir) { this(serial, victim, shooter, snapshot, pos, yaw, height, hit, dir, null); }
}
