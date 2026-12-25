package com.paintedprophunt.client;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Points where other modules plug into the camera. All called on the client thread. */
public final class CameraHooks {
    private CameraHooks() {}
    /** The spectator now follows this participant, or nobody (null). Tell the server, so it can move the spectator along. Repeated once a second. */
    public static volatile Consumer<UUID> follow = id -> {};
    /** May this block or entity be copied right now, as far as the client can tell? Decides only about the hider's own faint target hint. */
    public static volatile Predicate<Aim.Target> copyable = t -> true;
}
