package com.paintedprophunt.api;

import com.paintedprophunt.core.paint.Painting;

import java.util.UUID;

/** Authoritative paint. Implemented by the paint module. */
public interface PaintService {
    /** Live painting, or null when never painted. Do not modify. */
    default Painting get(UUID player, String formKey) { return null; }
    /** Copies the current form's painting at its last accepted revision (never null) and refuses all further edits to this life. */
    default Painting freeze(Participant p) { Painting g = get(p.id, p.appearance.formKey()); return g == null ? new Painting() : g.copy(); }
    /** Closes this player's editor and any editor working on this player. */
    default void closeEditors(Participant p) {}
    default void clear(Participant p) {}
}
