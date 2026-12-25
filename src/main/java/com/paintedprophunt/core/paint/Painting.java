package com.paintedprophunt.core.paint;

import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;

/**
 * All painted faces of one form of one player, sparse: a face without a canvas is unpainted. revision grows by one with every accepted
 * change on the server; clients hold the same pair of pixels and revision.
 */
public final class Painting {
    /** Limits against hostile clients. */
    public static final int MAX_SURFACES = 4096, MAX_PIXELS = 4 << 20;
    private final Map<Integer, Canvas> faces = new TreeMap<>();
    public int revision;

    public Canvas get(int surface) { return faces.get(surface); }
    public Collection<Integer> surfaces() { return faces.keySet(); }
    public Map<Integer, Canvas> faces() { return faces; }

    /** Existing canvas, or a new blank one of this size. Null when the size disagrees with the first use or a limit is hit. */
    public Canvas open(int surface, int w, int h) {
        Canvas c = faces.get(surface);
        if (c != null) return c.w == w && c.h == h ? c : null;
        if (w < 1 || h < 1 || w > Canvas.MAX_SIDE || h > Canvas.MAX_SIDE || faces.size() >= MAX_SURFACES || pixels() + (long) w * h > MAX_PIXELS) return null;
        faces.put(surface, c = new Canvas(w, h));
        return c;
    }

    public long pixels() { long n = 0; for (Canvas c : faces.values()) n += c.px.length; return n; }
    public Painting copy() { Painting p = new Painting(); faces.forEach((k, v) -> p.faces.put(k, v.copy())); p.revision = revision; return p; }
}
