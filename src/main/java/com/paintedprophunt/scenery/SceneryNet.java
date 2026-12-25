package com.paintedprophunt.scenery;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.Net;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.map.Dims;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Tells clients what stands where. Every tick each player's known version is compared with the present one, so preparing, joining late, coming
 * back and changing the level need no case of their own. Meshes and pictures are in everybody's mod file; only placements travel, in slices.
 */
public final class SceneryNet {
    private SceneryNet() {}
    static final int SLICE = 24_000, PER_TICK = 4, MAX = 1 << 20, CLOCK_EVERY = 100;

    /** total 0: nothing stands there any more. */
    public record Part(int kind, int version, int total, int offset, byte[] data) implements CustomPacketPayload {
        public static final Type<Part> TYPE = new Type<>(PaintedPropHunt.id("scenery/part"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Part> CODEC = StreamCodec.of((b, v) -> { b.writeByte(v.kind); b.writeVarInt(v.version); b.writeVarInt(v.total); b.writeVarInt(v.offset); b.writeByteArray(v.data); },
                b -> new Part(b.readByte() & 1, b.readVarInt(), Math.clamp(b.readVarInt(), 0, MAX), b.readVarInt(), b.readByteArray(SLICE)));
        @Override public Type<Part> type() { return TYPE; }
    }
    /** Ticks of motion since the server started, without the pauses. */
    public record Clock(int kind, long ticks, boolean stopped) implements CustomPacketPayload {
        public static final Type<Clock> TYPE = new Type<>(PaintedPropHunt.id("scenery/clock"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Clock> CODEC = StreamCodec.of((b, v) -> { b.writeByte(v.kind); b.writeVarLong(v.ticks); b.writeBoolean(v.stopped); }, b -> new Clock(b.readByte() & 1, b.readVarLong(), b.readBoolean()));
        @Override public Type<Clock> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1").optional();
        r.playToClient(Part.TYPE, Part.CODEC, (p, c) -> { if (FMLEnvironment.dist.isClient()) com.paintedprophunt.scenery.client.SceneryClient.part(p); });
        r.playToClient(Clock.TYPE, Clock.CODEC, (p, c) -> { if (FMLEnvironment.dist.isClient()) com.paintedprophunt.scenery.client.SceneryClient.clock(p); });
    }

    private static final class Known { final int[] version = new int[2], sent = new int[2]; }
    private static final Map<ServerPlayer, Known> KNOWN = new WeakHashMap<>();
    private static final byte[][] BYTES = {{}, {}};
    private static final long[] TICKS = new long[2];
    private static final boolean[] STOPPED = new boolean[2];

    static void changed(int kind) {
        Decor d = Scenery.at(kind, false).decor();
        if (d.empty()) { BYTES[kind] = new byte[0]; return; }
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer()); d.write(b); byte[] out = new byte[b.readableBytes()]; b.readBytes(out); b.release();
        if (out.length > MAX) { PaintedPropHunt.LOG.error("Scenery of {} bytes is not sent", out.length); out = new byte[0]; }
        BYTES[kind] = out;
    }
    public static Decor decode(byte[] b) { return Decor.read(new FriendlyByteBuf(Unpooled.wrappedBuffer(b))); }

    static void stop() { KNOWN.clear(); Arrays.fill(TICKS, 0); }

    static void tick(MinecraftServer server) {
        boolean paused = Services.game.paused();
        for (int k = 0; k < 2; k++) {
            boolean stop = k == Scenery.ARENA && paused, turn = stop != STOPPED[k]; STOPPED[k] = stop;
            if (!stop) TICKS[k]++;
            int v = Scenery.at(k, false).version();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                Known n = KNOWN.get(p);
                if (n == null) { if (!wants(p, k)) continue; KNOWN.put(p, n = new Known()); }
                if (n.version[k] != v) { if (v != 0 && !wants(p, k)) continue; n.version[k] = v; n.sent[k] = 0; if (BYTES[k].length == 0) { Net.to(p, new Part(k, v, 0, 0, new byte[0])); continue; } Net.to(p, new Clock(k, TICKS[k], stop)); }
                byte[] all = BYTES[k];
                for (int i = 0; i < PER_TICK && n.sent[k] < all.length; i++) { int o = n.sent[k], e = Math.min(all.length, o + SLICE); Net.to(p, new Part(k, v, all.length, o, Arrays.copyOfRange(all, o, e))); n.sent[k] = e; }
                if (v != 0 && (turn || TICKS[k] % CLOCK_EVERY == 0 && !stop)) Net.to(p, new Clock(k, TICKS[k], stop));
            }
        }
    }

    /** Everybody who is there, and the participants a little ahead, while they still look at the lobby. */
    private static boolean wants(ServerPlayer p, int kind) { return p.level().dimension() == (kind == Scenery.ARENA ? Dims.ARENA : Dims.DESK) || Services.game.of(p) != null; }
}
