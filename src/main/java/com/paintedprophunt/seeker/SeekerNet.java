package com.paintedprophunt.seeker;

import com.paintedprophunt.PaintedPropHunt;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.UUID;
import java.util.function.Consumer;

public final class SeekerNet {
    private SeekerNet() {}
    /** Set by the client half. */
    public static volatile Consumer<CustomPacketPayload> client = p -> {};

    /** The trigger was pulled: this is the camera the shooter looks through. Never says what was hit. */
    public record Fire(int matchId, int seq, Vec3 cam, float yaw, float pitch) implements CustomPacketPayload {
        public static final Type<Fire> TYPE = new Type<>(PaintedPropHunt.id("seeker/fire"));
        public static final StreamCodec<FriendlyByteBuf, Fire> CODEC = StreamCodec.of((b, v) -> { b.writeVarInt(v.matchId); b.writeVarInt(v.seq); b.writeVec3(v.cam); b.writeFloat(v.yaw); b.writeFloat(v.pitch); },
                b -> new Fire(b.readVarInt(), b.readVarInt(), b.readVec3(), b.readFloat(), b.readFloat()));
        @Override public Type<Fire> type() { return TYPE; }
    }
    /** Shift went down or up. */
    public record Lie(int matchId, boolean down) implements CustomPacketPayload {
        public static final Type<Lie> TYPE = new Type<>(PaintedPropHunt.id("seeker/lie"));
        public static final StreamCodec<FriendlyByteBuf, Lie> CODEC = StreamCodec.of((b, v) -> { b.writeVarInt(v.matchId); b.writeBoolean(v.down); }, b -> new Lie(b.readVarInt(), b.readBoolean()));
        @Override public Type<Lie> type() { return TYPE; }
    }
    /** The owner's rifle. seq: the request this answers, 0 for none. */
    public record Own(int matchId, int seq, boolean fired, int ammo, int cooldown) implements CustomPacketPayload {
        public static final Type<Own> TYPE = new Type<>(PaintedPropHunt.id("seeker/own"));
        public static final StreamCodec<FriendlyByteBuf, Own> CODEC = StreamCodec.of((b, v) -> { b.writeVarInt(v.matchId); b.writeVarInt(v.seq); b.writeBoolean(v.fired); b.writeVarInt(v.ammo + 1); b.writeVarInt(v.cooldown); },
                b -> new Own(b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readVarInt() - 1, b.readVarInt()));
        @Override public Type<Own> type() { return TYPE; }
    }
    /** Somebody fired. Everybody gets one per accepted shot, except the shooter, who has drawn it already. Ends at the first impact and says nothing about what that was. */
    public record Shot(int matchId, UUID shooter, Vec3 from, Vec3 to) implements CustomPacketPayload {
        public static final Type<Shot> TYPE = new Type<>(PaintedPropHunt.id("seeker/shot"));
        public static final StreamCodec<FriendlyByteBuf, Shot> CODEC = StreamCodec.of((b, v) -> { b.writeVarInt(v.matchId); UUIDUtil.STREAM_CODEC.encode(b, v.shooter); b.writeVec3(v.from); b.writeVec3(v.to); },
                b -> new Shot(b.readVarInt(), UUIDUtil.STREAM_CODEC.decode(b), b.readVec3(), b.readVec3()));
        @Override public Type<Shot> type() { return TYPE; }
    }
    /** A seeker takes up the rifle. */
    public record Raise(UUID seeker) implements CustomPacketPayload {
        public static final Type<Raise> TYPE = new Type<>(PaintedPropHunt.id("seeker/raise"));
        public static final StreamCodec<FriendlyByteBuf, Raise> CODEC = StreamCodec.of((b, v) -> UUIDUtil.STREAM_CODEC.encode(b, v.seeker), b -> new Raise(UUIDUtil.STREAM_CODEC.decode(b)));
        @Override public Type<Raise> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToServer(Fire.TYPE, Fire.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer sp) RifleServer.INSTANCE.fire(sp, p); });
        r.playToServer(Lie.TYPE, Lie.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer sp) RifleServer.INSTANCE.lie(sp, p); });
        r.playToClient(Own.TYPE, Own.CODEC, (p, c) -> client.accept(p));
        r.playToClient(Shot.TYPE, Shot.CODEC, (p, c) -> client.accept(p));
        r.playToClient(Raise.TYPE, Raise.CODEC, (p, c) -> client.accept(p));
    }
}
