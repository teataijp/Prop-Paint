package com.paintedprophunt.lobby;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.FinalPose;
import com.paintedprophunt.api.MapService.Spot;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class LobbyNet {
    private LobbyNet() {}
    public static final int SLICE = 24_000, MAX_MARKS = 128;

    /** Named places of the desk, so the client can letter boards and recognise panel, bell and mat. */
    public record Layout(Map<String, Spot> marks) implements CustomPacketPayload {
        public static final Type<Layout> TYPE = new Type<>(PaintedPropHunt.id("lobby/layout"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Layout> CODEC = StreamCodec.of((b, v) -> {
            b.writeVarInt(v.marks.size()); v.marks.forEach((k, s) -> { b.writeUtf(k, 64); b.writeVec3(s.pos()); b.writeFloat(s.yaw()); });
        }, b -> { Map<String, Spot> m = new LinkedHashMap<>(); for (int i = Math.min(MAX_MARKS, b.readVarInt()); i > 0; i--) { String k = b.readUtf(64); Vec3 p = b.readVec3(); m.put(k, new Spot(p, b.readFloat())); } return new Layout(m); });
        @Override public Type<Layout> type() { return TYPE; }
    }
    /** Which exhibition is on and which page of it. A new serial empties the pots; its works follow. */
    public record Show(int serial, int works, int page) implements CustomPacketPayload {
        public static final Type<Show> TYPE = new Type<>(PaintedPropHunt.id("lobby/show"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Show> CODEC = StreamCodec.of((b, v) -> { b.writeVarInt(v.serial); b.writeVarInt(v.works); b.writeVarInt(v.page); }, b -> new Show(b.readVarInt(), Math.min(Gallery.MAX_WORKS, b.readVarInt()), b.readVarInt()));
        @Override public Type<Show> type() { return TYPE; }
    }
    /** One work without its paint, of which bytes follow in slices. */
    public record Entry(int serial, int index, UUID player, String name, Appearance look, long survived, double view, boolean survivor, int bytes, FinalPose pose) implements CustomPacketPayload {
        public static final Type<Entry> TYPE = new Type<>(PaintedPropHunt.id("lobby/work"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.of((b, v) -> {
            b.writeVarInt(v.serial); b.writeVarInt(v.index); b.writeUUID(v.player); b.writeUtf(v.name, 64); Appearance.CODEC.encode(b, v.look); b.writeVarLong(v.survived); b.writeDouble(v.view); b.writeBoolean(v.survivor); b.writeVarInt(v.bytes); FinalPose.CODEC.encode(b, v.pose);
        }, b -> new Entry(b.readVarInt(), b.readVarInt(), b.readUUID(), b.readUtf(64), Appearance.CODEC.decode(b), b.readVarLong(), b.readDouble(), b.readBoolean(), b.readVarInt(), FinalPose.CODEC.decode(b)));
        @Override public Type<Entry> type() { return TYPE; }
    }
    public record Paint(int serial, int index, int offset, byte[] data) implements CustomPacketPayload {
        public static final Type<Paint> TYPE = new Type<>(PaintedPropHunt.id("lobby/paint"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Paint> CODEC = StreamCodec.of((b, v) -> { b.writeVarInt(v.serial); b.writeVarInt(v.index); b.writeVarInt(v.offset); b.writeByteArray(v.data); }, b -> new Paint(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readByteArray(SLICE)));
        @Override public Type<Paint> type() { return TYPE; }
    }
    /** To the server: somebody pressed a page button. */
    public record Turn(int serial, boolean forward) implements CustomPacketPayload {
        public static final Type<Turn> TYPE = new Type<>(PaintedPropHunt.id("lobby/turn"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Turn> CODEC = StreamCodec.of((b, v) -> { b.writeVarInt(v.serial); b.writeBoolean(v.forward); }, b -> new Turn(b.readVarInt(), b.readBoolean()));
        @Override public Type<Turn> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1").optional();
        r.playToClient(Layout.TYPE, Layout.CODEC, (p, c) -> { if (FMLEnvironment.dist.isClient()) com.paintedprophunt.lobby.client.LobbyClient.layout(p); });
        r.playToClient(Show.TYPE, Show.CODEC, (p, c) -> { if (FMLEnvironment.dist.isClient()) com.paintedprophunt.lobby.client.LobbyClient.show(p); });
        r.playToClient(Entry.TYPE, Entry.CODEC, (p, c) -> { if (FMLEnvironment.dist.isClient()) com.paintedprophunt.lobby.client.LobbyClient.entry(p); });
        r.playToClient(Paint.TYPE, Paint.CODEC, (p, c) -> { if (FMLEnvironment.dist.isClient()) com.paintedprophunt.lobby.client.LobbyClient.paint(p); });
        r.playToServer(Turn.TYPE, Turn.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer sp) Lobby.INSTANCE.turn(sp, p); });
    }
}
