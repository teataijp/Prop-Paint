package com.paintedprophunt.form;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.Lock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.function.Consumer;

public final class FormNet {
    private FormNet() {}

    public enum Op { COPY_BLOCK, COPY_MOB, REVERT, HOLD, LET_GO, UNLOCK, LEFT, RIGHT }

    /** One request of a hider. aim is a point in the world, cell the block and entity the mob the client saw there; only used to refuse a different one.
     * model: with HOLD on a picture as a creature, the boxes of its resting model (see Lock.Sunk). */
    public record Act(int matchId, Op op, Vec3 aim, float yaw, BlockPos cell, int entity, java.util.List<net.minecraft.world.phys.AABB> model) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(PaintedPropHunt.id("form/act"));
        static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.of((b, a) -> {
            b.writeVarInt(a.matchId); b.writeEnum(a.op); b.writeVec3(a.aim); b.writeFloat(a.yaw); b.writeBlockPos(a.cell); b.writeVarInt(a.entity); Lock.Sunk.boxes(b, a.model);
        }, b -> new Act(b.readVarInt(), b.readEnum(Op.class), b.readVec3(), b.readFloat(), b.readBlockPos(), b.readVarInt(), Lock.Sunk.boxes(b)));
        public Act(int matchId, Op op, Vec3 aim, float yaw, BlockPos cell, int entity) { this(matchId, op, aim, yaw, cell, entity, java.util.List.of()); }
        public Act(int matchId, Op op, Vec3 aim, float yaw) { this(matchId, op, aim, yaw, BlockPos.ZERO, -1); }
        @Override public Type<Act> type() { return TYPE; }
    }

    /** A sunk hider wants to be at this place of the picture, in sixteenths. */
    public record Slide(int matchId, int u, int v) implements CustomPacketPayload {
        public static final Type<Slide> TYPE = new Type<>(PaintedPropHunt.id("form/slide"));
        static final StreamCodec<RegistryFriendlyByteBuf, Slide> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Slide::matchId, ByteBufCodecs.VAR_INT, Slide::u, ByteBufCodecs.VAR_INT, Slide::v, Slide::new);
        @Override public Type<Slide> type() { return TYPE; }
    }

    /** Owner only: ticks of the lock being held, of FormServer.LOCK_TICKS. */
    public record Progress(int ticks) implements CustomPacketPayload {
        public static final Type<Progress> TYPE = new Type<>(PaintedPropHunt.id("form/progress"));
        static final StreamCodec<RegistryFriendlyByteBuf, Progress> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Progress::ticks, Progress::new);
        @Override public Type<Progress> type() { return TYPE; }
    }

    /** Owner only: a request was refused. */
    public record Refused(int reason) implements CustomPacketPayload {
        public static final Type<Refused> TYPE = new Type<>(PaintedPropHunt.id("form/refused"));
        static final StreamCodec<RegistryFriendlyByteBuf, Refused> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Refused::reason, Refused::new);
        @Override public Type<Refused> type() { return TYPE; }
    }

    /** Set by the client half. */
    public static volatile Consumer<CustomPacketPayload> client = p -> {};

    static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToServer(Act.TYPE, Act.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer sp) FormServer.act(sp, p); });
        r.playToServer(Slide.TYPE, Slide.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer sp) FormServer.slide(sp, p); });
        r.playToClient(Progress.TYPE, Progress.CODEC, (p, c) -> client.accept(p));
        r.playToClient(Refused.TYPE, Refused.CODEC, (p, c) -> client.accept(p));
    }
}
