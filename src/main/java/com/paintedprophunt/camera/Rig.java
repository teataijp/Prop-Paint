package com.paintedprophunt.camera;

/**
 * Third person rig: chosen zoom, its smooth animation, collision, first person at the inward end. Pure state and maths.
 * The chosen notch only ever changes through zoom(); walls act on the current distance alone.
 */
public final class Rig {
    /** Distances for a body of about player size. Notch 0 is first person. */
    private static final double[] LADDER = {0, 1.5, 2, 2.6, 3.2, 4, 5, 6.2, 7.6, 9};
    public static final int DEFAULT = 5, MAX = LADDER.length - 1;

    /** What the camera looks at. eye and height are above the feet at x y z. */
    public static final class Body { public double x, y, z, eye, height, width; public boolean hanging; }

    private final Boom boom = new Boom();
    private final int min;
    private final double[] e = new double[3];
    private int notch = DEFAULT;
    private double dist, blend, eye, height, lift, hold;
    private boolean fresh = true, squeezed, hidden, eyes;

    /** firstPerson = false gives a spectator rig that never enters the body. */
    public Rig(boolean firstPerson) { min = firstPerson ? 0 : 1; }

    /** Pins the view to the eyes, whatever the chosen zoom; zoom() does nothing meanwhile. */
    public void pinToEyes(boolean on) { if (eyes != on) { eyes = on; fresh = true; } }
    public void zoom(int notchesOut) { if (!eyes) notch = Math.max(min, Math.min(MAX, notch + notchesOut)); }
    public int notch() { return eyes ? 0 : notch; }
    public double distance() { return dist; }
    /** The view is inside or at the eyes of the body, so the body must not be drawn. */
    public boolean firstPerson() { return hidden; }
    /** Back to the default zoom, for a new match or role. */
    public void reset() { notch = DEFAULT; fresh = true; }
    /** Skip smoothing on the next frame: another body or a cut from another camera. Keeps the zoom. */
    public void cut() { fresh = true; }

    public static double size(double height) { return Math.max(0.6, Math.min(1.6, 0.6 + 0.4 * height / 1.8)); }

    /** From the eyes to a point just clear of the body, so its own shape does not cover the crosshair. */
    private static double lift(Body b, double by) {
        double gap = 0.12 + 0.15 * Math.min(b.height, 1.5) + 0.03 * b.height;
        // Looking down, the line of sight sinks in front of the pivot and must still pass over the front edge of the body.
        double slope = Math.max(0, b.hanging ? -by : by) / Math.sqrt(Math.max(1e-3, 1 - by * by));
        gap += Math.min(1, (b.width / 2 + 0.05) * slope);
        return b.hanging ? -(b.eye + gap) : Math.max(0, b.height - b.eye) + gap;
    }

    /** Advances smoothing by dt seconds. back is the unit vector from the pivot to the camera. */
    public void step(Boom.Solids s, Body b, double bx, double by, double bz, double r, double dt) {
        if (fresh) { eye = b.eye; height = b.height; lift = lift(b, by); hold = 0; squeezed = false; }
        else { double k = 1 - Math.exp(-12 * dt); eye += (b.eye - eye) * k; height += (b.height - height) * k; lift += (lift(b, by) - lift) * k; }
        double size = size(height), want = LADDER[notch()] * size;
        pivot(s, b, r, 0);
        double limit = boom.sweep(s, e[0], e[1], e[2], bx, by, bz, Math.max(want, dist), r);
        squeezed = min == 0 && want > 0 && limit < (squeezed ? 0.75 : 0.45) * size;
        boolean fp = notch() == 0 || squeezed;
        double target = fp ? 0 : Math.min(want, limit);
        if (fresh) { dist = target; blend = fp ? 1 : 0; }
        if (limit < dist - 1e-3) hold = 0.12;
        dist = Math.min(dist, limit);
        // Recovery waits a moment, so a row of fence posts does not make the view pump.
        if (target < dist) dist = near(target + (dist - target) * Math.exp(-16 * dt), target);
        else if (hold > 0) hold -= dt;
        else dist = near(target + (dist - target) * Math.exp(-9 * dt), target);
        double to = fp ? 1 : 0;
        blend = near(to + (blend - to) * Math.exp(-18 * dt), to);
        fresh = false;
        place(s, b, bx, by, bz, r, e);
        double grow = hidden ? 0.22 : 0.1, w = b.width / 2 + grow;
        hidden = min == 0 && (fp && blend > 0.9 && dist < 0.1
                || Math.abs(e[0] - b.x) < w && Math.abs(e[2] - b.z) < w && e[1] > b.y - grow && e[1] < b.y + height + grow);
    }

    private static double near(double v, double target) { return Math.abs(v - target) < 0.004 ? target : v; }

    private void pivot(Boom.Solids s, Body b, double r, double blend) {
        e[0] = b.x; e[1] = b.y + eye; e[2] = b.z;
        boom.clear(s, e, r);
        double l = lift * (1 - blend);
        if (Math.abs(l) > 1e-6) e[1] += Math.signum(l) * boom.sweep(s, e[0], e[1], e[2], 0, Math.signum(l), 0, Math.abs(l), r);
    }

    /** Camera position for the present smoothing state; changes nothing. */
    public void place(Boom.Solids s, Body b, double bx, double by, double bz, double r, double[] out) {
        pivot(s, b, r, blend);
        double d = boom.sweep(s, e[0], e[1], e[2], bx, by, bz, dist, r);
        double x = e[0] + bx * d, y = e[1] + by * d, z = e[2] + bz * d;
        out[0] = x; out[1] = y; out[2] = z;
    }
}
