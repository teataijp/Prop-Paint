package com.paintedprophunt.api;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;

/**
 * How head and limbs stood at the last moment of a disguise, for humanoids and mobs. headTurn is relative to the body, in degrees; limb is the
 * position in the walking cycle and stride how far the legs swing (0 standing to 1). Blocks and locked bodies have none.
 */
public record FinalPose(float headTurn, float pitch, float limb, float stride) {
    public static final FinalPose NONE = new FinalPose(0, 0, 0, 0);
    public static final StreamCodec<ByteBuf, FinalPose> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, FinalPose::headTurn, ByteBufCodecs.FLOAT, FinalPose::pitch, ByteBufCodecs.FLOAT, FinalPose::limb, ByteBufCodecs.FLOAT, FinalPose::stride, FinalPose::new);

    /** Values from a file or the network cannot break a model. */
    public FinalPose {
        headTurn = Float.isFinite(headTurn) ? Mth.wrapDegrees(headTurn) : 0; pitch = Float.isFinite(pitch) ? Mth.clamp(pitch, -90, 90) : 0;
        limb = Float.isFinite(limb) ? limb % 100_000 : 0; stride = Float.isFinite(stride) ? Mth.clamp(stride, 0, 1) : 0;
    }
}
