package com.paintedprophunt.ui;

import com.paintedprophunt.core.MatchSettings;

import java.util.UUID;

/** What the screens ask of the match engine and what the HUD reads of the own hider. Both are inert until something is put into Link. */
public interface UiActions {
    default void change(MatchSettings s) {}
    default void start() {}
    /** Solo test session. */
    default void test() {}
    default void stop() {}
    default void pause(boolean on) {}
    default void continueResults() {}
    default void practice(boolean on) {}
    default void transferHost(UUID to) {}
    /** Start was pressed and the arena is being built. */
    default boolean loading() { return false; }

    /** Texts are null when there is nothing to say. */
    interface Hider {
        /** 0 to 1. */
        default float lockProgress() { return 0; }
        /** Shift is held for a lock. */
        default boolean locking() { return false; }
        /** Why the aimed spot does not work, null when it does. Only asked while locking. */
        default String lockProblem() { return null; }
        /** A surface is aimed at while locking. */
        default boolean surface() { return false; }
        /** Last refusal, null when it is old. */
        default String reason() { return null; }
        /** Name of what a click would copy now. */
        default String target() { return null; }
        default String disguise() { return ""; }
    }

    final class Link {
        private Link() {}
        public static volatile UiActions actions = new UiActions() {};
        public static volatile Hider hider = new Hider() {};
    }
}
