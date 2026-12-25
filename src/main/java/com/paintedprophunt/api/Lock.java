package com.paintedprophunt.api;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * A committed surface lock. cell: the anchor block's cell. support: direction from the cell to what carries it. turns: quarter turns (clockwise from
 * above) of forms that are not grid blocks. sunk: null, or the body is pressed flat into a picture; then it fills no cell and cell only says roughly where.
 */
public record Lock(BlockPos cell, Direction support, int turns, Sunk sunk) {
    public Lock(BlockPos cell, Direction support, int turns) { this(cell, support, turns, null); }

    /**
     * Place inside a MapService.Canvas, complete in itself so that nobody needs the picture to draw or hit the body. corner and facing are the canvas'.
     * u, v: sixteenths of a block from the corner to the right and up, to the form's origin (bottom centre of the anchor cell or feet).
     * boxes: only for creatures, whose models a server does not have: the parts of the resting model, unturned, relative to the feet.
     */
    public record Sunk(String canvas, Vec3 corner, Direction facing, int u, int v, List<AABB> boxes) {
        public static final int STEPS = 16, MAX_BOXES = 64;
        public Sunk { boxes = List.copyOf(boxes); }
        /** To the right for somebody who looks at the picture. */
        public Direction right() { return facing.getCounterClockWise(); }
        /** Point of the picture plane, in sixteenths from the corner. */
        public Vec3 at(double u, double v) { Direction r = right(); return corner.add(r.getStepX() * u / STEPS, v / STEPS, r.getStepZ() * u / STEPS); }
        public Vec3 origin() { return at(u, v); }
        /** Where the entity stands: a hair in front of the picture. */
        public Vec3 feet() { return origin().add(facing.getStepX() * FEET, 0, facing.getStepZ() * FEET); }
        public Sunk to(int u, int v) { return new Sunk(canvas, corner, facing, u, v, boxes); }
        private static final double FEET = 0.03;

        static void write(RegistryFriendlyByteBuf b, Sunk s) {
            b.writeUtf(s.canvas, 256); b.writeVec3(s.corner); b.writeEnum(s.facing); b.writeVarInt(s.u + 4096); b.writeVarInt(s.v + 4096); boxes(b, s.boxes);
        }
        static Sunk read(RegistryFriendlyByteBuf b) { return new Sunk(b.readUtf(256), b.readVec3(), b.readEnum(Direction.class), b.readVarInt() - 4096, b.readVarInt() - 4096, boxes(b)); }
        public static void boxes(net.minecraft.network.FriendlyByteBuf b, List<AABB> l) {
            b.writeVarInt(l.size());
            for (AABB x : l) { b.writeFloat((float) x.minX); b.writeFloat((float) x.minY); b.writeFloat((float) x.minZ); b.writeFloat((float) x.maxX); b.writeFloat((float) x.maxY); b.writeFloat((float) x.maxZ); }
        }
        public static List<AABB> boxes(net.minecraft.network.FriendlyByteBuf b) {
            int n = b.readVarInt();
            if (n < 0 || n > MAX_BOXES) throw new io.netty.handler.codec.DecoderException("boxes " + n);
            List<AABB> l = new ArrayList<>(n);
            for (int i = 0; i < n; i++) l.add(new AABB(b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat()));
            return l;
        }
    }

    /** The same lock at another place of its picture. */
    public Lock slid(int u, int v) { Sunk s = sunk.to(u, v); return new Lock(BlockPos.containing(s.feet()), support, turns, s); }

    private static final StreamCodec<RegistryFriendlyByteBuf, Sunk> SUNK = StreamCodec.of(Sunk::write, Sunk::read);
    public static final StreamCodec<RegistryFriendlyByteBuf, Lock> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Lock::cell, Direction.STREAM_CODEC, Lock::support, ByteBufCodecs.VAR_INT, Lock::turns,
            ByteBufCodecs.optional(SUNK), l -> java.util.Optional.ofNullable(l.sunk), (c, d, t, s) -> new Lock(c, d, t, s.orElse(null)));
}
