package com.paintedprophunt.remains;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.Appearance;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.codec.StreamDecoder;
import net.minecraft.network.codec.StreamMemberEncoder;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class RemainsNet {
    private RemainsNet() {}

    /** One body. torso is the chest's centre at the start, velocity is in blocks per second. rest is null while nobody knows where it lies. */
    public record Body(int serial, UUID player, String name, ResourceLocation level, Vec3 torso, float yaw, boolean lying, Vec3 velocity, Rest rest) {
        static void write(RegistryFriendlyByteBuf b, Body v) {
            b.writeVarInt(v.serial); b.writeUUID(v.player); b.writeUtf(v.name, 64); b.writeResourceLocation(v.level); b.writeVec3(v.torso); b.writeFloat(v.yaw); b.writeBoolean(v.lying); b.writeVec3(v.velocity);
            b.writeBoolean(v.rest != null); if (v.rest != null) v.rest.write(b);
        }
        static Body read(RegistryFriendlyByteBuf b) {
            return new Body(b.readVarInt(), b.readUUID(), b.readUtf(64), b.readResourceLocation(), b.readVec3(), b.readFloat(), b.readBoolean(), b.readVec3(), b.readBoolean() ? Rest.read(b) : null);
        }
        Body at(Rest r) { return new Body(serial, player, name, level, torso, yaw, lying, velocity, r); }
    }

    // ---- server to client ----
    /** The moment of the hit. form, origin and turn say where the painted shape stood (as FormService does), hit and dir where the shot went. */
    public record Fall(int match, Body body, Appearance form, Vec3 origin, float turn, float height, Vec3 hit, Vec3 dir, boolean report) implements CustomPacketPayload {
        public static final Type<Fall> TYPE = named("fall");
        public static final StreamCodec<RegistryFriendlyByteBuf, Fall> CODEC = codec((b, p) -> {
            b.writeVarInt(p.match); Body.write(b, p.body); Appearance.CODEC.encode(b, p.form); b.writeVec3(p.origin); b.writeFloat(p.turn); b.writeFloat(p.height); b.writeVec3(p.hit); b.writeVec3(p.dir); b.writeBoolean(p.report);
        }, b -> new Fall(b.readVarInt(), Body.read(b), Appearance.CODEC.decode(b), b.readVec3(), b.readFloat(), b.readFloat(), b.readVec3(), b.readVec3(), b.readBoolean()));
        @Override public Type<Fall> type() { return TYPE; }
    }
    /** All bodies of the round, for somebody who was not there. An empty list removes everything. */
    public record Bodies(int match, List<Body> bodies) implements CustomPacketPayload {
        public static final Type<Bodies> TYPE = named("bodies");
        public static final StreamCodec<RegistryFriendlyByteBuf, Bodies> CODEC = codec((b, p) -> { b.writeVarInt(p.match); b.writeVarInt(p.bodies.size()); for (Body x : p.bodies) Body.write(b, x); }, b -> {
            int m = b.readVarInt(), n = b.readVarInt();
            if (n < 0 || n > RemainsServer.MAX) throw new IllegalArgumentException("bodies " + n);
            List<Body> l = new ArrayList<>();
            for (int i = 0; i < n; i++) l.add(Body.read(b));
            return new Bodies(m, l);
        });
        @Override public Type<Bodies> type() { return TYPE; }
    }
    /** Where the body lies for everybody. */
    public record Lies(int match, int serial, Rest rest) implements CustomPacketPayload {
        public static final Type<Lies> TYPE = named("lies");
        public static final StreamCodec<RegistryFriendlyByteBuf, Lies> CODEC = codec((b, p) -> { b.writeVarInt(p.match); b.writeVarInt(p.serial); p.rest.write(b); }, b -> new Lies(b.readVarInt(), b.readVarInt(), Rest.read(b)));
        @Override public Type<Lies> type() { return TYPE; }
    }
    /** The one who was asked first is gone or silent: please report this body instead. */
    public record Ask(int match, int serial) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = named("ask");
        public static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = codec((b, p) -> { b.writeVarInt(p.match); b.writeVarInt(p.serial); }, b -> new Ask(b.readVarInt(), b.readVarInt()));
        @Override public Type<Ask> type() { return TYPE; }
    }

    // ---- client to server ----
    public record Report(int match, int serial, Rest rest) implements CustomPacketPayload {
        public static final Type<Report> TYPE = named("report");
        public static final StreamCodec<RegistryFriendlyByteBuf, Report> CODEC = codec((b, p) -> { b.writeVarInt(p.match); b.writeVarInt(p.serial); p.rest.write(b); }, b -> new Report(b.readVarInt(), b.readVarInt(), Rest.read(b)));
        @Override public Type<Report> type() { return TYPE; }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> named(String name) { return new CustomPacketPayload.Type<>(PaintedPropHunt.id("remains/" + name)); }
    private static <T> StreamCodec<RegistryFriendlyByteBuf, T> codec(BiConsumer<RegistryFriendlyByteBuf, T> w, StreamDecoder<RegistryFriendlyByteBuf, T> r) {
        StreamMemberEncoder<RegistryFriendlyByteBuf, T> e = (v, b) -> w.accept(b, v);
        return StreamCodec.ofMember(e, r);
    }

    /** Set by the client half only. */
    public static volatile Consumer<CustomPacketPayload> client = p -> {};

    static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToClient(Fall.TYPE, Fall.CODEC, (p, c) -> client.accept(p));
        r.playToClient(Bodies.TYPE, Bodies.CODEC, (p, c) -> client.accept(p));
        r.playToClient(Lies.TYPE, Lies.CODEC, (p, c) -> client.accept(p));
        r.playToClient(Ask.TYPE, Ask.CODEC, (p, c) -> client.accept(p));
        r.playToServer(Report.TYPE, Report.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer sp) RemainsServer.INSTANCE.report(sp, p); });
    }
}
