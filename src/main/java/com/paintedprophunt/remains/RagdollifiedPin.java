package com.paintedprophunt.remains;

import com.raiiiden.ragdollified.config.RagdollifiedConfig;
import com.raiiiden.ragdollified.network.GameplayConfigSyncPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.*;

/**
 * The only server-side reference to Ragdollified. Its own list of dimensions without ragdolls is extended by the game levels, in memory only; bodies that
 * another mod asks for, ours, are not affected by it, and all other worlds keep working as their owner configured them.
 */
final class RagdollifiedPin {
    private RagdollifiedPin() {}
    private static final Set<String> ADDED = new HashSet<>();

    static void set(MinecraftServer server, Set<String> levels) {
        List<String> now = new ArrayList<>(RagdollifiedConfig.DISABLED_DIMENSIONS.get()), next = new ArrayList<>(now);
        next.removeIf(d -> ADDED.contains(d) && !levels.contains(d));
        ADDED.retainAll(levels);
        for (String l : levels) if (!next.contains(l)) { next.add(l); ADDED.add(l); }
        if (next.equals(now)) return;
        RagdollifiedConfig.DISABLED_DIMENSIONS.accept(next);
        if (server == null) return;
        GameplayConfigSyncPacket p = new GameplayConfigSyncPacket(RagdollifiedConfig.createGameplaySnapshot());
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) if (sp.connection != null && NetworkRegistry.hasChannel(sp.connection, GameplayConfigSyncPacket.TYPE.id())) sp.connection.send(p);
    }
}
