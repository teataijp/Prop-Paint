package com.paintedprophunt.core.paint;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.VarInt;

/** What an editor asks the server to do, in order. Each one has a sequence number inside its editor session. */
public sealed interface PaintAction {
    /** Part of a gesture. All ops of a gesture are on one face and form one undo step. */
    record Draw(int gesture, PaintOp op) implements PaintAction {}
    record End(int gesture) implements PaintAction {}
    record Step(boolean redo) implements PaintAction {}

    /** Upper bound of the encoded size, for packet and queue limits. */
    default int bytes() {
        if (!(this instanceof Draw d)) return 6;
        return 24 + switch (d.op) { case PaintOp.Stroke s -> s.points().length * 2; case PaintOp.Fill f -> 0; case PaintOp.Paste p -> p.px().length * 3 + p.px().length / 8; case PaintOp.Region r -> r.px().length * 3; };
    }

    static void write(ByteBuf b, PaintAction a) {
        switch (a) {
            case Draw d -> { b.writeByte(0); VarInt.write(b, d.gesture); PaintCodec.writeOp(b, d.op); }
            case End e -> { b.writeByte(1); VarInt.write(b, e.gesture); }
            case Step s -> b.writeByte(s.redo ? 3 : 2);
        }
    }
    static PaintAction read(ByteBuf b) {
        int k = b.readUnsignedByte();
        return switch (k) {
            case 0 -> new Draw(VarInt.read(b), PaintCodec.readOp(b));
            case 1 -> new End(VarInt.read(b));
            case 2, 3 -> new Step(k == 3);
            default -> throw new IllegalArgumentException("paint action " + k);
        };
    }
}
