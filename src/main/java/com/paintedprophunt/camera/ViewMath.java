package com.paintedprophunt.camera;

import java.util.List;

/** Small pure helpers for aiming and spectating. */
public final class ViewMath {
    private ViewMath() {}

    /**
     * Distance along a unit ray at which it leaves the ball of radius reach around the eye, or -1 when it never touches the ball.
     * c is the ray's origin relative to the eye.
     */
    public static double exit(double cx, double cy, double cz, double dx, double dy, double dz, double reach) {
        double b = cx * dx + cy * dy + cz * dz, q = b * b - (cx * cx + cy * cy + cz * cz) + reach * reach;
        if (q < 0) return -1;
        double t = -b + Math.sqrt(q);
        return t < 0 ? -1 : t;
    }

    /** Next entry in the given direction, wrapping. A target that has left the list is replaced by whoever now has its place. */
    public static <T> T cycle(List<T> living, T current, int lastIndex, int step) {
        if (living.isEmpty()) return null;
        int i = living.indexOf(current);
        if (i < 0) return living.get(Math.max(0, Math.min(lastIndex, living.size() - 1)));
        return living.get(Math.floorMod(i + step, living.size()));
    }
}
