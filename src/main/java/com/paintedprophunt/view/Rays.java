package com.paintedprophunt.view;

/** Sight lines through a grid of blocks and a few free-standing bodies. */
public final class Rays {
    public interface Grid {
        /** Null lets sight through, FULL stops it, anything else is tested quad by quad in cell coordinates. */
        Quads at(int x, int y, int z);
        /** A flush face that is not drawn because of the block next to it (glass against glass). Direction order. */
        default boolean culled(int x, int y, int z, int side) { return false; }
        /** Model offset of a shifted block. */
        default void shift(int x, int y, int z, double[] out) { out[0] = out[1] = out[2] = 0; }
    }

    /** A body that may stand in the way. Its quads are asked for only when a ray passes its sphere. */
    public interface Body {
        Quads quads();
    }

    /** Whatever else may stand in the way of all lines, with the arguments of open(). */
    public interface Veil { boolean hides(double x, double y, double z, double dx, double dy, double dz, double len); }

    private final double[] shift = new double[3];
    private Body[] bodies = new Body[8];
    private double[] sphere = new double[32];
    private int count;
    public Grid grid;
    public Veil veil;
    /** Lines tested since the last reset by the caller. */
    public int cast;

    public Rays(Grid g) { grid = g; }

    public void clear() { count = 0; }
    public void add(Body b, double x, double y, double z, double r) {
        if (count == bodies.length) { bodies = java.util.Arrays.copyOf(bodies, count * 2); sphere = java.util.Arrays.copyOf(sphere, count * 8); }
        bodies[count] = b; int k = count++ * 4; sphere[k] = x; sphere[k + 1] = y; sphere[k + 2] = z; sphere[k + 3] = r * r;
    }

    /** Direction of unit length. True when nothing opaque lies between the origin and the distance. */
    public boolean open(double ox, double oy, double oz, double dx, double dy, double dz, double len) {
        cast++;
        for (int i = 0, k = 0; i < count; i++, k += 4) {
            double x = sphere[k] - ox, y = sphere[k + 1] - oy, z = sphere[k + 2] - oz, t = Math.clamp(x * dx + y * dy + z * dz, 0, len);
            x -= dx * t; y -= dy * t; z -= dz * t;
            if (x * x + y * y + z * z > sphere[k + 3]) continue;
            Quads q = bodies[i].quads();
            if (q.near(ox, oy, oz, dx, dy, dz, len) && q.hit(0, ox, oy, oz, dx, dy, dz, len, -1) >= 0) return false;
        }
        return world(ox, oy, oz, dx, dy, dz, len) && (veil == null || !veil.hides(ox, oy, oz, dx, dy, dz, len));
    }

    private boolean world(double ox, double oy, double oz, double dx, double dy, double dz, double len) {
        int x = (int) Math.floor(ox), y = (int) Math.floor(oy), z = (int) Math.floor(oz), sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        double ix = 1 / Math.max(1e-12, Math.abs(dx)), iy = 1 / Math.max(1e-12, Math.abs(dy)), iz = 1 / Math.max(1e-12, Math.abs(dz));
        double tx = (dx > 0 ? x + 1 - ox : ox - x) * ix, ty = (dy > 0 ? y + 1 - oy : oy - y) * iy, tz = (dz > 0 ? z + 1 - oz : oz - z) * iz;
        for (double enter = 0; enter < len; ) {
            Quads q = grid.at(x, y, z);
            if (q == Quads.FULL) { if (enter > 0) return false; } // from inside, a block's faces are not drawn
            else if (q != null) {
                double cx = ox - x, cy = oy - y, cz = oz - z;
                if (q.shifted) { grid.shift(x, y, z, shift); cx -= shift[0]; cy -= shift[1]; cz -= shift[2]; }
                for (int i = q.hit(0, cx, cy, cz, dx, dy, dz, len, -1); i >= 0; i = q.hit(i + 1, cx, cy, cz, dx, dy, dz, len, -1))
                    if (q.side[i] < 0 || !grid.culled(x, y, z, q.side[i])) return false;
            }
            if (tx <= ty && tx <= tz) { enter = tx; tx += ix; x += sx; } else if (ty <= tz) { enter = ty; ty += iy; y += sy; } else { enter = tz; tz += iz; z += sz; }
        }
        return true;
    }
}
