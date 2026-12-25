package com.paintedprophunt.render.client;

import com.paintedprophunt.api.Appearance;

/** For tours and tests on a real client. */
public final class RenderDebug {
    private RenderDebug() {}
    /** Surface count, paint pixels, atlas size and id collisions of a form. Render thread. */
    public static String describe(Appearance a) { return FormsImpl.INSTANCE.describe(a); }
    /** Live cache sizes: must fall back after a reset. */
    public static String stats() { return FormsImpl.INSTANCE.stats(); }
}
