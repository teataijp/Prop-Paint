package com.paintedprophunt.editor;

import com.paintedprophunt.camera.Boom;

/**
 * The editor's camera: circles the model, pans a little, zooms towards the middle. Every way it can go is swept through the world from inside
 * the model outwards, pan included, so it can neither enter nor pass a wall. Pure maths; angles are Minecraft's yaw and pitch.
 */
public final class Orbit {
    /** Farthest inspection distance beyond the model's own size. */
    public static final double FAR = 4;
    private final Boom boom = new Boom();
    private double yaw, pitch, wantYaw, wantPitch, dist, want, shown;
    private final double[] pan = new double[3], wantPan = new double[3], pivot = new double[3], back = new double[3], right = new double[3], up = new double[3];
    private boolean fresh = true, tight;
    /** NaN: all around. Otherwise the yaw that looks straight at a picture, and the camera stays on its side of the wall. */
    private double ahead = Double.NaN;
    private static final double ASIDE = 78;
    public double x, y, z;

    /** Starts from the view the player just had. */
    public void begin(double yaw, double pitch, double distance, double radius, double fov) {
        this.yaw = wantYaw = yaw; this.pitch = wantPitch = clamp(pitch, -88, 88); want = fit(radius, fov); shown = dist = Math.min(distance, radius + FAR);
        for (int i = 0; i < 3; i++) pan[i] = wantPan[i] = 0;
        fresh = true; ahead = Double.NaN;
    }
    /** From now on only this side: yaw looks into the wall. straight: begins there, right in front of the middle. */
    public void face(double yaw, boolean straight, double radius, double fov) {
        ahead = yaw;
        if (straight) { this.yaw = wantYaw = yaw; pitch = wantPitch = 0; want = shown = dist = fit(radius, fov) * 1.25; fresh = true; } else limit();
    }
    public void free() { ahead = Double.NaN; }
    private void limit() {
        if (Double.isNaN(ahead)) return;
        double off = Math.IEEEremainder(wantYaw - ahead, 360); wantYaw = ahead + clamp(off, -ASIDE, ASIDE); wantPitch = clamp(wantPitch, -ASIDE, ASIDE);
        yaw = wantYaw + clamp(Math.IEEEremainder(yaw - wantYaw, 360), -180, 180);
    }
    /** The model fills about two thirds of the height. */
    public static double fit(double radius, double fov) { return radius / Math.sin(Math.toRadians(fov) / 2) * 1.3 + .1; }

    public void rotate(double dYaw, double dPitch) { wantYaw += dYaw; wantPitch = clamp(wantPitch + dPitch, -88, 88); limit(); }
    /** Positive notches go closer. */
    public void zoom(double notches, Turn model) {
        double lo = model.skin(back) + .06;
        want = clamp(lo + (Math.max(want, lo + .02) - lo) * Math.pow(.84, notches), lo + .02, model.radius() + FAR);
    }
    /** Moves the view by screen heights, at the depth of the model. */
    public void pan(double rightHeights, double upHeights, double fov, double radius) {
        double k = 2 * Math.tan(Math.toRadians(fov) / 2) * Math.max(.2, dist), l = 0, max = radius * .9 + .2;
        for (int i = 0; i < 3; i++) { wantPan[i] += (right[i] * rightHeights + up[i] * upHeights) * k; l += wantPan[i] * wantPan[i]; }
        l = Math.sqrt(l);
        if (l > max) for (int i = 0; i < 3; i++) wantPan[i] *= max / l;
    }
    public void resetPan() { java.util.Arrays.fill(wantPan, 0); }
    public boolean panned() { return Math.abs(wantPan[0]) + Math.abs(wantPan[1]) + Math.abs(wantPan[2]) > .02; }
    /** A wall leaves no room to look at the model from this side. */
    public boolean tight() { return tight; }
    public float yaw() { return (float) yaw; }
    public float pitch() { return (float) pitch; }
    public double distance() { return dist; }
    public double[] right() { return right; }
    public double[] up() { return up; }
    /** From the model to the camera. */
    public double[] back() { return back; }

    private void axes() {
        double a = Math.toRadians(yaw), b = Math.toRadians(pitch), ca = Math.cos(a), sa = Math.sin(a), cb = Math.cos(b), sb = Math.sin(b);
        back[0] = sa * cb; back[1] = sb; back[2] = -ca * cb;
        right[0] = -ca; right[1] = 0; right[2] = -sa;
        up[0] = -sa * sb; up[1] = cb; up[2] = ca * sb;
    }

    /** Once per frame. fov and aspect are the picture's. */
    public void step(double dt, Boom.Solids solids, Turn model, double fov, double aspect) {
        double k = 1 - Math.exp(-24 * dt), r = Boom.radius(Math.max(fov, 60), aspect);
        yaw += (wantYaw - yaw) * k; pitch += (wantPitch - pitch) * k;
        for (int i = 0; i < 3; i++) pan[i] += (wantPan[i] - pan[i]) * k;
        axes();
        model.centre(pivot); boom.clear(solids, pivot, r);
        double l = Math.sqrt(pan[0] * pan[0] + pan[1] * pan[1] + pan[2] * pan[2]);
        if (l > 1e-4) { double go = boom.sweep(solids, pivot[0], pivot[1], pivot[2], pan[0] / l, pan[1] / l, pan[2] / l, l, r) / l; for (int i = 0; i < 3; i++) pivot[i] += pan[i] * go; }
        double skin = model.skin(back), goal = Math.max(want, skin + .08);
        shown += (goal - shown) * (1 - Math.exp(-14 * dt));
        double limit = boom.sweep(solids, pivot[0], pivot[1], pivot[2], back[0], back[1], back[2], Math.max(shown, dist), r);
        double to = Math.min(shown, limit);
        // in at once, out gently, so a row of posts does not make the view jump
        dist = fresh || to < dist ? to : to + (dist - to) * Math.exp(-14 * dt);
        dist = Math.min(dist, limit); tight = limit < skin + .05; fresh = false;
        x = pivot[0] + back[0] * dist; y = pivot[1] + back[1] * dist; z = pivot[2] + back[2] * dist;
    }
    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
}
