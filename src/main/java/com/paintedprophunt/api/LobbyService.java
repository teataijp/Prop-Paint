package com.paintedprophunt.api;

import java.util.List;

/** Exhibition of the last completed match. Implemented by the lobby module. */
public interface LobbyService {
    /** Replaces the exhibition. Only called for completed, non-test matches. */
    default void exhibit(List<Snapshot> hiders) {}
}
