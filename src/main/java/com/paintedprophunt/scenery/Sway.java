package com.paintedprophunt.scenery;

import net.minecraft.network.FriendlyByteBuf;
import org.joml.Matrix4f;

/**
 * Motion of a piece of scenery, a pure function of the shared clock. angles in degrees, seconds per cycle, phase as a fraction of one cycle.
 * Positive turns run clockwise for somebody who looks against the axis (from above for y, like yaw). height: up and down, for every type.
 */
public record Sway(Type type, Axis axis, float speed, float degrees, float height, float seconds, float phase, float radius, float px, float py, float pz) {
    public enum Type { NONE, SPIN, SWING, BOB, ORBIT }
    public enum Axis { X, Y, Z }
    public static final Sway NONE = new Sway(Type.NONE, Axis.Y, 0, 0, 0, 4, 0, 0, 0, 0, 0);

    public boolean still() { return type == Type.NONE; }

    /** Seconds after which everything repeats, as far as drawing its outline is concerned. */
    double cycle() { return (type == Type.SPIN || type == Type.ORBIT) && speed != 0 ? 360 / Math.abs(speed) : seconds; }

    /** Multiplies the motion at this time (in seconds) onto a matrix that already stands at the piece. */
    public Matrix4f apply(Matrix4f m, double time) {
        if (still()) return m;
        double wave = Math.sin(2 * Math.PI * (time / seconds + phase));
        if (height != 0) m.translate(0, (float) (height * wave), 0);
        double turn = switch (type) { case SPIN, ORBIT -> (time * speed / 360 + phase) % 1 * 360; case SWING -> degrees * wave; default -> 0; };
        if (type == Type.BOB) return m;
        m.translate(px, py, pz).rotate((float) -Math.toRadians(turn), axis == Axis.X ? 1 : 0, axis == Axis.Y ? 1 : 0, axis == Axis.Z ? 1 : 0).translate(-px, -py, -pz);
        if (type != Type.ORBIT) return m;
        // round x or z the piece stays upright, like the cabins of a ferris wheel
        return axis == Axis.Y ? m.translate(0, 0, radius) : m.translate(0, radius, 0).rotate((float) Math.toRadians(turn), axis == Axis.X ? 1 : 0, 0, axis == Axis.Z ? 1 : 0);
    }

    void write(FriendlyByteBuf b) {
        b.writeByte(type.ordinal());
        if (still()) return;
        b.writeByte(axis.ordinal()); for (float f : new float[]{speed, degrees, height, seconds, phase, radius, px, py, pz}) b.writeFloat(f);
    }
    static Sway read(FriendlyByteBuf b) {
        Type t = Type.values()[Math.floorMod(b.readByte(), 5)];
        return t == Type.NONE ? NONE : new Sway(t, Axis.values()[Math.floorMod(b.readByte(), 3)], b.readFloat(), b.readFloat(), b.readFloat(), Math.max(.05f, b.readFloat()), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat());
    }
}
