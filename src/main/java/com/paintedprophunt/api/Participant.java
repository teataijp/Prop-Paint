package com.paintedprophunt.api;

import com.paintedprophunt.core.Role;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.Optional;
import java.util.UUID;

/**
 * Server record of one person in the session, kept through disconnects. Every field has one writing module, named below; call
 * Services.game.changed(p) after writing one that BodyView shows. Never keep a ServerPlayer reference across ticks; ask player().
 */
public abstract class Participant {
    public final UUID id;
    public final String name;
    // game module
    public Role role = Role.SPECTATOR;
    public boolean alive;
    /** Played as a hider this round (stays true after infection), so belongs on the results screen. */
    public boolean wasHider;
    /** Survival in active hunt ticks, fixed at the first elimination or at the end. -1 while running. */
    public long survivedTicks = -1;
    // form module
    public Appearance appearance = Appearance.HUMANOID;
    public Optional<Lock> lock = Optional.empty();
    // seeker module
    public boolean prone;
    /** Shots left, -1 = infinite. */
    public int ammo = -1;

    protected Participant(UUID id, String name) { this.id = id; this.name = name; }

    /** Null while disconnected. */
    public abstract ServerPlayer player();
    /** The player, or the stand-in during the disconnect grace. Null when there is no body in the world. */
    public abstract Entity body();
    public boolean livingHider() { return alive && role == Role.HIDER; }
    public boolean livingSeeker() { return alive && role == Role.SEEKER; }
}
