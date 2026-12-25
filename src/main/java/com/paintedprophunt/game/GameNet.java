package com.paintedprophunt.game;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.core.ElimMode;
import com.paintedprophunt.core.IdentMode;
import com.paintedprophunt.core.MatchSettings;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;
import com.paintedprophunt.game.client.GameClient;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;

public final class GameNet {
    private GameNet() {}

    static final int OPEN = 1, PAUSED = 2, HOST = 4, OPERATOR = 8, TESTING = 16, PRACTICE = 32, LOADING = 64;
    /** Results travel in pieces of this size, far below the packet limit. */
    static final int PIECE = 200_000;
    public static final UUID NOBODY = new UUID(0, 0);

    private static final StreamCodec<RegistryFriendlyByteBuf, MatchSettings> SETTINGS = StreamCodec.of((b, s) -> {
        b.writeUtf(s.map(), 128); b.writeVarInt(s.seekers()); b.writeVarInt(s.prepareSeconds()); b.writeVarInt(s.huntSeconds()); b.writeVarInt(s.ammo()); b.writeBoolean(s.forcedTaunts());
        b.writeVarInt(s.tauntInterval()); b.writeVarInt(s.tauntRadius()); b.writeEnum(s.elimination()); b.writeEnum(s.ident()); b.writeBoolean(s.copyPaste()); b.writeBoolean(s.collaboration());
    }, b -> new MatchSettings(b.readUtf(128), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readVarInt(), b.readVarInt(),
            b.readEnum(ElimMode.class), b.readEnum(IdentMode.class), b.readBoolean(), b.readBoolean()));

    /** Clocks and flags of one receiver. Sent on every change and once a second; the client counts on in between. */
    public record State(int matchId, Phase phase, int remaining, long hunt, int flags, Component pause, Optional<Role> winner) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(PaintedPropHunt.id("game/state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.of((b, s) -> {
            b.writeVarInt(s.matchId); b.writeEnum(s.phase); b.writeVarInt(s.remaining); b.writeVarLong(s.hunt); b.writeByte(s.flags);
            ComponentSerialization.STREAM_CODEC.encode(b, s.pause); b.writeByte(s.winner.map(Role::ordinal).orElse(-1));
        }, b -> new State(b.readVarInt(), b.readEnum(Phase.class), b.readVarInt(), b.readVarLong(), b.readByte(), ComponentSerialization.STREAM_CODEC.decode(b), role(b.readByte())));
        private static Optional<Role> role(int i) { return i < 0 ? Optional.empty() : Optional.of(Role.values()[i]); }
        @Override public Type<State> type() { return TYPE; }
        public boolean flag(int f) { return (flags & f) != 0; }
        public boolean open() { return flag(OPEN); }
        public boolean paused() { return flag(PAUSED); }
        public boolean host() { return flag(HOST); }
        public boolean operator() { return flag(OPERATOR); }
        public boolean testing() { return flag(TESTING); }
        public boolean practice() { return flag(PRACTICE); }
        public boolean loading() { return flag(LOADING); }
    }

    public record Settings(MatchSettings settings, List<Component> problems) implements CustomPacketPayload {
        public static final Type<Settings> TYPE = new Type<>(PaintedPropHunt.id("game/settings"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Settings> CODEC = StreamCodec.composite(SETTINGS, Settings::settings, ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(16)), Settings::problems, Settings::new);
        @Override public Type<Settings> type() { return TYPE; }
    }

    /** fresh: forget everything known before. */
    public record Bodies(boolean fresh, List<BodyView> bodies, List<UUID> gone) implements CustomPacketPayload {
        public static final Type<Bodies> TYPE = new Type<>(PaintedPropHunt.id("game/bodies"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Bodies> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Bodies::fresh, BodyView.CODEC.apply(ByteBufCodecs.list()), Bodies::bodies,
                UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list()), Bodies::gone, Bodies::new);
        @Override public Type<Bodies> type() { return TYPE; }
    }

    /** One piece of one entry of the results; entry is its place out of entries. */
    public record Result(int matchId, int entry, int entries, int piece, int pieces, byte[] data) implements CustomPacketPayload {
        public static final Type<Result> TYPE = new Type<>(PaintedPropHunt.id("game/result"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Result> CODEC = StreamCodec.of((b, r) -> {
            b.writeVarInt(r.matchId); b.writeVarInt(r.entry); b.writeVarInt(r.entries); b.writeVarInt(r.piece); b.writeVarInt(r.pieces); b.writeByteArray(r.data);
        }, b -> new Result(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readByteArray(PIECE)));
        @Override public Type<Result> type() { return TYPE; }
    }

    public record Choose(int matchId, MatchSettings settings) implements CustomPacketPayload {
        public static final Type<Choose> TYPE = new Type<>(PaintedPropHunt.id("game/choose"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Choose::matchId, SETTINGS, Choose::settings, Choose::new);
        @Override public Type<Choose> type() { return TYPE; }
    }

    public enum Act { START, TEST, CONTINUE, STOP, PAUSE, RESUME, PRACTICE_ON, PRACTICE_OFF, HOST }
    /** target is NOBODY unless the act names someone. */
    public record Action(int matchId, Act act, UUID target) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(PaintedPropHunt.id("game/action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.of((b, a) -> { b.writeVarInt(a.matchId); b.writeEnum(a.act); b.writeUUID(a.target); }, b -> new Action(b.readVarInt(), b.readEnum(Act.class), b.readUUID()));
        @Override public Type<Action> type() { return TYPE; }
    }

    public record Follow(int matchId, UUID target) implements CustomPacketPayload {
        public static final Type<Follow> TYPE = new Type<>(PaintedPropHunt.id("game/follow"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Follow> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Follow::matchId, UUIDUtil.STREAM_CODEC, Follow::target, Follow::new);
        @Override public Type<Follow> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToClient(State.TYPE, State.CODEC, (p, c) -> GameClient.state(p));
        r.playToClient(Settings.TYPE, Settings.CODEC, (p, c) -> GameClient.settings(p));
        r.playToClient(Bodies.TYPE, Bodies.CODEC, (p, c) -> GameClient.bodies(p));
        r.playToClient(Result.TYPE, Result.CODEC, (p, c) -> GameClient.result(p, c.player().registryAccess()));
        r.playToServer(Choose.TYPE, Choose.CODEC, server(Engine.INSTANCE::choose));
        r.playToServer(Action.TYPE, Action.CODEC, server(Engine.INSTANCE::act));
        r.playToServer(Follow.TYPE, Follow.CODEC, server(Engine.INSTANCE::follow));
    }

    private static <T extends CustomPacketPayload> net.neoforged.neoforge.network.handling.IPayloadHandler<T> server(BiConsumer<ServerPlayer, T> h) {
        return (T p, IPayloadContext c) -> { if (c.player() instanceof ServerPlayer sp) h.accept(sp, p); };
    }
}
