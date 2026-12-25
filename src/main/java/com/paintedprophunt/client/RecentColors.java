package com.paintedprophunt.client;

import java.util.ArrayList;
import java.util.List;

/** Colours used or sampled since joining, newest first, 0xRRGGBB. PaintActions adds what is painted; the editor adds what is sampled. */
public final class RecentColors {
    private RecentColors() {}
    public static final int MAX = 16;
    private static final List<Integer> LIST = new ArrayList<>();

    public static void use(int rgb) {
        Integer c = rgb & 0xFFFFFF;
        if (!LIST.isEmpty() && LIST.getFirst().equals(c)) return;
        LIST.remove(c);
        LIST.addFirst(c);
        if (LIST.size() > MAX) LIST.removeLast();
    }
    /** Read only view. */
    public static List<Integer> list() { return java.util.Collections.unmodifiableList(LIST); }
    public static void clear() { LIST.clear(); }
}
