package com.paintedprophunt.api;

import com.paintedprophunt.core.MatchSettings;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.List;

/** Match state machine, roster, clocks, victory. Implemented by the game module. */
public interface GameService {
    /** A Painted Prop Hunt session is open on this server. */
    default boolean open() { return false; }
    default Phase phase() { return Phase.LOBBY; }
    default boolean paused() { return false; }
    /** phase().playing() and not paused. Every gameplay mutation needs this (lobby practice excepted, see practice()). */
    default boolean live() { return phase().playing() && !paused(); }
    /** Grows with every match; every gameplay payload carries it and stale ones are dropped. 0 in the lobby before the first match. */
    default int matchId() { return 0; }
    /** Settings of the running match, or the lobby choices when none runs. */
    default MatchSettings settings() { return MatchSettings.DEFAULT; }
    /** Unpaused hunt ticks since release. Single clock for survival, visibility, taunts. */
    default long huntTicks() { return 0; }
    default int remainingTicks() { return 0; }
    /** Solo test session: no victory checks, roles switchable. */
    default boolean testing() { return false; }
    /** Participant record of the player or stand-in, or null. */
    default Participant of(Entity e) { return null; }
    default Participant get(java.util.UUID id) { return null; }
    default Collection<Participant> all() { return List.of(); }
    default List<Participant> living(Role role) { return all().stream().filter(p -> p.alive && p.role == role).toList(); }
    /** In the lobby: this participant is trying out hider forms and painting. Forms and paint follow the same rules as in a match. */
    default boolean practice(Participant p) { return false; }
    /** Living hider or seeker who may paint, or a practising lobby player, and not paused. */
    default boolean mayPaint(Participant p) { return (live() && p.alive && p.role != Role.SPECTATOR) || practice(p); }
    /** Living hider who may transform, lock and taunt, or a practising lobby player. */
    default boolean mayHide(Participant p) { return (live() && p.livingHider()) || practice(p); }
    /** BodyView data changed: rebroadcast (coalesced to the end of the tick). */
    default void changed(Participant p) {}
    /** The only way a shot takes effect. Spends the shooter's round, eliminates victim (null = miss), then checks victory in the spec's order. */
    default void resolveShot(Participant shooter, Participant victim, Vec3 hit, Vec3 dir) {}
    default void listen(GameListener l) {}
    /** Test and command hooks. */
    default void startMatch() {}
    default void endToLobby() {}
}
