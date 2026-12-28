package com.paintedprophunt.client;

/**
 * A client control mode. The router asks active contexts in descending priority; the first to return true consumes the press AND its later
 * release, so an input never leaks into another state. An open Screen outranks all contexts. While any context is active in a game level,
 * vanilla's own handling of a consumed key (swap hands, attack, use, drop, inventory, perspective) is suppressed; elsewhere vanilla is untouched.
 * Priorities: results 1000, editor 900, free camera of a hider 750, spectator and watching hider 700, seeker 400, hider 300, lobby 100.
 */
public interface InputContext {
    enum Action { ATTACK, USE, SHIFT, FORWARD, BACK, LEFT, RIGHT, JUMP, PAINT, REVERT, TAUNT, PANEL, HUD, SCROLL_IN, SCROLL_OUT, TURN_LEFT, TURN_RIGHT, FREE_CAMERA, WATCH }

    int priority();
    boolean active();
    /** Key went down. Return true to consume. */
    default boolean press(Action a) { return false; }
    /** Each client tick while a press this context consumed is still held. */
    default void hold(Action a, int ticks) {}
    /** Only for presses this context consumed; also called when the context stops being active or a screen opens. */
    default void release(Action a, int ticks) {}
    default boolean blocksMovement() { return false; }
    default boolean blocksLook() { return false; }
}
