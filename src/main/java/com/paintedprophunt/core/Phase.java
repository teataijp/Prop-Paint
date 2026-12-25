package com.paintedprophunt.core;

/** RELEASE is the 3-2-1 countdown. No play clock runs in it. */
public enum Phase {
    LOBBY, PREPARE, RELEASE, HUNT, RESULTS;
    public boolean inMatch() { return this != LOBBY; }
    /** Forms, painting, locking and movement are possible. */
    public boolean playing() { return this == PREPARE || this == RELEASE || this == HUNT; }
}
