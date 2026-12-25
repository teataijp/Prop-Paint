package com.paintedprophunt.api;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** A committed surface lock. cell: the anchor block's cell. support: direction from the cell to what carries it. turns: quarter turns (clockwise from above) of forms that are not grid blocks. */
public record Lock(BlockPos cell, Direction support, int turns) {
    public static final StreamCodec<RegistryFriendlyByteBuf, Lock> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Lock::cell, Direction.STREAM_CODEC, Lock::support, ByteBufCodecs.VAR_INT, Lock::turns, Lock::new);
}
