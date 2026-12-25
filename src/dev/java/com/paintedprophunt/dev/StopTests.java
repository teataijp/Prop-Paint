package com.paintedprophunt.dev;

import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.MatchSettings;
import com.paintedprophunt.core.Phase;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** Each leaves the server in an awkward moment and returns; the harness then stops it. tools/stop_test.sh runs them one by one and times the stop. */
public final class StopTests {
    public static void register() {
        // Chunks that are wanted again while they unload, and the stop in the middle of making them.
        DevMod.addManual("stop/revived", t -> {
            ServerLevel n = t.server.getLevel(Level.NETHER);
            for (int i = 0; i < 6; i++) {
                Bot b = t.bot("Ada"); int x = i % 2 * 48; t.run(() -> { b.physics = false; b.player.teleportTo(n, x, 201, 0, 0, 0); });
                t.ticks(12); t.run(b::disconnect); t.ticks(8);
            }
            t.run(() -> t.log("chunk work left: " + n.getChunkSource().chunkMap.hasWork()));
        });
        // The arena is built, dropped and asked for again.
        DevMod.addManual("stop/prepare", t -> {
            for (int i = 0; i < 4; i++) { t.run(() -> Services.maps.prepare(MatchSettings.DEFAULT.map(), (a, why) -> {})); t.ticks(4); t.run(Services.maps::discard); t.ticks(2); }
            t.run(() -> Services.maps.prepare(MatchSettings.DEFAULT.map(), (a, why) -> {})); t.ticks(1);
        });
        DevMod.addManual("stop/discard", t -> {
            MapService.Arena[] got = new MapService.Arena[1]; t.run(() -> Services.maps.prepare(MatchSettings.DEFAULT.map(), (a, why) -> got[0] = a)); t.until(1200, "arena", () -> got[0] != null); t.run(Services.maps::discard);
        });
        DevMod.addManual("stop/desk", t -> { Bot a = t.bot("Ada"); t.run(() -> t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint lobby")); t.check(a.player != null, "joined"); });
        DevMod.addManual("stop/match", t -> {
            for (String s : new String[]{"Ada", "Ben", "Cid"}) t.bot(s);
            t.run(() -> t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint lobby")); t.until(1500, "the desk is open", () -> Services.game.open()); t.run(() -> Services.game.startMatch());
            t.until(1200, "match", () -> Services.game.phase() == Phase.PREPARE);
        });
    }
}
