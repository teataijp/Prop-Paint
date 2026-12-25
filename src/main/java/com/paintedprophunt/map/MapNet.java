package com.paintedprophunt.map;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Net;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Catalogue transfer: the list at once, previews afterwards in small slices, a few per tick and player. */
public final class MapNet {
    private MapNet() {}
    public static final int SLICE = 24_000, PER_TICK = 4, MAX_MAPS = 64;

    public record Card(String id, String name, String description, int min, int max, int previewBytes, String problem) {}

    public record Catalogue(int version, List<Card> cards) implements CustomPacketPayload {
        public static final Type<Catalogue> TYPE = new Type<>(PaintedPropHunt.id("map/catalogue"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Catalogue> CODEC = StreamCodec.of((b, v) -> {
            b.writeVarInt(v.version); b.writeVarInt(v.cards.size());
            for (Card c : v.cards) { b.writeUtf(c.id, 200); b.writeUtf(c.name, 200); b.writeUtf(c.description, 400); b.writeVarInt(c.min); b.writeVarInt(c.max); b.writeVarInt(c.previewBytes); b.writeUtf(c.problem == null ? "" : c.problem, 1000); }
        }, b -> {
            int v = b.readVarInt(), n = Math.min(MAX_MAPS, b.readVarInt()); List<Card> l = new ArrayList<>();
            for (int i = 0; i < n; i++) { String id = b.readUtf(200), name = b.readUtf(200), d = b.readUtf(400); int min = b.readVarInt(), max = b.readVarInt(), p = b.readVarInt(); String why = b.readUtf(1000); l.add(new Card(id, name, d, min, max, Math.min(p, MapSource.MAX_PREVIEW), why.isEmpty() ? null : why)); }
            return new Catalogue(v, l);
        });
        @Override public Type<Catalogue> type() { return TYPE; }
    }

    public record Preview(int version, int card, int offset, byte[] data) implements CustomPacketPayload {
        public static final Type<Preview> TYPE = new Type<>(PaintedPropHunt.id("map/preview"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Preview> CODEC = StreamCodec.of((b, v) -> { b.writeVarInt(v.version); b.writeVarInt(v.card); b.writeVarInt(v.offset); b.writeByteArray(v.data); }, b -> new Preview(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readByteArray(SLICE)));
        @Override public Type<Preview> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1").optional();
        r.playToClient(Catalogue.TYPE, Catalogue.CODEC, (p, c) -> { if (FMLEnvironment.dist.isClient()) com.paintedprophunt.map.client.MapClient.catalogue(p); });
        r.playToClient(Preview.TYPE, Preview.CODEC, (p, c) -> { if (FMLEnvironment.dist.isClient()) com.paintedprophunt.map.client.MapClient.preview(p); });
    }

    private static final Map<ServerPlayer, ArrayDeque<Preview>> QUEUE = new WeakHashMap<>();
    private static int version;
    private static List<MapService.Info> shown = List.of();

    static void changed(List<MapService.Info> infos) { version++; shown = List.copyOf(infos); QUEUE.clear(); }

    static void send(ServerPlayer p) {
        Net.to(p, new Catalogue(version, shown.stream().map(i -> new Card(cut(i.id(), 200), cut(i.name(), 200), cut(i.description(), 400), i.minPlayers(), i.maxPlayers(), i.preview().length, i.problem() == null ? null : cut(i.problem(), 1000))).toList()));
        ArrayDeque<Preview> q = new ArrayDeque<>();
        for (int i = 0; i < shown.size(); i++) { byte[] b = shown.get(i).preview(); for (int o = 0; o < b.length; o += SLICE) q.add(new Preview(version, i, o, Arrays.copyOfRange(b, o, Math.min(b.length, o + SLICE)))); }
        if (q.isEmpty()) QUEUE.remove(p); else QUEUE.put(p, q);
    }
    private static String cut(String s, int n) { return s.length() <= n ? s : s.substring(0, n); }

    static void tick() {
        if (QUEUE.isEmpty()) return;
        for (Iterator<Map.Entry<ServerPlayer, ArrayDeque<Preview>>> it = QUEUE.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (e.getKey().hasDisconnected()) { it.remove(); continue; }
            for (int i = 0; i < PER_TICK && !e.getValue().isEmpty(); i++) Net.to(e.getKey(), e.getValue().poll());
            if (e.getValue().isEmpty()) it.remove();
        }
    }
}
