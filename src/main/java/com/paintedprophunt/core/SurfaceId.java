package com.paintedprophunt.core;

/** Stable 32-bit id of one paintable face, from a canonical name such as "head/0/north" or "b/0,0,0/up/0,0,16,16@16". */
public final class SurfaceId {
    private SurfaceId() {}
    public static int of(String name) {
        int h = 0x811c9dc5;
        for (int i = 0; i < name.length(); i++) { h ^= name.charAt(i); h *= 0x01000193; }
        h ^= h >>> 15; h *= 0x2c1b3c6d; h ^= h >>> 12;
        return h == 0 ? 1 : h;
    }
}
