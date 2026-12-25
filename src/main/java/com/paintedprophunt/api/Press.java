package com.paintedprophunt.api;

/** How a body is pressed into a picture. The one rule for drawing, painting, sight and bullets. Pure. */
public final class Press {
    private Press() {}
    /** Everything lies between a tenth and nine tenths of one Minecraft pixel in front of the picture plane. */
    public static final double LOW = 0.1 / 16, HIGH = 0.9 / 16;

    /** d: how far a point stands out towards the room; min and max: the same for the whole form. Order is kept, a flat form lies in the middle. */
    public static double depth(double d, double min, double max) {
        double k = max - min < 1e-6 ? 0.5 : (d - min) / (max - min);
        return LOW + (HIGH - LOW) * Math.max(0, Math.min(1, k));
    }
}
