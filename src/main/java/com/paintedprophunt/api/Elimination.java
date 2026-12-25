package com.paintedprophunt.api;

import net.minecraft.world.phys.Vec3;

/** One accepted hit. serial is unique inside the round and names the remains. eyeYaw and pos are the body's at impact, dir is the normalised shot direction. */
public record Elimination(int serial, Participant victim, Participant shooter, Snapshot snapshot, Vec3 pos, float yaw, float height, Vec3 hit, Vec3 dir) {}
