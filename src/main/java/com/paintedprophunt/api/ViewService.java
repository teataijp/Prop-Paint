package com.paintedprophunt.api;

import java.util.UUID;

/** Time in seekers' view. Implemented by the view module; driven by GameListener. */
public interface ViewService {
    /** Union of qualifying intervals in active hunt ticks (fractional), with open intervals closed at now. */
    default double viewTicks(UUID hider) { return 0; }
}
