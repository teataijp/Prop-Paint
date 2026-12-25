package com.paintedprophunt.dev;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Developer-only wire: the server asks a real client to do one named operation, the client answers when it is finished. */
public final class DevNet {
    /** args are separated by '|'. */
    public record Op(int id, String name, String args) implements CustomPacketPayload {
        public static final Type<Op> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("paintedprophunt_dev", "op"));
        static final StreamCodec<RegistryFriendlyByteBuf, Op> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Op::id, ByteBufCodecs.STRING_UTF8, Op::name, ByteBufCodecs.STRING_UTF8, Op::args, Op::new);
        @Override public Type<Op> type() { return TYPE; }
    }
    /** id 0 means "this client is in the world and ready". */
    public record Ack(int id, boolean ok, String text) implements CustomPacketPayload {
        public static final Type<Ack> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("paintedprophunt_dev", "ack"));
        static final StreamCodec<RegistryFriendlyByteBuf, Ack> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Ack::id, ByteBufCodecs.BOOL, Ack::ok, ByteBufCodecs.STRING_UTF8, Ack::text, Ack::new);
        @Override public Type<Ack> type() { return TYPE; }
    }

    /** Set by the client half; stays null on a dedicated server. */
    public static volatile Consumer<Op> clientHandler;
    static final Map<UUID, RealClient> CLIENTS = new ConcurrentHashMap<>();

    private DevNet() {}

    static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1").optional();
        r.playToClient(Op.TYPE, Op.CODEC, (p, c) -> { if (clientHandler != null) clientHandler.accept(p); });
        r.playToServer(Ack.TYPE, Ack.CODEC, (p, c) -> {
            if (!(c.player() instanceof net.minecraft.server.level.ServerPlayer sp)) return;
            if (p.id() == 0) CLIENTS.put(sp.getUUID(), new RealClient(sp));
            else { RealClient rc = CLIENTS.get(sp.getUUID()); if (rc != null) rc.ack(p); }
        });
    }
}
