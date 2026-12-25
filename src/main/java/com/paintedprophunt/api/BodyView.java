package com.paintedprophunt.api;

import com.paintedprophunt.core.Role;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.Entity;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * What everybody may know about one participant; identical on both sides. entityId is the world representation: the player, or a stand-in
 * while disconnected, or -1. alive is false for eliminated players and spectators. prone and painting drive pose only.
 */
public record BodyView(UUID id, String name, int entityId, Role role, boolean alive, Appearance appearance, Optional<Lock> lock, boolean prone, boolean connected) {
    public static final StreamCodec<RegistryFriendlyByteBuf, BodyView> CODEC = StreamCodec.of((b, v) -> {
        UUIDUtil.STREAM_CODEC.encode(b, v.id); b.writeUtf(v.name, 64); b.writeVarInt(v.entityId + 1); b.writeEnum(v.role);
        b.writeByte((v.alive ? 1 : 0) | (v.prone ? 2 : 0) | (v.connected ? 4 : 0));
        Appearance.CODEC.encode(b, v.appearance); ByteBufCodecs.optional(Lock.CODEC).encode(b, v.lock);
    }, b -> {
        UUID id = UUIDUtil.STREAM_CODEC.decode(b); String n = b.readUtf(64); int e = b.readVarInt() - 1; Role r = b.readEnum(Role.class); int f = b.readByte();
        return new BodyView(id, n, e, r, (f & 1) != 0, Appearance.CODEC.decode(b), ByteBufCodecs.optional(Lock.CODEC).decode(b), (f & 2) != 0, (f & 4) != 0);
    });

    public boolean livingHider() { return alive && role == Role.HIDER; }
    public boolean livingSeeker() { return alive && role == Role.SEEKER; }
    /** Pressed flat into a picture. */
    public boolean sunk() { return lock.isPresent() && lock.get().sunk() != null; }
    /** Locked as blocks that fill their cells of the grid, like real ones. */
    public boolean gridBlock() { return lock.isPresent() && lock.get().sunk() == null && appearance.kind() == Appearance.Kind.BLOCK; }
    public BodyView with(Appearance a, Optional<Lock> l) { return new BodyView(id, name, entityId, role, alive, a, l, prone, connected); }

    /** Installed by the game module: view of the participant this entity represents, on either side, or null for anything else. */
    public static volatile Function<Entity, BodyView> SERVER = e -> null, CLIENT = e -> null;
    public static BodyView of(Entity e) { return e == null ? null : e.level().isClientSide ? CLIENT.apply(e) : SERVER.apply(e); }
}
