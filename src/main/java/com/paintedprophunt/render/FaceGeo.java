package com.paintedprophunt.render;

import org.joml.Vector3f;

/**
 * Canvas orientation, size and name of one model quad. Pure geometry.
 *
 * A block face is named  offset/dir/x0,y0,z0,x1,y1,z1/WxH  in the canonical pose of {@link BlockCanon}: offset is the part's place in a
 * multi-block object, dir the main direction of its normal, the numbers its extent in hundredths of a block, W and H the canvas size.
 * Slanted quads add their normal. Quads that coincide exactly (overlays) are one face. The size is part of the name, so one id always has one size.
 * A model part's face is named  layer/part/path/cube/dir/WxH, with "~n" for the n-th further use of the same cube in one picture.
 */
public final class FaceGeo {
    private FaceGeo() {}
    public static final int DENSITY = 64, MAX = 512;

    /** Outward normal of a counterclockwise quad; zero length when degenerate. */
    public static Vector3f normal(Vector3f[] v) {
        Vector3f n = new Vector3f(v[2]).sub(v[0]).cross(new Vector3f(v[3]).sub(v[1]));
        float l = n.length();
        return l < 1e-7f ? n.zero() : n.div(l);
    }

    /** Which vertex is the canvas' top left corner. The others follow counterclockwise: bottom left, bottom right, top right. */
    public static int topLeft(Vector3f[] canon, Vector3f n) {
        Vector3f up = Math.abs(n.y) > .9f ? new Vector3f(0, 0, -1) : new Vector3f(0, 1, 0), right = new Vector3f(up).cross(n);
        int best = 0; float score = -1e9f;
        for (int i = 0; i < 4; i++) { float s = up.dot(canon[i]) * 1.02f - right.dot(canon[i]); if (s > score + 1e-4f) { score = s; best = i; } }
        return best;
    }

    /** Paint pixels along an edge. texels is the edge's length on the source texture in 16ths; whole texels get whole pixels so that holes keep their outline. */
    public static int side(float length, float texels) {
        float px = length * DENSITY; int n = Math.round(texels);
        int r = n >= 1 && Math.abs(texels - n) < .2f && px >= n * .99f ? n * Math.max(1, Math.round(px / n)) : Math.round(px);
        return Math.max(1, Math.min(MAX, r));
    }

    private static int q(float v) { return (int) Math.floor(v * 100 + .637); }

    public static String dir(Vector3f n) {
        float x = Math.abs(n.x), y = Math.abs(n.y), z = Math.abs(n.z);
        return y > x - 1e-3f && y > z - 1e-3f ? n.y > 0 ? "up" : "down" : z > x - 1e-3f ? n.z > 0 ? "south" : "north" : n.x > 0 ? "east" : "west";
    }

    public static String name(String offset, Vector3f[] canon, Vector3f n, int w, int h) {
        float x0 = 9e9f, y0 = 9e9f, z0 = 9e9f, x1 = -9e9f, y1 = -9e9f, z1 = -9e9f;
        for (Vector3f p : canon) { x0 = Math.min(x0, p.x); y0 = Math.min(y0, p.y); z0 = Math.min(z0, p.z); x1 = Math.max(x1, p.x); y1 = Math.max(y1, p.y); z1 = Math.max(z1, p.z); }
        StringBuilder s = new StringBuilder(offset).append('/').append(dir(n)).append('/').append(q(x0)).append(',').append(q(y0)).append(',').append(q(z0))
                .append(',').append(q(x1)).append(',').append(q(y1)).append(',').append(q(z1));
        if (Math.max(Math.abs(n.x), Math.max(Math.abs(n.y), Math.abs(n.z))) < .999f) s.append('/').append(q(n.x)).append(',').append(q(n.y)).append(',').append(q(n.z));
        return s.append('/').append(w).append('x').append(h).toString();
    }
}
