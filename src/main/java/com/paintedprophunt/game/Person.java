package com.paintedprophunt.game;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Participant;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

final class Person extends Participant {
    private final MinecraftServer server;
    boolean connected;
    /** Serial of the current unbroken connection; smaller = longer here. */
    long since;
    /** Server ticks of the disconnect grace left. */
    int grace;
    /** Kept even after its chunk unloaded: it remembers where the player stood. */
    StandIn standin;
    /** Became a seeker while away: the rifle is handed over on return. */
    boolean unequipped;
    boolean practice;
    UUID follow;
    /** Where this player stood when the match was paused. */
    Vec3 frozen;

    Person(MinecraftServer server, UUID id, String name) { super(id, name); this.server = server; }

    @Override public ServerPlayer player() { return connected ? server.getPlayerList().getPlayer(id) : null; }
    @Override public Entity body() { return connected ? player() : standin != null && !standin.isRemoved() ? standin : null; }

    BodyView view() {
        Entity b = body();
        return new BodyView(id, name, b == null ? -1 : b.getId(), role, alive, appearance, lock, prone, connected);
    }
}
