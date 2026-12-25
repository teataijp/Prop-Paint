package com.paintedprophunt.dev;

import com.paintedprophunt.core.paint.Canvas;
import com.paintedprophunt.core.paint.Painting;

import java.util.Arrays;

/** Short text form of a painting, so the same picture can be compared between server, owner, observers and results. */
public final class PaintSum {
    private PaintSum() {}

    /** Every face with at least one painted pixel: "id:WxH:painted:hash", ordered by id. Revision left out on purpose. */
    public static String of(Painting p) {
        if (p == null) return "none";
        StringBuilder s = new StringBuilder();
        p.faces().forEach((id, c) -> { int n = painted(c); if (n > 0) s.append(s.isEmpty() ? "" : " ").append(id).append(':').append(c.w).append('x').append(c.h).append(':').append(n).append(':').append(Integer.toHexString(Arrays.hashCode(c.px))); });
        return s.isEmpty() ? "none" : s.toString();
    }
    public static int painted(Canvas c) { int n = 0; if (c != null) for (int v : c.px) if (v != 0) n++; return n; }
}
