package com.paintedprophunt.taunt;

import com.paintedprophunt.PaintedPropHunt;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.codec.StreamDecoder;
import net.minecraft.network.codec.StreamMemberEncoder;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Wire format. Nothing here says who taunts: a note is a place and a sound. */
public final class TauntNet {
    private TauntNet() {}
    static final int PIECE = 8 << 10;

    // ---- client to server ----
    /** trial: the practice button on the desk. */
    public record Ask(int match, boolean trial) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = named("ask");
        public static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = codec((b, p) -> { b.writeVarInt(p.match); b.writeBoolean(p.trial); }, b -> new Ask(b.readVarInt(), b.readBoolean()));
        @Override public Type<Ask> type() { return TYPE; }
    }
    /** Clips of this pool the client has neither in memory nor on disk. */
    public record Want(int pool, List<UUID> clips) implements CustomPacketPayload {
        public static final Type<Want> TYPE = named("want");
        public static final StreamCodec<RegistryFriendlyByteBuf, Want> CODEC = codec((b, p) -> { b.writeVarInt(p.pool); b.writeVarInt(p.clips.size()); p.clips.forEach(b::writeUUID); }, b -> {
            int v = b.readVarInt(), n = limit(b.readVarInt(), TauntFolder.MAX_CLIPS);
            List<UUID> l = new ArrayList<>(n);
            for (int i = 0; i < n; i++) l.add(b.readUUID());
            return new Want(v, l);
        });
        @Override public Type<Want> type() { return TYPE; }
    }

    // ---- server to client ----
    public record Entry(UUID clip, int size) {}
    /** Every custom clip in use. */
    public record Pool(int pool, List<Entry> clips) implements CustomPacketPayload {
        public static final Type<Pool> TYPE = named("pool");
        public static final StreamCodec<RegistryFriendlyByteBuf, Pool> CODEC = codec((b, p) -> { b.writeVarInt(p.pool); b.writeVarInt(p.clips.size()); for (Entry e : p.clips) { b.writeUUID(e.clip); b.writeVarInt(e.size); } }, b -> {
            int v = b.readVarInt(), n = limit(b.readVarInt(), TauntFolder.MAX_CLIPS);
            List<Entry> l = new ArrayList<>(n);
            for (int i = 0; i < n; i++) l.add(new Entry(b.readUUID(), limit(b.readVarInt(), TauntFolder.MAX_BYTES)));
            return new Pool(v, l);
        });
        @Override public Type<Pool> type() { return TYPE; }
    }
    public record Piece(UUID clip, int offset, byte[] data) implements CustomPacketPayload {
        public static final Type<Piece> TYPE = named("piece");
        public static final StreamCodec<RegistryFriendlyByteBuf, Piece> CODEC = codec((b, p) -> { b.writeUUID(p.clip); b.writeVarInt(p.offset); b.writeByteArray(p.data); }, b -> new Piece(b.readUUID(), b.readVarInt(), b.readByteArray(PIECE)));
        @Override public Type<Piece> type() { return TYPE; }
    }
    /** builtin: the sound itself, or what replaces a clip this client cannot play. clip may be null. seed picks the variant, the same for everybody. */
    public record Note(double x, double y, double z, int builtin, UUID clip, float pitch, int seed) {}
    public record Play(int radius, List<Note> notes) implements CustomPacketPayload {
        public static final Type<Play> TYPE = named("play");
        public static final StreamCodec<RegistryFriendlyByteBuf, Play> CODEC = codec((b, p) -> {
            b.writeVarInt(p.radius); b.writeVarInt(p.notes.size());
            for (Note n : p.notes) { b.writeDouble(n.x); b.writeDouble(n.y); b.writeDouble(n.z); b.writeVarInt(n.builtin); b.writeBoolean(n.clip != null); if (n.clip != null) b.writeUUID(n.clip); b.writeFloat(n.pitch); b.writeInt(n.seed); }
        }, b -> {
            int r = b.readVarInt(), n = limit(b.readVarInt(), 1024);
            List<Note> l = new ArrayList<>();
            for (int i = 0; i < n; i++) l.add(new Note(b.readDouble(), b.readDouble(), b.readDouble(), b.readVarInt(), b.readBoolean() ? b.readUUID() : null, b.readFloat(), b.readInt()));
            return new Play(r, l);
        });
        @Override public Type<Play> type() { return TYPE; }
    }
    /** To a living hider in the last ten seconds, once a second. -1 takes the warning away. */
    public record Warn(int ticks) implements CustomPacketPayload {
        public static final Type<Warn> TYPE = named("warn");
        public static final StreamCodec<RegistryFriendlyByteBuf, Warn> CODEC = codec((b, p) -> b.writeVarInt(p.ticks + 1), b -> new Warn(b.readVarInt() - 1));
        @Override public Type<Warn> type() { return TYPE; }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> named(String name) { return new CustomPacketPayload.Type<>(PaintedPropHunt.id("taunt/" + name)); }
    private static <T> StreamCodec<RegistryFriendlyByteBuf, T> codec(BiConsumer<RegistryFriendlyByteBuf, T> w, StreamDecoder<RegistryFriendlyByteBuf, T> r) {
        StreamMemberEncoder<RegistryFriendlyByteBuf, T> e = (v, b) -> w.accept(b, v);
        return StreamCodec.ofMember(e, r);
    }
    private static int limit(int n, int max) { if (n < 0 || n > max) throw new IllegalArgumentException("taunt size " + n); return n; }

    /** Set by the client half only. */
    public static volatile Consumer<CustomPacketPayload> client = p -> {};

    static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        TauntServer s = TauntServer.INSTANCE;
        r.playToServer(Ask.TYPE, Ask.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer sp) s.ask(sp, p); });
        r.playToServer(Want.TYPE, Want.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer sp) s.want(sp, p); });
        r.playToClient(Pool.TYPE, Pool.CODEC, (p, c) -> client.accept(p));
        r.playToClient(Piece.TYPE, Piece.CODEC, (p, c) -> client.accept(p));
        r.playToClient(Play.TYPE, Play.CODEC, (p, c) -> client.accept(p));
        r.playToClient(Warn.TYPE, Warn.CODEC, (p, c) -> client.accept(p));
    }
}
