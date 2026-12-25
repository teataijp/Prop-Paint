package com.paintedprophunt.paint;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.core.paint.PaintAction;
import com.paintedprophunt.core.paint.PaintCodec;
import com.paintedprophunt.core.paint.PaintOp;
import com.paintedprophunt.core.paint.PaintReplica;
import io.netty.buffer.Unpooled;
import net.minecraft.core.UUIDUtil;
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

/** Wire format. Paintings are named by a number the server gives out once, so a stroke costs a few bytes. */
public final class PaintNet {
    private PaintNet() {}
    static final int MAX_ACTIONS = 128, MAX_FORM = 128, MAX_BLOB = 40_000;

    /** Why the server refused or ended something. Text: paint.paintedprophunt.problem.(name in lower case). */
    public enum Reason { NONE, STALE, NOT_ALLOWED, FORM_CHANGED, FROZEN, PAUSED, PASTE_OFF, COLLABORATION_OFF, ENDED, INVALID, OVERLOAD, RESET }
    public enum Ask { REQUEST, ACCEPT, DECLINE, END }
    /** Relation of the receiver to another hider. MAY_PAINT: I may paint them. GUEST: they may paint me. */
    public enum Relation { INCOMING, OUTGOING, MAY_PAINT, GUEST }

    // ---- client to server ----
    public record Open(int session, int match, UUID target, String form) implements CustomPacketPayload {
        public static final Type<Open> TYPE = named("open");
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = codec((b, p) -> { b.writeVarInt(p.session); b.writeVarInt(p.match); b.writeUUID(p.target); b.writeUtf(p.form, MAX_FORM); },
                b -> new Open(b.readVarInt(), b.readVarInt(), b.readUUID(), b.readUtf(MAX_FORM)));
        @Override public Type<Open> type() { return TYPE; }
    }
    public record Edit(int session, int match, int firstSeq, List<PaintAction> actions) implements CustomPacketPayload {
        public static final Type<Edit> TYPE = named("edit");
        public static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = codec((b, p) -> {
            b.writeVarInt(p.session); b.writeVarInt(p.match); b.writeVarInt(p.firstSeq); b.writeVarInt(p.actions.size());
            for (PaintAction a : p.actions) PaintAction.write(b, a);
        }, b -> {
            int s = b.readVarInt(), m = b.readVarInt(), f = b.readVarInt(), n = limit(b.readVarInt(), MAX_ACTIONS);
            List<PaintAction> l = new ArrayList<>(n);
            for (int i = 0; i < n; i++) l.add(PaintAction.read(b));
            return new Edit(s, m, f, l);
        });
        @Override public Type<Edit> type() { return TYPE; }
    }
    public record Close(int session) implements CustomPacketPayload {
        public static final Type<Close> TYPE = named("close");
        public static final StreamCodec<RegistryFriendlyByteBuf, Close> CODEC = codec((b, p) -> b.writeVarInt(p.session), b -> new Close(b.readVarInt()));
        @Override public Type<Close> type() { return TYPE; }
    }
    public record Resync(int[] handles) implements CustomPacketPayload {
        public static final Type<Resync> TYPE = named("resync");
        public static final StreamCodec<RegistryFriendlyByteBuf, Resync> CODEC = codec((b, p) -> b.writeVarIntArray(p.handles), b -> new Resync(b.readVarIntArray(256)));
        @Override public Type<Resync> type() { return TYPE; }
    }
    public record Collaborate(int match, Ask ask, UUID other) implements CustomPacketPayload {
        public static final Type<Collaborate> TYPE = named("collaborate");
        public static final StreamCodec<RegistryFriendlyByteBuf, Collaborate> CODEC = codec((b, p) -> { b.writeVarInt(p.match); b.writeEnum(p.ask); b.writeUUID(p.other); },
                b -> new Collaborate(b.readVarInt(), b.readEnum(Ask.class), b.readUUID()));
        @Override public Type<Collaborate> type() { return TYPE; }
    }

    // ---- server to client ----
    /** Accepted ops of one painting in revision order. player and form come along when the painting is new, otherwise null. */
    public record Batch(int handle, UUID player, String form, int first, List<PaintOp> ops) {}
    /** Already encoded, because everybody gets the same bytes. */
    public record Live(byte[] data) implements CustomPacketPayload {
        public static final Type<Live> TYPE = named("live");
        public static final StreamCodec<RegistryFriendlyByteBuf, Live> CODEC = codec((b, p) -> b.writeByteArray(p.data), b -> new Live(b.readByteArray(MAX_BLOB)));
        @Override public Type<Live> type() { return TYPE; }
        public List<Batch> batches() {
            var b = new net.minecraft.network.FriendlyByteBuf(Unpooled.wrappedBuffer(data));
            List<Batch> out = new ArrayList<>();
            while (b.isReadable()) {
                int h = b.readVarInt();
                UUID id = null; String form = null;
                if ((h & 1) != 0) { id = b.readUUID(); form = b.readUtf(MAX_FORM); }
                int first = b.readVarInt(), n = b.readVarInt();
                List<PaintOp> ops = new ArrayList<>();
                for (int i = 0; i < n; i++) ops.add(PaintCodec.readOp(b));
                out.add(new Batch(h >>> 1, id, form, first, ops));
            }
            return out;
        }
    }
    /** Every action up to seq was dealt with. reason: the last refusal among them, or NONE. */
    public record Ack(int session, int seq, int undo, int redo, Reason reason) implements CustomPacketPayload {
        public static final Type<Ack> TYPE = named("ack");
        public static final StreamCodec<RegistryFriendlyByteBuf, Ack> CODEC = codec((b, p) -> { b.writeVarInt(p.session); b.writeVarInt(p.seq); b.writeVarInt(p.undo); b.writeVarInt(p.redo); b.writeEnum(p.reason); },
                b -> new Ack(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readEnum(Reason.class)));
        @Override public Type<Ack> type() { return TYPE; }
    }
    /** NONE answers the client's own Close. */
    public record Closed(int session, Reason reason) implements CustomPacketPayload {
        public static final Type<Closed> TYPE = named("closed");
        public static final StreamCodec<RegistryFriendlyByteBuf, Closed> CODEC = codec((b, p) -> { b.writeVarInt(p.session); b.writeEnum(p.reason); }, b -> new Closed(b.readVarInt(), b.readEnum(Reason.class)));
        @Override public Type<Closed> type() { return TYPE; }
    }
    /** Everything that exists. The client asks for what it lacks. */
    public record Index(List<PaintReplica.Def> defs) implements CustomPacketPayload {
        public static final Type<Index> TYPE = named("index");
        public static final StreamCodec<RegistryFriendlyByteBuf, Index> CODEC = codec((b, p) -> {
            b.writeVarInt(p.defs.size());
            for (var d : p.defs) { b.writeVarInt(d.handle()); UUIDUtil.STREAM_CODEC.encode(b, d.player()); b.writeUtf(d.form(), MAX_FORM); b.writeVarInt(d.revision()); }
        }, b -> {
            int n = limit(b.readVarInt(), 1 << 16);
            List<PaintReplica.Def> l = new ArrayList<>();
            for (int i = 0; i < n; i++) l.add(new PaintReplica.Def(b.readVarInt(), b.readUUID(), b.readUtf(MAX_FORM), b.readVarInt()));
            return new Index(l);
        });
        @Override public Type<Index> type() { return TYPE; }
    }
    public record Chunk(int handle, int revision, boolean first, boolean last, byte[] tiles) implements CustomPacketPayload {
        public static final Type<Chunk> TYPE = named("chunk");
        public static final StreamCodec<RegistryFriendlyByteBuf, Chunk> CODEC = codec((b, p) -> { b.writeVarInt(p.handle); b.writeVarInt(p.revision); b.writeByte((p.first ? 1 : 0) | (p.last ? 2 : 0)); b.writeByteArray(p.tiles); },
                b -> { int h = b.readVarInt(), r = b.readVarInt(), f = b.readByte(); return new Chunk(h, r, (f & 1) != 0, (f & 2) != 0, b.readByteArray(MAX_BLOB)); });
        @Override public Type<Chunk> type() { return TYPE; }
    }
    public record Drop(int[] handles) implements CustomPacketPayload {
        public static final Type<Drop> TYPE = named("drop");
        public static final StreamCodec<RegistryFriendlyByteBuf, Drop> CODEC = codec((b, p) -> b.writeVarIntArray(p.handles), b -> new Drop(b.readVarIntArray()));
        @Override public Type<Drop> type() { return TYPE; }
    }
    public record Partner(UUID other, Relation relation) {}
    /** The receiver's own collaboration state, complete. */
    public record Partners(List<Partner> list) implements CustomPacketPayload {
        public static final Type<Partners> TYPE = named("partners");
        public static final StreamCodec<RegistryFriendlyByteBuf, Partners> CODEC = codec((b, p) -> { b.writeVarInt(p.list.size()); for (Partner x : p.list) { b.writeUUID(x.other); b.writeEnum(x.relation); } }, b -> {
            int n = limit(b.readVarInt(), 1024);
            List<Partner> l = new ArrayList<>(n);
            for (int i = 0; i < n; i++) l.add(new Partner(b.readUUID(), b.readEnum(Relation.class)));
            return new Partners(l);
        });
        @Override public Type<Partners> type() { return TYPE; }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> named(String name) { return new CustomPacketPayload.Type<>(PaintedPropHunt.id("paint/" + name)); }
    private static <T> StreamCodec<RegistryFriendlyByteBuf, T> codec(BiConsumer<RegistryFriendlyByteBuf, T> w, StreamDecoder<RegistryFriendlyByteBuf, T> r) {
        StreamMemberEncoder<RegistryFriendlyByteBuf, T> e = (v, b) -> w.accept(b, v);
        return StreamCodec.ofMember(e, r);
    }
    private static int limit(int n, int max) { if (n < 0 || n > max) throw new IllegalArgumentException("paint list " + n); return n; }

    /** Set by the client half only. */
    public static volatile Consumer<CustomPacketPayload> client = p -> {};

    static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        PaintServer s = PaintServer.INSTANCE;
        r.playToServer(Open.TYPE, Open.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer sp) s.open(sp, p); });
        r.playToServer(Edit.TYPE, Edit.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer sp) s.edit(sp, p); });
        r.playToServer(Close.TYPE, Close.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer sp) s.close(sp, p); });
        r.playToServer(Resync.TYPE, Resync.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer sp) s.resync(sp, p); });
        r.playToServer(Collaborate.TYPE, Collaborate.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer sp) s.collaborate(sp, p); });
        r.playToClient(Live.TYPE, Live.CODEC, (p, c) -> client.accept(p));
        r.playToClient(Ack.TYPE, Ack.CODEC, (p, c) -> client.accept(p));
        r.playToClient(Closed.TYPE, Closed.CODEC, (p, c) -> client.accept(p));
        r.playToClient(Index.TYPE, Index.CODEC, (p, c) -> client.accept(p));
        r.playToClient(Chunk.TYPE, Chunk.CODEC, (p, c) -> client.accept(p));
        r.playToClient(Drop.TYPE, Drop.CODEC, (p, c) -> client.accept(p));
        r.playToClient(Partners.TYPE, Partners.CODEC, (p, c) -> client.accept(p));
    }
}
