package com.paintedprophunt.dev;

import com.paintedprophunt.api.Services;
import com.paintedprophunt.map.Dims;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.function.Consumer;

/** An ordinary world that merely has the mod installed, and the first time somebody opens the desk in it. */
public final class ReviewTests {
    public static void register() {
        DevMod.add("review/first-desk", t -> {
            Bot a = t.bot("Ada"), b = t.bot("Ben"); t.ticks(40);
            t.run(() -> {
                for (var d : new net.minecraft.resources.ResourceKey[]{Dims.DESK, Dims.ARENA}) { @SuppressWarnings("unchecked") ServerLevel l = t.server.getLevel(d); t.check(l != null && l.getChunkSource().getLoadedChunksCount() == 0, d.location() + " rests until it is needed"); }
                t.check(!Services.game.open() && Services.maps.arena() == null, "no session");
                b.player.getInventory().setItem(0, new ItemStack(Items.DIRT)); b.player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); b.player.drop(false); t.check(b.player.getInventory().isEmpty(), "ordinary items can be thrown");
                t.server.getPlayerList().op(a.player.getGameProfile());
            });
            long[] w = {0, 0, 0}; Consumer<ServerTickEvent.Pre> pre = e -> w[2] = System.nanoTime(); Consumer<ServerTickEvent.Post> post = e -> { w[0] = Math.max(w[0], System.nanoTime() - w[2]); w[1]++; };
            long[] cmd = {0};
            t.run(() -> { NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, pre); NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, ServerTickEvent.Post.class, post); });
            t.run(() -> { long n = System.nanoTime(); t.server.getCommands().performPrefixedCommand(a.player.createCommandSourceStack(), "paint lobby"); cmd[0] = System.nanoTime() - n; });
            t.until(1500, "the desk opens", () -> Services.game.open());
            t.run(() -> { NeoForge.EVENT_BUS.unregister(pre); NeoForge.EVENT_BUS.unregister(post); });
            t.log("command " + cmd[0] / 1_000_000 + " ms, slowest tick " + w[0] / 1_000_000 + " ms, open after " + w[1] + " ticks");
            t.check(t.get(() -> a.player.level().dimension() == Dims.DESK && b.player.level().dimension() == Dims.DESK), "everybody stands at the desk");
            t.check(cmd[0] < 1_500_000_000L && w[0] < 700_000_000L, "nobody waits for the desk");
            t.run(() -> t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint close"));
        });
        DevMod.add("review/credits", t -> {
            Bot a = t.bot("Eve"); t.ticks(5);
            t.run(() -> { a.player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); a.player.getInventory().setItem(4, new ItemStack(Items.ELYTRA)); a.player.setExperienceLevels(30); a.player.showEndCredits(); t.check(a.player.isRemoved() && a.player.wonGame, "watching the credits"); });
            t.run(() -> t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint lobby"));
            t.until(1500, "the desk opens", () -> Services.game.open()); t.ticks(5);
            t.check(t.get(() -> a.player.level().dimension() == Dims.DESK && a.player.getInventory().isEmpty()), "at the desk with empty hands");
            t.run(() -> t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint close")); t.ticks(5);
            t.check(t.get(() -> a.player.getInventory().getItem(4).is(Items.ELYTRA) && a.player.experienceLevel == 30), "everything is still there");
        });
    }
}
