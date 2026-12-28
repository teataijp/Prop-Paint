package com.paintedprophunt.camera;

/** A flying camera that nothing lets through: its cube is swept along one axis after the other, so it slides along walls instead of sticking to them. Pure state and maths. */
public final class Drift {
    public static final double SPEED = 9;
    private final Boom boom = new Boom();
    public final double[] at = new double[3], v = new double[3];

    public void start(double x, double y, double z) { at[0] = x; at[1] = y; at[2] = z; v[0] = v[1] = v[2] = 0; }

    public boolean buried(Boom.Solids s) { return boom.buried(s, at[0], at[1], at[2]); }

    /** wish is the wanted direction, at most of length 1. False when something solid now stands where the camera is. */
    public boolean step(Boom.Solids s, double wx, double wy, double wz, double r, double dt) {
        if (buried(s)) return false;
        double k = 1 - Math.exp(-14 * dt);
        v[0] += (wx * SPEED - v[0]) * k; v[1] += (wy * SPEED - v[1]) * k; v[2] += (wz * SPEED - v[2]) * k;
        for (int a = 0; a < 3; a++) {
            double want = Math.abs(v[a] * dt), sign = Math.signum(v[a]);
            if (want < 1e-7) continue;
            double go = boom.sweep(s, at[0], at[1], at[2], a == 0 ? sign : 0, a == 1 ? sign : 0, a == 2 ? sign : 0, want, r);
            at[a] += sign * go;
            if (go < want - 1e-6) v[a] = 0;
        }
        return true;
    }
}
