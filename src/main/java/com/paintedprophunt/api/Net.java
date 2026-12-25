package com.paintedprophunt.api;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Send helpers that skip connections which never negotiated our channels (developer bots). */
public final class Net {
    private Net() {}

    public static void to(ServerPlayer p, CustomPacketPayload payload) {
        if (p.connection != null && NetworkRegistry.hasChannel(p.connection, payload.type().id())) PacketDistributor.sendToPlayer(p, payload);
    }

    public static void level(ServerLevel level, CustomPacketPayload payload) {
        for (ServerPlayer p : level.players()) to(p, payload);
    }

    /** Everyone who can currently see the entity, including the entity itself when it is a player. */
    public static void tracking(Entity e, CustomPacketPayload payload) {
        if (e.level() instanceof ServerLevel l) for (ServerPlayer p : l.players())
            if (p == e || p.distanceToSqr(e) < 160 * 160) to(p, payload);
    }
}
