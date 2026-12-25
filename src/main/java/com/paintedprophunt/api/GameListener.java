package com.paintedprophunt.api;

import com.paintedprophunt.core.Phase;

/** Server thread callbacks, in registration order. */
public interface GameListener {
    /** Match state already says "to". Called for every change, including LOBBY after any reset. */
    default void phase(Phase from, Phase to) {}
    /** Every unpaused server tick of a match phase. */
    default void activeTick() {}
    /** Every server tick while a session exists, also when paused. */
    default void tick() {}
    /** After the victim's record is final (alive=false, snapshot frozen), before infection conversion or victory. */
    default void eliminated(Elimination e) {}
    /** Role, equipment-relevant state or life changed (match start, infection, /paint role, test mode). */
    default void role(Participant p) {}
    /** A player object entered the session: first join, reconnect, or dimension change that needs a full state resend. */
    default void sync(Participant p) {}
    /** Left the server; the record may live on for the grace period. */
    default void left(Participant p) {}
    /** Slot released for good. */
    default void removed(Participant p) {}
    default void paused(boolean paused) {}
    /** Drop every piece of temporary match state. Must be safe to call twice. */
    default void reset() {}
    /** /paint reload in the lobby: read host-managed configuration files again. */
    default void reloaded() {}
}
