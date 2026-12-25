package com.paintedprophunt.camera;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.*;
import com.paintedprophunt.core.Phase;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

/** Tells clients how far a spectator camera may go. An empty box means no arena. */
public final class CameraNet {
    private CameraNet() {}

    public record Bounds(AABB box) implements CustomPacketPayload {
        public static final Type<Bounds> TYPE = new Type<>(PaintedPropHunt.id("camera/bounds"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Bounds> CODEC = StreamCodec.of((b, v) -> {
            b.writeDouble(v.box.minX); b.writeDouble(v.box.minY); b.writeDouble(v.box.minZ); b.writeDouble(v.box.maxX); b.writeDouble(v.box.maxY); b.writeDouble(v.box.maxZ);
        }, b -> new Bounds(new AABB(b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble())));
        @Override public Type<Bounds> type() { return TYPE; }
    }

    static Bounds current() {
        MapService.Arena a = Services.maps.arena();
        return new Bounds(a == null || a.spectate() == null || !Services.game.phase().inMatch() ? new AABB(0, 0, 0, 0, 0, 0) : a.spectate());
    }

    static final GameListener LISTENER = new GameListener() {
        @Override public void phase(Phase from, Phase to) { if (to == Phase.PREPARE || to == Phase.LOBBY) for (Participant p : Services.game.all()) sync(p); }
        @Override public void sync(Participant p) { ServerPlayer s = p.player(); if (s != null) Net.to(s, current()); }
    };
}
